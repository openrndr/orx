package implicit

import org.openrndr.application
import org.openrndr.draw.loadFont
import org.openrndr.extra.camera.Orbital
import org.openrndr.extra.meshgenerators.implicit.Sdf
import org.openrndr.extra.meshgenerators.implicit.implicitMesh
import org.openrndr.extra.meshgenerators.implicit.parallelSlices
import org.openrndr.extra.noise.simplex
import org.openrndr.math.Vector3
import org.openrndr.math.transforms.buildTransform
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/**
 * Implicit surface tutorial 3: changing the space.
 *
 * A field is a function of the place, so changing the place before it is asked changes the shape. At the top left, a
 * box turned: the place turned back by the inverse of the transform, as a shape is moved by moving the place the other
 * way. At the top right, the same box twisted: each place turned about the upright axis by as much as it is high. At
 * the bottom left, spheres repeated: the place taken modulo the spacing, within a few cells, so that one sphere is
 * seen in each. At the bottom right, a sphere with its surface moved in and out by simplex noise of the place.
 * The mouse turns, twists, spreads and roughens them more.
 *
 * Turning and moving keep a field a distance. Twisting, displacing and stretching do not: the value is no longer how
 * far the surface is, only which side of it the place is on and, near it, roughly how far. That is all [implicitMesh]
 * needs, as long as the surface does not fold through a cell between its corners; finer cells for steeper fields.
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
        val size = 0.6
        val panels = MouseMade(20, { old -> old.forEach { it.destroy() } }) { amount ->
            val back = buildTransform { rotate(Vector3(1.0, 1.0, 0.0).normalized, 60.0 * amount) }.inversed
            val turned = { p: Vector3 -> Sdf.roundBox((back * p.xyz1).xyz, Vector3(0.3, 0.3, 0.3), 0.03) }
            val twisted = { p: Vector3 ->
                val a = 3.0 * amount * p.y
                Sdf.roundBox(Vector3(cos(a) * p.x - sin(a) * p.z, p.y, sin(a) * p.x + cos(a) * p.z), Vector3(0.18, 0.45, 0.18), 0.03)
            }
            val spacing = 0.25 + 0.1 * amount
            val repeated = { p: Vector3 ->
                fun cellOf(v: Double) = floor(v / spacing + 0.5).coerceIn(-1.0, 1.0) * spacing
                Sdf.sphere(p - Vector3(cellOf(p.x), cellOf(p.y), cellOf(p.z)), 0.1)
            }
            val rough = { p: Vector3 -> Sdf.sphere(p, 0.4) + 0.1 * amount * simplex(3, p * 6.0) }
            listOf(turned, twisted, repeated, rough).map { field ->
                DrawnMesh(implicitMesh(Vector3(-size, -size, -size), Vector3(size, size, size), 0.012, forEachSlice = parallelSlices, field = field))
            }
        }

        extend(Orbital()) {
            eye = Vector3(0.6, 0.8, 4.4)
            lookAt = Vector3(0.0, 0.05, 0.0)
            fov = 40.0
        }
        extend {
            drawer.clear(IMPLICIT_BACKGROUND)
            for ((i, panel) in panels.at(this@program).withIndex()) panel.draw(drawer, Vector3(-0.7 + 1.4 * (i % 2), 0.7 - 1.4 * (i / 2), 0.0))
            val amount = mouseAmount(20)
            drawer.caption(font, listOf(
                "turned ${"%.0f".format(60.0 * amount)} degrees, twisted ${"%.1f".format(3.0 * amount)} radians a unit up",
                "repeated every ${"%.3f".format(0.25 + 0.1 * amount)}, displaced by ${"%.2f".format(0.1 * amount)} of noise"
            ))
        }
    }
}
