import org.openrndr.application
import org.openrndr.color.ColorRGBa
import org.openrndr.draw.ColorType
import org.openrndr.draw.colorBuffer
import org.openrndr.draw.isolated
import org.openrndr.draw.loadImage
import org.openrndr.draw.shadeStyle
import org.openrndr.math.Vector2
import org.openrndr.poissonfill.Laplacian
import org.openrndr.poissonfill.LaplacianIntegrator
import org.openrndr.shape.Rectangle

/**
 * Demonstrates how `Laplacian` turns an image into a field that is zero where the image is flat,
 * and how `LaplacianIntegrator` rebuilds the image from that field.
 *
 * The left half of the window shows the field of the photo, magnified, the right half the photo
 * rebuilt from it. The field is computed into a buffer 2 pixels wider and taller than the photo,
 * so that it includes the 1-pixel black border around the photo, which the integrator needs.
 *
 * The faint grid in the field is in the photo too. It comes from the edges of the 8 by 8 pixel
 * blocks of the JPEG compression the photo once went through.
 */
fun main() = application {
    configure {
        width = 640
        height = 480
    }
    program {
        val photo = loadImage("demo-data/images/image-001.png")

        val field = colorBuffer(photo.width + 2, photo.height + 2, type = ColorType.FLOAT32)
        Laplacian().apply(photo, field)
        val rebuilt = LaplacianIntegrator(photo.width, photo.height).process(field)

        // the field is small and has negative values, so show its size, magnified
        val magnify = shadeStyle {
            fragmentTransform = "x_fill.rgb = abs(x_fill.rgb) * 4.0;"
        }

        extend {
            val left = Rectangle(0.0, 0.0, width / 2.0, height.toDouble())

            drawer.image(rebuilt)

            drawer.isolated {
                drawer.shadeStyle = magnify
                // leave out the border
                drawer.image(field, left.movedBy(Vector2(1.0, 1.0)), left)
            }

            drawer.stroke = ColorRGBa.WHITE
            drawer.lineSegment(left.width, 0.0, left.width, left.height)
        }
    }
}
