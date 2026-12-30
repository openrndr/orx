package implicit

import org.openrndr.application
import org.openrndr.color.ColorRGBa
import org.openrndr.draw.ColorType
import org.openrndr.draw.colorBuffer
import org.openrndr.draw.isolated
import org.openrndr.draw.loadFont
import org.openrndr.extra.camera.Orbital
import org.openrndr.extra.meshgenerators.implicit.Sdf
import org.openrndr.extra.meshgenerators.implicit.implicitMesh
import org.openrndr.extra.meshgenerators.implicit.parallelSlices
import org.openrndr.math.Vector3
import kotlin.math.abs
import kotlin.math.floor

/**
 * Implicit surface tutorial 1: a field and its surface.
 *
 * An implicit surface is given by a field: a function that gives a number for every place in space, below 0 inside,
 * above 0 outside; the surface is where it is 0. A signed distance field gives how far the place is from the surface,
 * negative inside. Here: a sphere and a box flowing into each other, and a ring through them.
 *
 * [implicitMesh] makes a mesh of it within a box, in cells of a size. It asks the field at the corners of every cell,
 * puts a vertex in each cell the surface passes through, between the corners inside and those outside, and joins the
 * vertices of the cells around each edge of the grid that the surface crosses. That is surface nets; the normals come
 * from which way the field rises. [parallelSlices] lets it ask the field on all cores, for a field that can be asked
 * from several threads at once, as a plain function of the place is.
 *
 * The mesh is cut open by a plane that goes from front to back with the mouse; on the plane the field itself: blue
 * inside, orange outside and seen through, a line every tenth, white where it is 0, along the cut of the mesh.
 *
 * Drag to orbit, scroll to zoom.
 */
fun main() = application {
    configure {
        width = 720
        height = 720
    }
    program {
        val font = loadFont("demo-data/fonts/IBMPlexMono-Regular.ttf", 14.0)
        val field = { p: Vector3 ->
            val ball = Sdf.sphere(p - Vector3(-0.3, 0.0, 0.0), 0.6)
            val box = Sdf.box(p - Vector3(0.4, -0.2, 0.0), Vector3(0.35, 0.35, 0.35))
            val ring = Sdf.torus(Vector3(p.x, p.z, p.y), 0.75, 0.08)
            Sdf.union(Sdf.union(ball, box, 0.15), ring, 0.08)
        }
        val mesh = DrawnMesh(implicitMesh(Vector3(-1.2, -1.2, -1.2), Vector3(1.2, 1.2, 1.2), 0.02, forEachSlice = parallelSlices, field = field))

        // the field on the plane at z, its first row at the bottom, as the drawer lays an image in space with y up
        val size = 240
        val image = colorBuffer(size, size, type = ColorType.UINT8)
        val slice = MouseMade { amount ->
            val z = -0.9 + 1.8 * amount
            val shadow = image.shadow
            for (y in 0 until size) for (x in 0 until size) {
                val d = field(Vector3(-1.2 + 2.4 * (x + 0.5) / size, -1.2 + 2.4 * (y + 0.5) / size, z))
                val band = abs(d * 10.0 - floor(d * 10.0 + 0.5))
                val base = if (d < 0.0) ColorRGBa.fromHex("#3a6ea5") else ColorRGBa.fromHex("#e0904a")
                val c = when {
                    abs(d) < 0.008 -> ColorRGBa.WHITE
                    band < 0.06 -> base.shade(0.6)
                    else -> base.shade(1.0 - 0.4 * minOf(abs(d), 1.0))
                }.opacify(if (d < 0.0) 1.0 else 0.6)
                shadow[x, y] = c
            }
            shadow.upload()
            z
        }

        extend(Orbital()) {
            eye = Vector3(3.0, 1.1, 1.6)
            fov = 40.0
        }
        extend {
            drawer.clear(IMPLICIT_BACKGROUND)
            val z = slice.at(this@program)
            mesh.draw(drawer, cut = z)
            drawer.isolated {
                translate(0.0, 0.0, z)
                image(image, -1.2, -1.2, 2.4, 2.4)
            }
            drawer.caption(font, listOf(
                "implicitMesh, cells of 0.02: ${mesh.vertices} vertices, ${mesh.triangles} triangles",
                "the field on the plane z = ${"%.2f".format(z)}"
            ))
        }
    }
}
