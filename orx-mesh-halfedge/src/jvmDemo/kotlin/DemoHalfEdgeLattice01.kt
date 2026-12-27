import org.openrndr.application
import org.openrndr.color.ColorRGBa
import org.openrndr.extra.camera.Orbital
import org.openrndr.extra.mesh.halfedge.HalfEdgeMesh
import org.openrndr.extra.mesh.halfedge.subdivide
import org.openrndr.extra.mesh.halfedge.wireframe
import org.openrndr.math.Vector3

/**
 * Rods that meet in balls, by [HalfEdgeMesh]: a geodesic sphere twice, its edges as rods and its vertices as balls,
 * all of it one closed mesh, the rods ending where the balls begin. The balls are larger the further the mouse is to
 * the right, from none, where a joint is only what lies between the ends of its rods. At the top as it is made, the
 * rods white and the joints red, by the groups of their faces; at the bottom rounded once by the subdivision of Catmull
 * and Clark, which only what is closed and one takes: balls and rods flow into each other, all white.
 *
 * Drag to orbit, scroll to zoom.
 */
fun main() = application {
    configure {
        width = 720
        height = 720
    }
    program {
        val shown = mutableListOf<EdgedMesh>()
        var last: Double? = null

        extend(Orbital()) {
            eye = Vector3(0.0, 0.75, -3.6)
            fov = 35.0
            near = 0.02
        }
        extend {
            val amount = mouseAmount(20)
            if (amount != last) {
                last = amount
                shown.forEach { it.close() }
                shown.clear()
                shown += rodsAndBalls(amount * 0.05)
            }
            drawer.clear(HALF_EDGE_GREY)
            for (s in shown) s.draw(drawer)
        }
        ended.listen { shown.forEach { it.close() } }
    }
}

/**
 * the two of the demo, one above the other: the geodesic sphere of 0.42 with its edges as rods of eight sides, 0.011 thick,
 * about balls of [joint]; as made, its rods, group 0, white and its joints, group 1, red, and rounded once, all white
 */
fun rodsAndBalls(joint: Double): List<EdgedMesh> = listOf(false, true).mapIndexed { i, rounded ->
    val frame = geodesicSphere(0.42).movedBy(Vector3(0.0, (0.5 - i) * 1.05, 0.0)).wireframe(0.011, 8, joint = joint)
    if (rounded) frame.subdivide()
    // rounded, the faces between a ball and its rods are neither's
    frame.edged(35.0, edged = false) { if (!rounded && frame.groups[it] == 1) ColorRGBa.RED else ColorRGBa.WHITE }
}
