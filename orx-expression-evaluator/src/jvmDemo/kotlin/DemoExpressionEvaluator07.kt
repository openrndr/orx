import org.openrndr.application
import org.openrndr.color.ColorRGBa
import org.openrndr.extra.expressions.typed.compileFunction2OrNull
import org.openrndr.extra.gui.GUI
import org.openrndr.extra.gui.GUIAppearance
import org.openrndr.extra.parameters.Description
import org.openrndr.extra.parameters.TextParameter
import org.openrndr.extra.propertywatchers.watchingProperty
import org.openrndr.math.Vector2
import org.openrndr.math.Vector3
import org.openrndr.math.transforms.perspective
import org.openrndr.panel.style.defaultStyles

/**
 * A demonstration of using an expression evaluator with math to displace 3D points using
 * `translate`, `rotate`, matrix multiplication, `.div` and `.xyz1`.
 *
 * A 3D wireframe cube is transformed and projected by a typed expression, the way a vertex shader does it.
 *
 * In the expression, `p` is a corner of the cube, a `vec3` with every component -1 or 1.
 * `p.xyz1` makes it a point in homogeneous coordinates, `vec4(p, 1)`, so that it can be multiplied by matrices
 * like `rotate(axis, degrees)`, `translate(v)` and `projection`, a perspective matrix passed in as a constant.
 * `.div` divides x, y and z by w, which gives the position on screen, from -1 to 1.
 *
 * For some funky distortions, try replacing the `0` values inside `rotate` by `p.x` or `p.y`.
 */
fun main() = application {
    configure {
        width = 720
        height = 480
    }
    program {
        val gui = GUI(
            GUIAppearance(ColorRGBa.PINK.shade(0.2).opacify(0.9), 400),
            defaultStyles(controlFontSize = 18.0)
        )
        gui.compartmentsCollapsedByDefault = false

        val settings = @Description("Settings") object {
            @TextParameter("screen position of p and t", order = 10)
            var projection =
                "(projection * translate(vec3(0, 0, -5)) * rotate(vec3(0, 1, 0), t * 40) * rotate(vec3(1, 0, 0), t * 25) * p.xyz1).div"
        }
        gui.add(settings)

        val constants = mapOf("projection" to perspective(60.0, width.toDouble() / height, 0.1, 100.0))
        val projectFunc by watchingProperty(settings::projection) {
            compileFunction2OrNull<Vector3, Double, Vector3>(it, "p", "t", constants::get)
        }

        // the 8 corners of a cube, and its 12 edges, between corners that differ in one coordinate
        val corners = List(8) { i ->
            Vector3(
                if (i and 1 == 0) -1.0 else 1.0,
                if (i and 2 == 0) -1.0 else 1.0,
                if (i and 4 == 0) -1.0 else 1.0
            )
        }
        val edges = (0 until 8).flatMap { a -> listOf(1, 2, 4).filter { a and it == 0 }.map { a to (a or it) } }

        extend(gui)
        extend {
            // nothing is drawn while the expression can't be compiled or doesn't give a vec3
            val cornersProjected = runCatching { corners.map { projectFunc!!(it, seconds) } }.getOrNull() ?: return@extend
            val corners2D = cornersProjected.map { Vector2((it.x * 0.5 + 0.5) * width, (0.5 - it.y * 0.5) * height) }
            drawer.stroke = ColorRGBa.PINK
            drawer.strokeWeight = 2.0
            drawer.lineSegments(edges.flatMap { (a, b) -> listOf(corners2D[a], corners2D[b]) })
            drawer.circles(corners2D, 4.0)
        }
    }
}
