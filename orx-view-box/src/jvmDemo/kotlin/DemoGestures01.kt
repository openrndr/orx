import org.openrndr.application
import org.openrndr.extra.shapes.primitives.grid
import org.openrndr.extra.viewbox.viewBox

/**
 * Demonstrates how view boxes receive pinch gestures. The window is split
 * into two view boxes, each drawing a circle. A pinch gesture (on a touch
 * screen or trackpad) scales the circle of the view box under the cursor.
 *
 * Gesture events are forwarded only to the view box that has input focus,
 * so each circle can be resized independently.
 *
 */
fun main() = application {
    configure {
        width = 720
        height = 720
    }
    program {

        val grid = drawer.bounds.grid(2, 1).flatten()

        val viewBoxes = grid.map {
            viewBox(it) {
                var radius = 100.0
                gestures.pinchUpdated.listen {
                    radius *= it.scale
                }
                extend {
                    drawer.circle(drawer.bounds.center, radius)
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
