import org.openrndr.application
import org.openrndr.color.ColorRGBa
import org.openrndr.extra.expressions.watchingExpression3
import org.openrndr.extra.gui.GUI
import org.openrndr.extra.gui.GUIAppearance
import org.openrndr.extra.parameters.Description
import org.openrndr.extra.parameters.TextParameter
import org.openrndr.extra.shapes.primitives.grid
import org.openrndr.math.Polar
import org.openrndr.panel.style.defaultStyles

/**
 * Demonstrates creating two untyped expressions that take `x`, `y` and `t` each.
 *
 * The first expression calculates an angle based on the three inputs. The second one, a length.
 *
 * The expressions are used over 1000 times on each animation frame to draw a field of short oriented lines.
 *
 * [watchingExpression3] compiles each expression to a function when its text changes,
 * so that calling it is cheap. Evaluating the text on every call, as in
 * DemoExpressionEvaluator01, would be much slower.
 *
 * `width` and `height` are constants, and `length(x, y)` is a built-in function.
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
            @TextParameter("angle of x, y and t", order = 10)
            var angle = "sin(x*0.01+t) * cos(y*0.013-t*0.5) * 360"

            @TextParameter("length of x, y and t", order = 20)
            var length = "10 + sin(length(x-width/2, y-height/2)*0.03 - t*2)*6"
        }
        gui.add(settings)

        val constants = mapOf("width" to width.toDouble(), "height" to height.toDouble())
        val angleFunc by watchingExpression3(settings::angle, "x", "y", "t", constants)
        val lengthFunc by watchingExpression3(settings::length, "x", "y", "t", constants)

        extend(gui)
        extend {
            drawer.clear(ColorRGBa.WHITE)
            drawer.stroke = ColorRGBa.fromHex("#203040")
            drawer.strokeWeight = 1.5
            drawer.bounds.grid(20.0, 20.0).flatten().forEach { rect ->
                val a = angleFunc(rect.center.x, rect.center.y, seconds)
                val half = Polar(a, lengthFunc(rect.center.x, rect.center.y, seconds) * 0.5).cartesian
                drawer.lineSegment(rect.center - half, rect.center + half)
            }
        }
    }
}
