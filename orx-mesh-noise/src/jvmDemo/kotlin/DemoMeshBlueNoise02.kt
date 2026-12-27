import org.openrndr.WindowMultisample
import org.openrndr.application
import org.openrndr.color.ColorRGBa
import org.openrndr.draw.DrawPrimitive
import org.openrndr.draw.isolated
import org.openrndr.draw.shadeStyle
import org.openrndr.extra.camera.Orbital
import org.openrndr.extra.mesh.noise.blueNoise
import org.openrndr.extra.mesh.toVertexBuffer
import org.openrndr.extra.meshgenerators.sphereMesh
import org.openrndr.extra.noise.simplex
import org.openrndr.extra.objloader.loadOBJMeshData
import org.openrndr.math.Vector3
import org.openrndr.math.smoothstep
import java.io.File
import kotlin.math.pow
import kotlin.random.Random

/**
 * Blue noise on the surface of a mesh that follows a density: 3000 points each, spread by weighted sample elimination,
 * more of them where the density is higher and kept apart by as much as there are of them there. On the left the
 * density goes up from the chin to the top of the head, on the right it is high in patches, by simplex noise, and low
 * between them. The mesh itself is drawn dark beneath the points.
 *
 * Drag to orbit, scroll to zoom.
 */
fun main() = application {
    configure {
        width = 1280
        height = 720
        multisample = WindowMultisample.SampleCount(4)
    }
    program {
        val mesh = loadOBJMeshData(File("demo-data/obj-models/suzanne/Suzanne.obj")).toMeshData()
        val surface = mesh.toVertexBuffer()

        // from a tenth at the chin to all of it at the top
        val upwards = mesh.blueNoise(3000, random = Random(0)) { p -> 0.1 + 0.9 * smoothstep(-0.8, 0.9, p.y) }
        // patches where the noise is high, a little in between
        val patches = mesh.blueNoise(3000, random = Random(0)) { p -> 0.03 + ((simplex(7, p * 2.5) + 1.0) / 2.0).pow(4.0) }

        val sphere = sphereMesh(radius = 0.018)
        extend(Orbital()) {
            eye = Vector3(0.0, 0.0, 3.2)
        }
        extend {
            drawer.clear(ColorRGBa.GRAY.shade(0.25))
            for ((x, points) in listOf(-1.45 to upwards, 1.45 to patches)) drawer.isolated {
                drawer.translate(x, 0.0, 0.0)
                drawer.shadeStyle = shadeStyle {
                    fragmentTransform = "x_fill = vec4(vec3(0.12) * (v_viewNormal.z * 0.5 + 0.5), 1.0);"
                }
                drawer.vertexBuffer(surface, DrawPrimitive.TRIANGLES)
                drawer.shadeStyle = shadeStyle {
                    fragmentTransform = "x_fill = vec4(v_viewNormal * 0.5 + 0.5, 1.0);"
                }
                for (point in points) drawer.isolated {
                    drawer.translate(point)
                    drawer.vertexBuffer(sphere, DrawPrimitive.TRIANGLES)
                }
            }
        }
    }
}
