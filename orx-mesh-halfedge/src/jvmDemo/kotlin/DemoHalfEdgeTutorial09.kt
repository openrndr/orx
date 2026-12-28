import org.openrndr.application
import org.openrndr.color.ColorRGBa
import org.openrndr.extra.camera.Orbital
import org.openrndr.extra.mesh.halfedge.HalfEdgeMesh
import org.openrndr.extra.mesh.halfedge.curveThrough
import org.openrndr.extra.mesh.halfedge.loft
import org.openrndr.extra.mesh.halfedge.solidified
import org.openrndr.extra.mesh.halfedge.sweep
import org.openrndr.math.Vector2
import org.openrndr.math.Vector3
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Half-edge tutorial 9: surfaces from curves.
 *
 * Some shapes are easier to describe by curves than to model face by face.
 *
 * On the left, [HalfEdgeMesh.spun] turns a line, the side of a vase from its foot to its mouth, about an axis, as on
 * a lathe. That makes an open surface without any thickness; [solidified] gives it a wall, with faces along its rims
 * where the thickness shows, red. The mouse turns it from a quarter of the way round to all the way round.
 *
 * In the middle, [HalfEdgeMesh.sweep] takes a profile, a star, along a path, the smooth curve that [curveThrough] lays
 * through a few points, and twists it as far as the mouse is to the right.
 *
 * On the right, [HalfEdgeMesh.loft] lays a skin through sections, rings of as many points each, one above the other;
 * with `caps` each end is closed by a face, red.
 *
 * Drag to orbit, scroll to zoom.
 */
fun main() = application {
    configure {
        width = 720
        height = 720
    }
    program {
        // the side of a vase, from the axis under it out and up to its mouth
        val side = listOf(0.0 to -0.4, 0.17 to -0.4, 0.26 to -0.2, 0.27 to -0.04, 0.18 to 0.16, 0.12 to 0.27, 0.15 to 0.4)
            .map { (r, y) -> Vector3(r, y, 0.0) }
        val star = (0 until 10).map { k -> (if (k % 2 == 0) 0.09 else 0.045).let { r -> Vector2(r * cos(PI * k / 5), r * sin(PI * k / 5)) } }
        val path = curveThrough(listOf(Vector3(-0.15, -0.4, 0.0), Vector3(0.1, -0.15, 0.1), Vector3(-0.1, 0.15, -0.1), Vector3(0.1, 0.4, 0.0)), 40)
        val sections = (0..8).map { i ->
            val y = -0.4 + 0.1 * i
            val r = 0.12 + 0.07 * sin(i * 0.9)
            (0 until 24).map { k -> (2.0 * PI * k / 24).let { Vector3(r * cos(it), y, -r * sin(it)) } }
        }

        val meshes = MouseMeshes { amount ->
            val surface = HalfEdgeMesh.spun(side, Vector3.ZERO, Vector3.UNIT_Y, 90.0 + 270.0 * amount, 32)
            val vase = surface.solidified(0.015)
            // its faces are those of the surface and their backs, and after them those along its rims
            val walls = 2 * surface.faceList.size

            val swept = HalfEdgeMesh.sweep(star, path, twist = { t -> 360.0 * amount * t }, caps = true)

            val lofted = HalfEdgeMesh.loft(sections, closed = true, caps = true)
            val skin = lofted.faceList.size - 2

            listOf(
                vase.movedBy(Vector3(-0.8, 0.0, 0.0)).edged { if (it >= walls) ColorRGBa.RED else ColorRGBa.WHITE },
                swept.edged(),
                lofted.movedBy(Vector3(0.8, 0.0, 0.0)).edged { if (it >= skin) ColorRGBa.RED else ColorRGBa.WHITE }
            )
        }

        extend(Orbital()) {
            eye = Vector3(0.6, 1.2, 3.6)
            fov = 35.0
            near = 0.02
        }
        extend {
            drawer.clear(HALF_EDGE_GREY)
            for (m in meshes.at(this@program)) m.draw(drawer)
        }
        ended.listen { meshes.close() }
    }
}
