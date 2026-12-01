import org.openrndr.application
import org.openrndr.color.ColorRGBa
import org.openrndr.extra.expressions.typed.compileFunction1OrNull
import org.openrndr.extra.gui.GUI
import org.openrndr.extra.gui.GUIAppearance
import org.openrndr.extra.parameters.Description
import org.openrndr.extra.parameters.TextParameter
import org.openrndr.extra.propertywatchers.watchingProperty
import org.openrndr.math.Vector2
import org.openrndr.panel.style.defaultStyles

/**
 * Demonstrates how the expression evaluator can be used to generate a list of Vector2
 *
 * In DemoExpressionEvaluator03 a Kotlin loop calls one expression for `x` and one for `y`.
 * Here the expression makes the list itself: `(0 until 200)` is the list of numbers,
 * and `.map { }` gives a `vec2` for each one, named `it` in the lambda.
 *
 * Try `.filter { it % 5 == 0 }` before the `.map`, or `(0..100 step 5)`.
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

        val settings = @Description("settings") object {
            @TextParameter("points of t", order = 10)
            var expression = "(0 until 200).map { vec2(cos(it * 0.1 + t), sin(it * 0.13)) * (20 + it) }"
        }
        gui.add(settings)

        val makePoints by watchingProperty(settings::expression) {
            compileFunction1OrNull<Double, List<*>>(it, "t")
        }

        extend(gui)
        extend {
            drawer.clear(ColorRGBa.fromHex("#1c1c28"))
            drawer.translate(drawer.bounds.center)
            drawer.stroke = ColorRGBa.fromHex("#ffd27f")
            drawer.strokeWeight = 1.5

            try {
                makePoints?.invoke(seconds * 0.5)?.filterIsInstance<Vector2>()?.let {
                    drawer.lineStrip(it)
                }
            } catch(_: Exception) {}
        }
    }
}
