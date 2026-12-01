import org.openrndr.application
import org.openrndr.color.ColorRGBa
import org.openrndr.extra.expressions.FunctionExtensions
import org.openrndr.extra.expressions.watchingExpression2
import org.openrndr.extra.gui.GUI
import org.openrndr.extra.gui.GUIAppearance
import org.openrndr.extra.parameters.Description
import org.openrndr.extra.parameters.TextParameter
import org.openrndr.panel.style.defaultStyles
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.sin

/**
 * The program draws a number of circles across the screen. The vertical position is determined by the editable `y`
 * expression, and the size of the circles by the `radius` expression. Those expressions make use of `wave` and `snap`
 * (custom functions) to calculate a Double value.
 *
 * This demo shows how to declare such custom functions by using [FunctionExtensions]:
 * - `wave(x)`, a sine wave with a period of 1.0
 * - `snap(x, size)`, which rounds `x` down to a multiple of `size`.
 *
 * Note how `functions1` is used for functions that take one argument, and `functions2` for those taking two.
 *
 * This demo also shows how to declare small live-editable programs:
 * See how the `radius` expression inside `settings` makes use of
 * `fun` to declare a function and `val` value for the statements after it. The last statement gives the result.
 */
fun main() = application {
    configure {
        width = 720
        height = 480
    }
    program {
        val gui = GUI(
            GUIAppearance(ColorRGBa.PINK.shade(0.2).opacify(0.9), 400),
            defaultStyles(controlFontSize = 18.0)
        )
        gui.compartmentsCollapsedByDefault = false

        val settings = @Description("Settings") object {
            @TextParameter("y of i and t", order = 10)
            var y = "height / 2 + (wave(t * 0.25 + i * 0.03) - 0.5) * 240"

            @TextParameter("radius of i and t", order = 20)
            var radius = "fun bump(x) = saturate(sin(x) * 1); val r = 2 + bump(t * 3 - i * 0.3) * 20; snap(r, 2)"
        }
        gui.add(settings)

        val functions = FunctionExtensions(
            functions1 = mapOf("wave" to { x -> sin(x * 2.0 * PI) * 0.5 + 0.5 }),
            functions2 = mapOf("snap" to { x, size -> floor(x / size) * size })
        )
        val constants = mapOf("width" to width.toDouble(), "height" to height.toDouble())
        val y by watchingExpression2(settings::y, "i", "t", constants, functions)
        val radius by watchingExpression2(settings::radius, "i", "t", constants, functions)

        extend(gui)
        extend {
            drawer.clear(ColorRGBa.PINK)
            drawer.fill = ColorRGBa.fromHex("#111833")
            drawer.stroke = null
            drawer.circles {
                for (i in 0 until 46) {
                    circle(i * 16.0, y(i.toDouble(), seconds), radius(i.toDouble(), seconds))
                }
            }
        }
    }
}
