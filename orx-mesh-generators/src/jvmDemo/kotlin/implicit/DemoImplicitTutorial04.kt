package implicit

import org.openrndr.application
import org.openrndr.draw.loadFont
import org.openrndr.extra.camera.Orbital
import org.openrndr.extra.meshgenerators.implicit.Sdf
import org.openrndr.extra.meshgenerators.implicit.creasedNormals
import org.openrndr.extra.meshgenerators.implicit.implicitMesh
import org.openrndr.extra.meshgenerators.implicit.parallelSlices
import org.openrndr.math.Vector3
import org.openrndr.math.transforms.buildTransform
import kotlin.time.measureTimedValue

/**
 * Implicit surface tutorial 4: cells, edges and corners.
 *
 * The size of the cells decides how much of the shape a mesh keeps: a vertex in each cell the surface passes through,
 * so half the size makes about four times as many. The mouse makes them larger to the right; the edges of the
 * triangles are drawn.
 *
 * On the left, surface nets, as before: each vertex at the mean of where the surface crosses the edges of its cell,
 * which rounds off the edges and corners of the shape, a box with a hole through it and a hollow in its top, turned
 * off the grid. On the right with `sharp = true`, dual contouring: the field is asked again where the surface crosses
 * each edge, and which way it faces there, and each vertex put where it best fits the planes through those crossings,
 * so that it lands on an edge or a corner where there is one, whatever the cells. Its normals are creased, see
 * [creasedNormals]: faces that meet at more than `crease` degrees, 40 by default, are shaded apart. It asks the field
 * more often, and takes longer.
 *
 * With `normals = false` neither makes normals, for when only the shape is wanted, to save or to measure.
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
        val back = buildTransform { rotate(Vector3(1.0, 2.0, 0.5).normalized, 20.0) }.inversed
        val field = { world: Vector3 ->
            val p = (back * world.xyz1).xyz
            val block = Sdf.box(p, Vector3(0.45, 0.3, 0.3))
            val hole = Sdf.cylinder(Vector3(p.x, p.z, p.y), 0.12, 0.5)
            val hollow = Sdf.sphere(p - Vector3(0.0, 0.42, 0.0), 0.25)
            maxOf(block, -hole, -hollow)
        }
        val min = Vector3(-0.7, -0.7, -0.7)
        val max = Vector3(0.7, 0.7, 0.7)

        class Made(val cell: Double, val meshes: List<DrawnMesh>, val times: List<Long>)
        val made = MouseMade(20, { old -> old.meshes.forEach { it.destroy() } }) { amount ->
            val cell = 0.02 + 0.08 * amount
            val timed = listOf(false, true).map { sharp ->
                measureTimedValue { implicitMesh(min, max, cell, sharp = sharp, forEachSlice = parallelSlices, field = field) }
            }
            Made(cell, timed.map { DrawnMesh(it.value) }, timed.map { it.duration.inWholeMilliseconds })
        }

        extend(Orbital()) {
            eye = Vector3(0.0, 0.9, 3.6)
            fov = 40.0
        }
        extend {
            drawer.clear(IMPLICIT_BACKGROUND)
            val now = made.at(this@program)
            for ((i, mesh) in now.meshes.withIndex()) mesh.draw(drawer, Vector3(-0.75 + 1.5 * i, 0.0, 0.0), edged = true)
            drawer.caption(font, listOf("cells of ${"%.3f".format(now.cell)}") + listOf("surface nets", "sharp").mapIndexed { i, name ->
                "$name: ${now.meshes[i].vertices} vertices, ${now.meshes[i].triangles} triangles, ${now.times[i]} ms"
            })
        }
    }
}
