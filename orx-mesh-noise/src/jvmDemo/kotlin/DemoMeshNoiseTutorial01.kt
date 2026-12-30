import org.openrndr.WindowMultisample
import org.openrndr.application
import org.openrndr.draw.loadFont
import org.openrndr.extra.camera.Orbital
import org.openrndr.extra.mesh.noise.hash
import org.openrndr.extra.mesh.noise.uniform
import org.openrndr.math.Vector3
import kotlin.random.Random

/**
 * Mesh noise tutorial 1: points on a mesh.
 *
 * [uniform] throws points at random over the surface of a mesh, spread by area: a triangle twice as large gets twice
 * as many, however finely the mesh is cut, so that they are as dense on the large flat faces of the head as on the
 * small ones of the ears and eyes. Polygons of four sides are cut in two triangles first. At the top the points come
 * from a [Random] of seed 0, so that they are the same on every run; how many there are goes with the mouse.
 *
 * At the bottom [hash] makes them from hash functions instead: the same count, seed and `x` always give the same
 * points, without a [Random] to keep. Here `x` is the second, so that the points are thrown anew each second.
 *
 * Both give all the points of a triangle together, one triangle after the other; shuffle them before taking the first
 * few. Drag to orbit, scroll to zoom.
 */
fun main() = application {
    configure {
        width = 720
        height = 720
        multisample = WindowMultisample.SampleCount(4)
    }
    program {
        val font = loadFont("demo-data/fonts/IBMPlexMono-Regular.ttf", 14.0)
        val mesh = loadSuzanne()
        val surface = Surface(mesh)
        val dots = Dots(0.015)
        val top = Vector3(0.0, 1.05, 0.0)
        val bottom = Vector3(0.0, -1.05, 0.0)

        val random = MouseMade { amount -> mesh.uniform((200 + 4800 * amount).toInt(), Random(0)) }

        extend(Orbital()) {
            eye = Vector3(0.0, 0.2, 5.4)
            lookAt = Vector3(0.0, 0.2, 0.0)
            fov = 50.0
        }
        extend {
            drawer.clear(MESH_NOISE_GREY)
            val points = random.at(this@program)
            val hashed = mesh.hash(points.size, 808, seconds.toInt())
            surface.draw(drawer, top)
            dots.draw(drawer, points, top) { normalColor(points[it]) }
            surface.draw(drawer, bottom)
            dots.draw(drawer, hashed, bottom) { normalColor(hashed[it]) }
            drawer.caption(font, listOf(
                "top: uniform(${points.size}, Random(0))",
                "bottom: hash(${hashed.size}, 808, ${seconds.toInt()})"
            ))
        }
    }
}
