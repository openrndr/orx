import org.openrndr.application
import org.openrndr.color.ColorRGBa
import org.openrndr.extra.timer.repeat
import org.openrndr.math.map

/**
 * Shows how a `repeat` block can update a variable used
 * for rendering. The `opacity` is calculated on every frame
 * from the time since `lastTick`, fading from 1.0 to 0.0 over
 * one second. Every 2 seconds, `lastTick` is updated to restart
 * the fade, creating a looping effect.
 *
 * The demo also shows how to cancel the repeating interval,
 * and how to check if it's still active or not. When the
 * mouse is clicked, the timer is canceled and the background
 * color turns gray.
 */
fun main() = application {
    program {
        var lastTick = seconds
        val timer = repeat(2.0) {
            lastTick = seconds
        }
        extend {
            val opacity = seconds.map(lastTick, lastTick + 1.0, 1.0, 0.0, true)
            drawer.clear(if (timer.isActive) ColorRGBa.PINK else ColorRGBa.GRAY)
            drawer.stroke = ColorRGBa.BLACK.opacify(opacity)
            drawer.fill = ColorRGBa.WHITE.opacify(opacity)
            drawer.circle(width / 2.0, height / 2.0, 200.0)
        }
        mouse.buttonDown.listen {
            timer.cancel()
            println("timer stopped")
        }
    }
}
