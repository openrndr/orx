import org.openrndr.PointerTracker
import org.openrndr.application
import org.openrndr.color.ColorRGBa
import org.openrndr.extra.shapes.primitives.grid
import org.openrndr.extra.viewbox.viewBox

/**
 * Demonstrates how view boxes receive pointer events. The window is split
 * into two view boxes. Each one uses a `PointerTracker` to follow the active
 * pointers (for example, fingers on a touch screen) and draws a circle at each
 * of them. The circles in the left view box are pink.
 *
 * Pointer positions are translated to be relative to the top-left
 * corner of each view box.
 *
 */
fun main() = application {
    configure {
        width = 720
        height = 720
    }
    program {

        val grid = drawer.bounds.grid(2, 1).flatten()

        val viewBoxes = grid.mapIndexed { index, it ->
            viewBox(it) {
                val pt = PointerTracker(pointers)
                extend {
                    if (index == 0) {
                        drawer.fill = ColorRGBa.PINK
                    }
                    drawer.circles(pt.pointers.map { it.value.position }, 10.0)
                }
            }
        }

        extend {
            for (viewBox in viewBoxes) {
                viewBox.draw()
            }
        }

    }
}
