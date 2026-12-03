import org.openrndr.WindowMultisample
import org.openrndr.application
import org.openrndr.color.ColorRGBa
import org.openrndr.draw.isolated
import org.openrndr.draw.shadeStyle
import org.openrndr.extra.camera.Orbital
import org.openrndr.extra.mesh.indexedVertexBuffer
import org.openrndr.extra.mesh.toIndexedVertexBuffer
import org.openrndr.extra.mesh.wireframe
import org.openrndr.extra.meshgenerators.box
import org.openrndr.extra.meshgenerators.buildIndexedMesh
import org.openrndr.extra.meshgenerators.cylinder
import org.openrndr.extra.meshgenerators.sphere
import org.openrndr.math.Vector3
import org.openrndr.shape.Path3D

/**
 * Meshes of [buildIndexedMesh]: a sphere, a box and a cylinder whose vertices are shared and whose quads are kept,
 * drawn shaded from an [org.openrndr.extra.mesh.IndexedVertexBuffer] with the edges of their polygons on top. The edges show quads where [org.openrndr.extra.meshgenerators.buildTriangleMesh]
 * would have two triangles.
 *
 * Drag to orbit the camera.
 */
fun main() = application {
    configure {
        width = 720
        height = 720
        multisample = WindowMultisample.SampleCount(4)
    }
    program {
        val mesh = buildIndexedMesh {
            isolated {
                translate(-2.5, 0.0, 0.0)
                sphere(24, 12, 1.0)
            }
            box(1.6, 1.6, 1.6, 2, 2, 2)
            isolated {
                translate(2.5, 0.0, 0.0)
                rotate(Vector3.UNIT_X, 90.0)
                cylinder(24, 3, 0.8, 1.8, center = true)
            }
        }
        // every vertex once, the triangles by index
        val buffer = mesh.toIndexedVertexBuffer()
        val edges = mesh.wireframe().map { Path3D.fromPoints(it, true) }

        extend(Orbital()) {
            eye = Vector3(0.0, 1.8, 4.6)
        }
        extend {
            drawer.clear(ColorRGBa.GRAY.shade(0.2))
            drawer.isolated {
                drawer.shadeStyle = shadeStyle {
                    fragmentTransform = "x_fill.rgb = vec3(0.25, 0.45, 0.7) * (v_viewNormal.z * 0.7 + 0.3);"
                }
                drawer.indexedVertexBuffer(buffer)
            }
            // the edges a little towards the camera, so the faces do not hide them
            drawer.shadeStyle = shadeStyle {
                vertexTransform = "x_projectionMatrix[3][2] -= 0.002;"
            }
            drawer.stroke = ColorRGBa.WHITE
            drawer.paths(edges)
        }
    }
}
