import org.openrndr.application
import org.openrndr.color.ColorRGBa
import org.openrndr.extra.expressions.typed.compileFunction2OrNull
import org.openrndr.extra.gui.GUI
import org.openrndr.extra.noise.uniform
import org.openrndr.extra.parameters.Description
import org.openrndr.extra.parameters.TextParameter
import org.openrndr.extra.propertywatchers.watchingProperty
import org.openrndr.math.Vector2

/**
 * Demonstrates using conditions in typed expressions.
 *
 * There are no actual booleans in the expressions:
 * comparisons like `mod(p.y, 100) > 80` evaluate to `1.0` when true and `0.0` otherwise.
 * `condition ? a : b` picks `a` for a condition that is not 0.
 * `&&`, `||` and `!` combine conditions.
 *
 * The program creates a `List<Vector2>` with 1500 random locations.
 * Two user-editable functions are used to convert a 2D position and a time in seconds:
 * into `ColorRGBa` instances (the first one) and into `Double` values representing radii
 * (the second one).
 *
 * On every animation frame those two functions are called for each of the 1500 locations
 * to choose the color and the radius of a circle.
 */
fun main() = application {
    configure {
        width = 720
        height = 480
    }
    program {
        val gui = GUI()
        gui.compartmentsCollapsedByDefault = false

        val settings = @Description("Settings") object {
            @TextParameter("color of p and t", order = 10)
            var color = "mod((p-vec2(450,240)).length - t*75, 150) < 50 ? rgb(1.0, 0.3, 0.3) : rgb(0.35)"

            @TextParameter("radius of p and t", order = 20)
            var radius = "mod(p.y, 100) > 80 && abs(p.x-360) < 250 ? 8 : 2"
        }
        gui.add(settings)

        val makeColor by watchingProperty(settings::color) {
            compileFunction2OrNull<Vector2, Double, ColorRGBa>(it, "p", "t")
        }
        val makeRadius by watchingProperty(settings::radius) {
            compileFunction2OrNull<Vector2, Double, Double>(it, "p", "t")
        }

        val dots = drawer.bounds.uniform(1500)

        extend(gui)
        extend {
            drawer.stroke = null
            drawer.circles {
                for (p in dots) {
                    fill = runCatching { makeColor?.invoke(p, seconds) }.getOrNull() ?: ColorRGBa.GRAY
                    circle(p, runCatching { makeRadius?.invoke(p, seconds) }.getOrNull() ?: 2.0)
                }
            }
        }
    }
}
