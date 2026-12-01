import org.openrndr.application
import org.openrndr.color.ColorRGBa
import org.openrndr.draw.loadFont
import org.openrndr.extra.expressions.checkExpression
import org.openrndr.extra.expressions.evaluateExpression
import org.openrndr.extra.gui.GUI
import org.openrndr.extra.gui.GUIAppearance
import org.openrndr.extra.parameters.Description
import org.openrndr.extra.parameters.TextParameter
import org.openrndr.extra.propertywatchers.watchingProperty
import org.openrndr.panel.style.defaultStyles
import kotlin.math.max

/**
 * Marks the mistakes in an expression as you type, the way a code editor does.
 *
 * [checkExpression] finds every problem without evaluating the expression: syntax errors, unknown names and
 * functions called with the wrong number of arguments. Each problem has a message and the positions in the text where
 * it starts and ends, which this demo underlines in red.
 *
 * Only `t` and `amp` are known values here.
 *
 * The expression starts with two mistakes. Play with it to see the resulting problems or values in real time.
 *
 * Note: orx-panel makes use of this and even provides syntax highlighting via `expressionArea`.
 * Find a demo at https://github.com/openrndr/orx/tree/master/orx-jvm/orx-panel#demoexpressionarea01
 */
fun main() = application {
    program {
        val gui = GUI(
            GUIAppearance(ColorRGBa.PINK.shade(0.2).opacify(0.9)),
            defaultStyles(controlFontSize = 18.0)
        )
        gui.compartmentsCollapsedByDefault = false

        val settings = @Description("Settings") object {
            @TextParameter("expression", order = 10)
            var expression = ")amp + t bug"
        }
        gui.add(settings)

        val names = setOf("t", "amp")
        val problems by watchingProperty(settings::expression) { checkExpression(it, names) }

        val font = loadFont("demo-data/fonts/IBMPlexMono-Regular.ttf", 16.0)
        val advance = font.glyphMetrics['m']!!.advanceWidth
        val left = 230.0

        extend(gui)
        extend {
            // Show the expression
            drawer.fontMap = font
            drawer.fill = ColorRGBa.WHITE
            drawer.text(settings.expression, left, 100.0)

            // Underline expression problems
            drawer.stroke = ColorRGBa.RED
            drawer.strokeWeight = 2.0
            for (p in problems) {
                drawer.lineSegment(
                    left + p.start * advance, 108.0,
                    left + max(p.end, p.start + 1) * advance, 108.0
                )
            }

            // Show problems as text
            drawer.fill = ColorRGBa.fromHex("#ff8080")
            problems.forEachIndexed { i, p ->
                drawer.text("${p.start}..${p.end}: ${p.message}", left, 160.0 + i * 30.0)
            }

            // Display the resulting value when the syntax can be parsed
            if (problems.isEmpty()) {
                val value = runCatching { evaluateExpression(settings.expression, mapOf("t" to seconds, "amp" to 2.0)) }
                drawer.fill = ColorRGBa.fromHex("#80ff80")
                drawer.text("= ${value.getOrElse { it.message }}", left, 160.0)
            }
        }
    }
}
