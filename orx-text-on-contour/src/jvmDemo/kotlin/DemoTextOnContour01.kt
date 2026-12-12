import org.openrndr.application
import org.openrndr.draw.loadFont
import org.openrndr.extra.shapes.rectify.rectified
import org.openrndr.extra.textoncontour.textOnContour
import org.openrndr.shape.Circle

/**
 * Demonstrates [textOnContour]: text along a circle, drawn with the font map of the drawer, the simplest way to place
 * text on a contour.
 */
fun main() = application {
    configure {
        width = 720
        height = 720
    }
    program {
        extend {
            drawer.fontMap = loadFont("demo-data/fonts/IBMPlexMono-Regular.ttf", 32.0)
            val c = Circle(drawer.bounds.center, 200.0).contour.rectified()
            drawer.textOnContour("The wheels of the bus go round and round.", c)
            //drawer.textOnContour("The wheels of the bus go round and round.", c, c.contour.length / 2.0)
        }
    }
}