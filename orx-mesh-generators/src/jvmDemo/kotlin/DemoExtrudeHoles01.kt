import org.openrndr.WindowMultisample
import org.openrndr.application
import org.openrndr.color.ColorRGBa
import org.openrndr.draw.isolated
import org.openrndr.draw.shadeStyle
import org.openrndr.extra.camera.Orbital
import org.openrndr.extra.mesh.indexedVertexBuffer
import org.openrndr.extra.mesh.toIndexedVertexBuffer
import org.openrndr.extra.mesh.wireframe
import org.openrndr.extra.meshgenerators.buildMeshData
import org.openrndr.extra.meshgenerators.extrudeShape
import org.openrndr.math.Vector3
import org.openrndr.shape.Circle
import org.openrndr.shape.Path3D
import org.openrndr.shape.Rectangle
import org.openrndr.shape.Shape

/**
 * A shape with holes extruded with [buildMeshData]: its caps are faces with holes, one polygon each, its sides quads.
 * Drawn shaded with the outlines of its faces on top: the caps show their outlines and their holes, not a
 * triangulation.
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
        // a plate with a square hole and a round one
        val shape = Shape(
            listOf(
                Rectangle(-2.0, -1.2, 4.0, 2.4).contour,
                Rectangle(-1.5, -0.6, 1.2, 1.2).contour.reversed,
                Circle(0.9, 0.0, 0.6).contour.reversed
            )
        )
        val mesh = buildMeshData { extrudeShape(shape, 0.6, distanceTolerance = 0.02) }
        val buffer = mesh.toIndexedVertexBuffer()
        val outlines = mesh.wireframe().map { Path3D.fromPoints(it, true) }

        extend(Orbital()) {
            eye = Vector3(1.5, 2.0, 4.5)
        }
        extend {
            drawer.clear(ColorRGBa.GRAY.shade(0.2))
            drawer.isolated {
                drawer.shadeStyle = shadeStyle {
                    fragmentTransform = "x_fill.rgb = vec3(0.25, 0.45, 0.7) * (v_viewNormal.z * 0.7 + 0.3);"
                }
                drawer.indexedVertexBuffer(buffer)
            }
            // the outlines a little towards the camera, so the faces do not hide them
            drawer.shadeStyle = shadeStyle {
                vertexTransform = "x_projectionMatrix[3][2] -= 0.002;"
            }
            drawer.stroke = ColorRGBa.WHITE
            drawer.paths(outlines)
        }
    }
}
