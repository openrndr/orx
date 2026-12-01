import org.openrndr.application
import org.openrndr.color.ColorRGBa
import org.openrndr.extra.expressions.typed.TypedFunctionExtensions
import org.openrndr.extra.expressions.typed.compileFunction1OrNull
import org.openrndr.extra.gui.GUI
import org.openrndr.extra.gui.GUIAppearance
import org.openrndr.extra.gui.addTo
import org.openrndr.extra.noise.shapes.uniform
import org.openrndr.extra.noise.uniform
import org.openrndr.extra.parameters.Description
import org.openrndr.extra.parameters.TextParameter
import org.openrndr.extra.propertywatchers.watchingProperty
import org.openrndr.math.Vector2
import org.openrndr.panel.style.defaultStyles

class Particle(var position: Vector2, var velocity: Vector2, val mass: Double)

/**
 * Demonstrates how to use custom object instances ([Particle]) in a typed expression.
 *
 * The program allows calculating the radius and color for rendering each particle
 * based on its position, velocity or mass. For example, one could easily make faster particles
 * smaller, or brighter.
 *
 * In the typed expressions, `it` stands for a [Particle], and the `properties` function
 * of [TypedFunctionExtensions] gives its `it.position`, `it.velocity` and `it.mass`, or null unrecognized names.
 */
fun main() = application {
    program {
        val gui = GUI(
            GUIAppearance(ColorRGBa.PINK.shade(0.2).opacify(0.9), 400),
            defaultStyles(controlFontSize = 18.0)
        )
        gui.compartmentsCollapsedByDefault = false

        val settings = @Description("Settings") object {
            @TextParameter("radius of it", order = 10)
            var radius = "it.mass * 1.5 + 2"

            @TextParameter("color of it", order = 20)
            var color = "rgb(it.mass / 10, it.velocity.length / 400, 1 - it.mass / 10)"
        }
        gui.add(settings)

        val functions = TypedFunctionExtensions(properties = { receiver, name ->
            (receiver as? Particle)?.let {
                mapOf(
                    "position" to it.position,
                    "velocity" to it.velocity,
                    "mass" to it.mass
                )[name]
            }
        })
        val radius by watchingProperty(settings::radius) {
            compileFunction1OrNull<Particle, Double>(it, "it", functions = functions)
        }
        val color by watchingProperty(settings::color) {
            compileFunction1OrNull<Particle, ColorRGBa>(it, "it", functions = functions)
        }

        val particles = List(150) {
            Particle(
                drawer.bounds.uniform(),
                Vector2.uniform(-150.0, 150.0),
                Double.uniform(1.0, 10.0)
            )
        }
        var last = seconds
        extend(gui)
        extend {
            for (p in particles) {
                p.position += p.velocity * (seconds - last)
                if (p.position.x !in 0.0..width.toDouble()) p.velocity = p.velocity.copy(x = -p.velocity.x)
                if (p.position.y !in 0.0..height.toDouble()) p.velocity = p.velocity.copy(y = -p.velocity.y)
            }
            last = seconds
            drawer.stroke = null
            drawer.circles {
                for (p in particles) {
                    fill = runCatching { color?.invoke(p) }.getOrNull() ?: ColorRGBa.GRAY
                    circle(p.position, runCatching { radius?.invoke(p) }.getOrNull() ?: 3.0)
                }
            }
        }
    }
}
