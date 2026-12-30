import org.openrndr.WindowMultisample
import org.openrndr.application
import org.openrndr.draw.loadFont
import org.openrndr.extra.camera.Orbital
import org.openrndr.extra.mesh.noise.WeightFunction
import org.openrndr.extra.mesh.noise.nonuniform
import org.openrndr.extra.meshgenerators.normals.estimateNormals
import org.openrndr.math.Vector3
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/**
 * Mesh noise tutorial 3: weighted points.
 *
 * [nonuniform] takes a [WeightFunction], which gives a weight to each corner of each triangle from the vertex data of
 * the mesh, the triangle and which of its corners it is. A triangle gets points by its area times the sum of the
 * weights of its corners, and in a triangle they are pulled to its heavier corners.
 *
 * At the top the weight is how much a corner faces a light, by its normal, from the right of the window round to the
 * left as the mouse goes across: the points gather on the lit side, as dots of paint would. The weights are kept above
 * 0, as a corner of weight 0 gets no points at all. At the bottom it is by where a corner is, its height: the points
 * lie in bands across the head; the bands are as sharp as the triangles are small, for the weights are only had at the
 * corners and mixed between them.
 *
 * Drag to orbit, scroll to zoom.
 */
fun main() = application {
    configure {
        width = 720
        height = 720
        multisample = WindowMultisample.SampleCount(4)
    }
    program {
        val font = loadFont("demo-data/fonts/IBMPlexMono-Regular.ttf", 14.0)
        val mesh = loadSuzanne().estimateNormals()
        val surface = Surface(mesh)
        val dots = Dots(0.012)
        val top = Vector3(0.0, 1.05, 0.0)
        val bottom = Vector3(0.0, -1.05, 0.0)

        val bands: WeightFunction = { vertexData, polygon, i ->
            0.02 + max(sin(12.0 * vertexData.positions[polygon.positions[i]].y), 0.0).pow(2.0)
        }
        val banded = mesh.nonuniform(8000, Random(0), bands)

        class Lit(val light: Vector3, val points: List<Vector3>)
        val lit = MouseMade { amount ->
            val turn = PI * (0.1 + 0.8 * amount)
            val light = Vector3(cos(turn), 0.3, 0.6 * sin(turn)).normalized
            val facing: WeightFunction = { vertexData, polygon, i ->
                vertexData.normals[polygon.normals[i]].dot(light).coerceIn(0.02, 1.0).pow(3.0)
            }
            Lit(light, mesh.nonuniform(8000, Random(0), facing))
        }

        extend(Orbital()) {
            eye = Vector3(0.0, 0.2, 5.4)
            lookAt = Vector3(0.0, 0.2, 0.0)
            fov = 50.0
        }
        extend {
            drawer.clear(MESH_NOISE_GREY)
            val now = lit.at(this@program)
            surface.draw(drawer, top)
            dots.draw(drawer, now.points, top) { normalColor(now.light) }
            surface.draw(drawer, bottom)
            dots.draw(drawer, banded, bottom) { normalColor(Vector3(0.0, 1.0, 1.0)) }
            drawer.caption(font, listOf(
                "top: by normal · light, light ${"%.2f, %.2f, %.2f".format(now.light.x, now.light.y, now.light.z)}",
                "bottom: by sin(12 y) of the position"
            ))
        }
    }
}
