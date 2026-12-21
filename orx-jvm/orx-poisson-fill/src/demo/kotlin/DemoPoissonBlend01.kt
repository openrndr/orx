import org.openrndr.application
import org.openrndr.color.ColorRGBa
import org.openrndr.draw.colorBuffer
import org.openrndr.draw.isolatedWithTarget
import org.openrndr.draw.loadImage
import org.openrndr.draw.renderTarget
import org.openrndr.extra.shadestyles.fills.clip.clip
import org.openrndr.math.Vector2
import org.openrndr.poissonfill.PoissonBlend
import org.openrndr.shape.Rectangle
import kotlin.math.sin

/**
 * Demonstrates how `PoissonBlend` pastes part of one image onto another without a visible seam.
 *
 * A circle around the cheetah's head is copied into a transparent `RenderTarget`, at a spot that
 * slides back and forth over the out-of-focus grass at the top right. The copy is the square of the
 * photo around the head, drawn with the `clip` shade style from orx-shade-styles to keep only the
 * circle inside it. `PoissonBlend` then pastes that copy onto the photo and shifts its colors to
 * match the grass around it.
 *
 * If the mouse pointer is on the right half of the window, the copy is drawn on top of the photo
 * as-is, which shows where the seam would be.
 */
fun main() = application {
    configure {
        width = 640
        height = 480
    }
    program {
        val photo = loadImage("demo-data/images/image-001.png")
        val head = Rectangle.fromCenter(Vector2(188.0, 115.0), 120.0)

        // keeps the circle that fits in whatever is drawn
        val circle = clip {
            circle { }
        }

        val copy = renderTarget(width, height) { colorBuffer() }
        val blended = colorBuffer(width, height)
        val blend = PoissonBlend()

        extend {
            val position = Vector2(505.0 + 60.0 * sin(seconds * 0.5), 75.0)

            drawer.isolatedWithTarget(copy) {
                clear(ColorRGBa.TRANSPARENT)
                shadeStyle = circle
                image(photo, head, Rectangle.fromCenter(position, head.width))
            }

            if (mouse.position.x < width / 2.0) {
                blend.apply(arrayOf(photo, copy.colorBuffer(0)), blended)
                drawer.image(blended)
            } else {
                drawer.image(photo)
                drawer.image(copy.colorBuffer(0))
            }
        }
    }
}
