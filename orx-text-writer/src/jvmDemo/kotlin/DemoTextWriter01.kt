import org.openrndr.application
import org.openrndr.color.ColorRGBa
import org.openrndr.draw.TextSettingMode
import org.openrndr.draw.isolated
import org.openrndr.draw.loadFont
import org.openrndr.extra.textwriter.writer
import org.openrndr.shape.Rectangle
import kotlin.math.cos

/**
 * Demonstrates [writer]: three lines written with [org.openrndr.extra.textwriter.TextWriter.newLine] into a box, with
 * the horizontal alignment moving between left and right over time.
 */
fun main() {
    application {
        program {
            extend {
                val r = Rectangle.fromCenter(drawer.bounds.center, 200.0, 200.0)
                drawer.isolated {
                    drawer.fill = null
                    drawer.stroke = ColorRGBa.WHITE
                    drawer.rectangle(r)
                }
                drawer.fontMap = loadFont("demo-data/fonts/IBMPlexMono-Regular.ttf", 24.0)
                writer {
                    drawer.drawStyle.textSetting = TextSettingMode.SUBPIXEL
                    style.horizontalAlign = cos(seconds) * 0.5 + 0.5
                    box = r.offsetEdges(-10.0)
                    newLine()
                    text("hello world")
                    newLine()
                    text("this is a test")
                    newLine()
                    text("centered")
                }
            }
        }
    }
}