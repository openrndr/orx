import org.openrndr.WindowMultisample
import org.openrndr.application
import org.openrndr.draw.DrawPrimitive
import org.openrndr.draw.isolated
import org.openrndr.draw.shadeStyle
import org.openrndr.extra.camera.Orbital
import org.openrndr.extra.mesh.noise.blueNoise
import org.openrndr.extra.mesh.noise.uniform
import org.openrndr.extra.meshgenerators.sphereMesh
import org.openrndr.extra.objloader.loadOBJMeshData
import org.openrndr.math.Vector3
import java.io.File
import kotlin.random.Random

/**
 * Compares uniform points with blue noise points on the surface of a mesh: on the left 2000 uniformly
 * distributed points, which clump and leave gaps, on the right 2000 points spread as blue noise by weighted
 * sample elimination, none much nearer to another than the rest.
 */
fun main() = application {
    configure {
        width = 1280
        height = 720
        multisample = WindowMultisample.SampleCount(4)
    }
    program {
        val mesh = loadOBJMeshData(File("demo-data/obj-models/suzanne/Suzanne.obj")).toMeshData()
        val uniform = mesh.uniform(2000, Random(0))
        val blueNoise = mesh.blueNoise(2000, random = Random(0))

        val sphere = sphereMesh(radius = 0.025)
        extend(Orbital()) {
            eye = Vector3(0.0, 0.0, 3.2)
        }
        extend {
            drawer.shadeStyle = shadeStyle {
                fragmentTransform = "x_fill = vec4(v_viewNormal*0.5+0.5, 1.0);"
            }
            for ((x, points) in listOf(-1.45 to uniform, 1.45 to blueNoise)) {
                for (point in points) drawer.isolated {
                    drawer.translate(point + Vector3(x, 0.0, 0.0))
                    drawer.vertexBuffer(sphere, DrawPrimitive.TRIANGLES)
                }
            }
        }
    }
}
