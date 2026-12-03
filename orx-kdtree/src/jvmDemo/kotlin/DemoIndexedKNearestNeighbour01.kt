import org.openrndr.application
import org.openrndr.color.ColorRGBa
import org.openrndr.draw.loadFont
import org.openrndr.extra.kdtree.findKNearest
import org.openrndr.extra.kdtree.kdTree
import org.openrndr.math.Vector2
import org.openrndr.shape.LineSegment
import kotlin.random.Random

/**
 * Demonstrates a KD-tree that returns the indices of the points it finds, not only their positions.
 *
 * Building the tree from `points.withIndex()` makes every query return `IndexedValue`s, which carry
 * both the position of a point and its index in the original list. The index is used to update data
 * kept in a parallel array: each of the 7 points nearest to the cursor is heated up, and its heat slowly
 * fades afterward, leaving a trail behind the cursor. The index of each nearest point is written next to it.
 */
fun main() = application {
    configure {
        width = 720
        height = 720
    }

    program {
        val random = Random(0)
        val points = List(400) {
            Vector2(random.nextDouble() * width, random.nextDouble() * height)
        }
        val heat = DoubleArray(points.size)
        val tree = points.withIndex().kdTree()
        val font = loadFont("demo-data/fonts/IBMPlexMono-Regular.ttf", 16.0)

        extend {
            val kNearest = tree.findKNearest(mouse.position, k = 7)
            for ((index, _) in kNearest) {
                heat[index] = 1.0
            }

            drawer.circles {
                for ((index, point) in points.withIndex()) {
                    fill = ColorRGBa.WHITE.mix(ColorRGBa.RED, heat[index])
                    circle(point, 5.0 + 5.0 * heat[index])
                }
            }
            for (index in heat.indices) {
                heat[index] *= 0.98
            }

            drawer.stroke = ColorRGBa.RED
            drawer.strokeWeight = 2.0
            drawer.lineSegments(kNearest.map { LineSegment(mouse.position, it.value) })

            drawer.fontMap = font
            drawer.fill = ColorRGBa.WHITE
            for ((index, point) in kNearest) {
                drawer.text("$index", point + Vector2(12.0, -12.0))
            }
        }
    }
}
