package implicit

import org.openrndr.extra.mesh.distance.distanceGrid
import org.openrndr.application
import org.openrndr.color.ColorRGBa
import org.openrndr.draw.DrawPrimitive
import org.openrndr.draw.isolated
import org.openrndr.draw.shadeStyle
import org.openrndr.extra.camera.Orbital
import org.openrndr.extra.mesh.toVertexBuffer
import org.openrndr.extra.meshgenerators.implicit.Sdf
import org.openrndr.extra.meshgenerators.implicit.implicitMesh
import org.openrndr.extra.meshgenerators.implicit.sdfDualContouring
import org.openrndr.math.Vector3
import org.openrndr.math.transforms.buildTransform

/**
 * A box turned off the grid, meshed three ways on the same coarse grid, top left, top right and below them:
 * - by surface nets, which round its edges and corners off;
 * - by dual contouring of the field, `sharp = true`, which asks the field where its edges and corners are;
 * - by [sdfDualContouring], which finds them from the distances on the grid alone.
 *
 * The normals are creased: faces that meet at more than 40 degrees are shaded apart.
 *
 * [sdfDualContouring] takes the values on the grid for true distances, the spheres the surface should touch: fields
 * made by `min` and `max` of distances are not, away from the surface, and come out torn.
 */
fun main() = application {
    configure {
        width = 720
        height = 720
    }
    program {
        val back = buildTransform { rotate(Vector3(1.0, 2.0, 0.5).normalized, 27.0) }.inversed
        val field = { p: Vector3 -> Sdf.box((back * p.xyz1).xyz, Vector3(0.45, 0.45, 0.45)) }
        val min = Vector3(-0.7, -0.7, -0.7)
        val max = Vector3(0.7, 0.7, 0.7)
        val cell = 0.07
        val meshes = listOf(
            implicitMesh(min, max, cell, field = field),
            implicitMesh(min, max, cell, sharp = true, field = field),
            sdfDualContouring(distanceGrid(min, max, cell) { field(it) }, outer = 40)
        ).map { it.toVertexBuffer() }

        extend(Orbital()) {
            eye = Vector3(1.9, 1.75, 5.4)
            fov = 40.0
        }
        extend {
            drawer.clear(ColorRGBa.fromHex("#20242a"))
            drawer.shadeStyle = shadeStyle {
                fragmentTransform = """
                    float light = max(0.0, dot(normalize(v_viewNormal), normalize(vec3(0.3, 0.6, 1.0))));
                    x_fill.rgb = vec3(0.15) + vec3(0.85, 0.8, 0.7) * light;
                """.trimIndent()
            }
            for ((i, mesh) in meshes.withIndex()) {
                drawer.isolated {
                    drawer.translate(listOf(Vector3(-0.8, 0.8, 0.0), Vector3(0.8, 0.8, 0.0), Vector3(0.0, -0.8, 0.0))[i])
                    drawer.vertexBuffer(mesh, DrawPrimitive.TRIANGLES)
                }
            }
        }
    }
}
