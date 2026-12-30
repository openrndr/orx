import org.openrndr.WindowMultisample
import org.openrndr.application
import org.openrndr.draw.loadFont
import org.openrndr.extra.camera.Orbital
import org.openrndr.extra.mesh.noise.blueNoise
import org.openrndr.extra.mesh.noise.uniform
import org.openrndr.math.Vector3
import kotlin.random.Random

/**
 * Mesh noise tutorial 4: blue noise.
 *
 * Points thrown at random clump in places and leave gaps in others, at the top. [blueNoise] spreads them evenly, at
 * the bottom, none much nearer to another than the rest are, as a Poisson disk sample set is: it throws five times as
 * many at random and takes away the one most crowded by its neighbours, again and again, until as many are left as
 * are wanted. That is the weighted sample elimination of Cem Yuksel, 2015. Neighbours are found in space, not along
 * the surface, so that points near each other across the gap between the ears and the head keep each other off.
 *
 * With `progressive = true` the points are in an order in which every first part of them is spread out as well, so
 * that the first n can be taken for any n: here as many as the mouse is to the right. The random ones are shuffled
 * first, as they come one triangle after another. The caption gives, for both, how near on average the nearest
 * neighbour of a point is and how near the two nearest are.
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
        val mesh = loadSuzanne()
        val surface = Surface(mesh)
        val dots = Dots(0.018)
        val top = Vector3(0.0, 1.05, 0.0)
        val bottom = Vector3(0.0, -1.05, 0.0)

        val most = 3000
        val random = mesh.uniform(most, Random(0)).shuffled(Random(1))
        val blue = mesh.blueNoise(most, progressive = true, random = Random(0))

        // the distance from each point to its nearest neighbour
        fun nearest(points: List<Vector3>) = points.map { p -> points.minOf { q -> if (q === p) Double.MAX_VALUE else q.distanceTo(p) } }
        class Shown(val random: List<Vector3>, val blue: List<Vector3>, val lines: List<String>)
        val shown = MouseMade { amount ->
            val n = (100 + (most - 100) * amount).toInt()
            val lines = listOf("top" to random.take(n), "bottom" to blue.take(n)).map { (name, points) ->
                val d = nearest(points)
                "$name: nearest ${"%.3f".format(d.average())} on average, ${"%.4f".format(d.min())} at least"
            }
            Shown(random.take(n), blue.take(n), listOf("the first $n of $most") + lines)
        }

        extend(Orbital()) {
            eye = Vector3(0.0, 0.2, 5.4)
            lookAt = Vector3(0.0, 0.2, 0.0)
            fov = 50.0
        }
        extend {
            drawer.clear(MESH_NOISE_GREY)
            val now = shown.at(this@program)
            surface.draw(drawer, top)
            dots.draw(drawer, now.random, top) { normalColor(now.random[it]) }
            surface.draw(drawer, bottom)
            dots.draw(drawer, now.blue, bottom) { normalColor(now.blue[it]) }
            drawer.caption(font, now.lines)
        }
    }
}
