import org.openrndr.application
import org.openrndr.color.ColorRGBa
import org.openrndr.draw.isolated
import org.openrndr.extra.camera.Orbital
import org.openrndr.extra.mesh.halfedge.HalfEdgeMesh
import org.openrndr.extra.mesh.halfedge.intersect
import org.openrndr.extra.mesh.halfedge.subtract
import org.openrndr.extra.mesh.halfedge.union
import org.openrndr.math.Vector3

/**
 * Booleans, by [HalfEdgeMesh]: a cube, white, and a ball, pink, at the top left as they are, through each other; at
 * the top right the two made one, [union]; at the bottom left the cube less the ball, [subtract]; and at the bottom
 * right what is in both, [intersect]. Each face keeps the color of the one it was cut from, and the sides of the cube
 * come back whole, less what was cut away, not in the slivers the cutting left. The mouse moves the ball across the
 * cube, from the left of the window to the right.
 *
 * Drag to orbit, scroll to zoom.
 */
fun main() = application {
    configure {
        width = 720
        height = 720
    }
    program {
        val pink = ColorRGBa(250 / 255.0, 120 / 255.0, 120 / 255.0)
        val cube = gridCube(0.7, 1).also { m -> for (f in m.faceList) m.group(f, 1) }
        val ball = geodesicSphere(0.36).also { m -> for (f in m.faceList) m.group(f, 2) }
        // the four, side by side, two by two
        val places = listOf(Vector3(-0.6, 0.6, 0.0), Vector3(0.6, 0.6, 0.0), Vector3(-0.6, -0.6, 0.0), Vector3(0.6, -0.6, 0.0))
        val shown = mutableListOf<EdgedMesh>()
        var last: Double? = null

        extend(Orbital()) {
            eye = Vector3(0.0, 0.0, 4.6)
            fov = 35.0
            near = 0.02
        }
        extend {
            val amount = mouseAmount(30)
            if (amount != last) {
                last = amount
                shown.forEach { it.close() }
                shown.clear()
                val moved = ball.movedBy(Vector3(-0.5 + amount, 0.2, 0.2))
                val made = listOf(cube.union(moved), cube.subtract(moved), cube.intersect(moved))
                fun tinted(m: HalfEdgeMesh) = m.edged { if (m.group(it) == 2) pink else ColorRGBa.WHITE }
                shown += tinted(cube.copy())
                shown += tinted(moved)
                shown += made.map { tinted(it) }
            }
            drawer.clear(HALF_EDGE_GREY)
            // the cube and the ball both in the first place
            val at = listOf(places[0], places[0]) + places.drop(1)
            for ((s, p) in shown.zip(at)) drawer.isolated {
                translate(p)
                // turned, so that three sides of the cube show
                rotate(Vector3.UNIT_X, 25.0)
                rotate(Vector3.UNIT_Y, -35.0)
                s.draw(this)
            }
        }
        ended.listen { shown.forEach { it.close() } }
    }
}
