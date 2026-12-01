import org.openrndr.application
import org.openrndr.color.ColorRGBa
import org.openrndr.extra.expressions.typed.compileFunction2OrNull
import org.openrndr.extra.gui.GUI
import org.openrndr.extra.gui.GUIAppearance
import org.openrndr.extra.parameters.Description
import org.openrndr.extra.parameters.TextParameter
import org.openrndr.extra.propertywatchers.watchingProperty
import org.openrndr.math.Vector2
import org.openrndr.panel.style.defaultStyles

/**
 * Demonstrates the use of the typed evaluator.
 *
 * `compileFunction2OrNull` is used to compile a function that takes 2 arguments: `p: Vector2` containing the
 * normalized position, and `t: Double` representing the current time in seconds. The compiled function
 * returns an `ColorRGBa` value for that position and time.
 *
 * Unlike the untyped evaluator, the typed evaluator works with vectors and colors.
 *
 * [watchingProperty] recompiles the expression only when its text changes. If the text can't be compiled,
 * the function is null and a default `GRAY` color is used.
 */
fun main() = application {
    configure {
        width = 720
        height = 480
    }
    program {
        val gui = GUI(
            GUIAppearance(ColorRGBa.PINK.shade(0.2).opacify(0.9)),
            defaultStyles(controlFontSize = 18.0)
        )
        gui.compartmentsCollapsedByDefault = false

        val settings = @Description("Settings") object {
            @TextParameter("color of p and t", order = 10)
            var expression = "rgb(mix(vec3(.1, .2, .5), vec3(1, .6, .2), smoothstep(.6, .7, mod(p.x*p.y*5+t,1))))"
        }
        gui.add(settings)

        val color by watchingProperty(settings::expression) {
            compileFunction2OrNull<Vector2, Double, ColorRGBa>(it, "p", "t")
        }

        extend(gui)
        extend {
            val columns = 36
            val rows = 24
            val cellWidth = width / columns.toDouble()
            val cellHeight = height / rows.toDouble()
            drawer.stroke = null
            drawer.rectangles {
                for (y in 0 until rows) {
                    for (x in 0 until columns) {
                        val p = Vector2(x / (columns - 1.0), y / (rows - 1.0))
                        fill = runCatching { color?.invoke(p, seconds) }.getOrNull() ?: ColorRGBa.GRAY
                        rectangle(x * cellWidth, y * cellHeight, cellWidth, cellHeight)
                    }
                }
            }
        }
    }
}
