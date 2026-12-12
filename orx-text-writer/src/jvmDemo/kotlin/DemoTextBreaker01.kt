import org.openrndr.application
import org.openrndr.color.ColorRGBa
import org.openrndr.draw.TextSettingMode
import org.openrndr.draw.isolated
import org.openrndr.draw.loadFont
import org.openrndr.extra.textwriter.writer
import org.openrndr.shape.Rectangle
import kotlin.math.cos

/**
 * Demonstrates how [writer] breaks text: a long sentence wraps at the edges of a box whose height changes over time.
 * The `ellipsis` is disabled, so text that does not fit is cut off without marking it.
 */
fun main() {
    application {
        program {
            extend {
                val r = Rectangle.fromCenter(drawer.bounds.center, 200.0, 175.0 + cos(seconds) * 80.0)
                drawer.isolated {
                    drawer.fill = null
                    drawer.stroke = ColorRGBa.WHITE
                    drawer.rectangle(r)
                }
                drawer.fontMap = loadFont("demo-data/fonts/IBMPlexMono-Regular.ttf", 24.0)
                writer {
                    drawer.drawStyle.textSetting = TextSettingMode.SUBPIXEL
                    style.horizontalAlign = 0.0
                    style.verticalAlign = 0.0
                    box = r.offsetEdges(-10.0)
                    ellipsis = null
                    text("Hello is this text clipped properly? I sure hope so! Even more text just to make sure the whole thing is filled. And more and more and more test test test")
                }
            }
        }
    }
}