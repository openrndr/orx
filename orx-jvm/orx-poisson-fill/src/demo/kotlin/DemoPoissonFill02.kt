import org.openrndr.application
import org.openrndr.color.ColorRGBa
import org.openrndr.extra.fx.Post
import org.openrndr.math.Polar
import org.openrndr.poissonfill.PoissonFill

/**
 * Demonstrates how to apply a `PoissonFill` effect to the whole window by using the `Post` extension.
 * This simplifies the program by not having to manually create and update a `RenderTarget`.
 *
 * Clearing the window to transparent is expected when using `PoissonFill`.
 */
fun main() = application {
    program {
        extend(Post()) {
            val pf = PoissonFill()
            post { input, output ->
                pf.apply(input, output)
            }
        }

        extend {
            drawer.stroke = null
            drawer.clear(ColorRGBa.TRANSPARENT)

            drawer.fill = ColorRGBa.RED
            drawer.circle(Polar(60.0 * seconds, 200.0).cartesian + drawer.bounds.center, 20.0)

            drawer.fill = ColorRGBa.BLUE
            drawer.circle(Polar(-50.0 * seconds - 90.0, 200.0).cartesian + drawer.bounds.center, 20.0)
        }
    }
}
