import org.openrndr.application
import org.openrndr.color.ColorRGBa
import org.openrndr.events.Event
import org.openrndr.extra.timer.repeat

/**
 * This demonstrates how to combine `repeat {}` with a postponed event to trigger drawing.
 *
 * Note that drawing something during just one animation frame may be hard to notice,
 * or even missed in web browsers.
 * 
 * See DemoRepeat03.kt for a better approach.
 */
fun main() = application {
    program {
        val event = Event<Any?>(postpone = true)
        event.listen {
            drawer.circle(width / 2.0, height / 2.0, 200.0)
            println("seconds = $seconds")
        }
        repeat(2.0) {
            // -- we can not draw here, so we relay the repeat signal to the event
            event.trigger(null)
        }
        extend {
            drawer.clear(ColorRGBa.PINK)
            // -- by explicitly calling deliver we know that the drawing code in the listener will be
            // -- executed exactly here
            event.deliver()
        }
    }
}
