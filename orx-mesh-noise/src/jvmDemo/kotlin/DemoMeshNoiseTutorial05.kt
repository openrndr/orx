import org.openrndr.WindowMultisample
import org.openrndr.application
import org.openrndr.draw.loadFont
import org.openrndr.extra.camera.Orbital
import org.openrndr.extra.mesh.noise.SurfaceSample
import org.openrndr.extra.mesh.noise.blueNoise
import org.openrndr.extra.mesh.noise.blueNoisePoints
import org.openrndr.extra.mesh.noise.blueNoiseSamples
import org.openrndr.extra.mesh.noise.nonuniform
import org.openrndr.math.Vector3
import kotlin.math.exp
import kotlin.random.Random

/**
 * Mesh noise tutorial 5: blue noise by a density.
 *
 * [blueNoise] takes a `density` as well: how dense the points are at a place on the surface, relatively. Where it is
 * twice as high there are twice as many, nearer to each other by the square root of two, so that they are spread
 * evenly also where it changes. Here it is high in a spot that goes across the face with the mouse and low elsewhere.
 *
 * At the top, for comparison, the same by [nonuniform], the density as the weight of each corner: as many points in
 * the spot, but clumped as random points are. At the bottom by [blueNoiseSamples], which gives for each point the
 * triangle it is on, where on it, its position and its normal, by which they are colored here; [blueNoisePoints]
 * gives all the mesh has at the point instead, as uniformPoints does.
 *
 * The points are kept apart by at most four times as far as on average, so that where the density is less than a
 * sixteenth of that they are as many as it says, but less evenly spread. Drag to orbit, scroll to zoom.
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
        val dots = Dots(0.014)
        val top = Vector3(0.0, 1.05, 0.0)
        val bottom = Vector3(0.0, -1.05, 0.0)

        class Spotted(val spot: Vector3, val random: List<Vector3>, val blue: List<SurfaceSample>)
        val spotted = MouseMade(20) { amount ->
            val spot = Vector3(-1.3 + 2.6 * amount, 0.1, 0.6)
            fun density(p: Vector3) = 0.04 + exp(-p.squaredDistanceTo(spot) / (2.0 * 0.35 * 0.35))
            Spotted(
                spot,
                mesh.nonuniform(3000, Random(0)) { vertexData, polygon, i -> density(vertexData.positions[polygon.positions[i]]) },
                mesh.blueNoiseSamples(3000, random = Random(0), density = ::density)
            )
        }

        extend(Orbital()) {
            eye = Vector3(0.0, 0.2, 5.4)
            lookAt = Vector3(0.0, 0.2, 0.0)
            fov = 50.0
        }
        extend {
            drawer.clear(MESH_NOISE_GREY)
            val now = spotted.at(this@program)
            surface.draw(drawer, top)
            dots.draw(drawer, now.random, top) { normalColor(now.random[it]) }
            surface.draw(drawer, bottom)
            dots.draw(drawer, now.blue.map { it.position }, bottom) { normalColor(now.blue[it].normal) }
            drawer.caption(font, listOf(
                "density 0.04 + a spot about ${"%.2f, %.2f, %.2f".format(now.spot.x, now.spot.y, now.spot.z)}",
                "top: nonuniform(3000) by it, bottom: blueNoiseSamples(3000) by it"
            ))
        }
    }
}
