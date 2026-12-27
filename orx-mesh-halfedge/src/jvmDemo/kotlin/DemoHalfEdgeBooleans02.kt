import org.openrndr.application
import org.openrndr.color.ColorHSVa
import org.openrndr.color.ColorRGBa
import org.openrndr.draw.isolated
import org.openrndr.extra.camera.Orbital
import org.openrndr.extra.mesh.halfedge.HalfEdgeMesh
import org.openrndr.extra.mesh.halfedge.ofSolid
import org.openrndr.extra.mesh.halfedge.toSolid
import org.openrndr.math.Matrix44
import org.openrndr.math.Vector3
import org.openrndr.math.transforms.rotate

/**
 * The faces a boolean gives, by [HalfEdgeMesh.ofSolid]: a cube with three bars taken out of it, one along each way,
 * turned about a slant as far as the mouse is to the right, each face a color of its own. Cutting one by the other
 * cuts the faces of both into pieces along the planes of the other, many of them slivers. At the top as the cutting
 * leaves them, `joined = false`; at the bottom as [org.openrndr.extra.mesh.halfedge.subtract] gives them, the pieces
 * of each face made one again and the vertices that leaves along straight edges taken out: the sides of the cube whole
 * but for the holes, each one face with a bridge to its hole.
 *
 * Drag to orbit, scroll to zoom.
 */
fun main() = application {
    configure {
        width = 720
        height = 720
    }
    program {
        val cube = gridCube(0.8, 1)
        // a bar of a third of the cube across, longer than it, along z
        val bar = gridCube(1.0, 1).also { m -> for (v in m.vertexList) m.position(v, m.position(v) * Vector3(0.28, 0.28, 1.2)) }
        val shown = mutableListOf<EdgedMesh>()
        var last: Double? = null

        extend(Orbital()) {
            eye = Vector3(1.4, 1.1, 3.4)
            fov = 35.0
            near = 0.02
        }
        extend {
            val amount = mouseAmount(30)
            if (amount != last) {
                last = amount
                shown.forEach { it.close() }
                shown.clear()
                val turn = Matrix44.rotate(Vector3(1.0, 1.0, 0.0).normalized, amount * 40.0)
                // the bar along each of the three ways, all turned
                val bars = listOf(Matrix44.rotate(Vector3.UNIT_X, 0.0), Matrix44.rotate(Vector3.UNIT_Y, 90.0), Matrix44.rotate(Vector3.UNIT_X, 90.0)).map { way ->
                    bar.copy().also { m -> for (v in m.vertexList) m.position(v, (turn * way * m.position(v).xyz1).xyz) }
                }
                var solid = cube.toSolid()
                for (b in bars) solid = solid.subtract(b.toSolid())
                for (joined in listOf(false, true)) {
                    val made = HalfEdgeMesh.ofSolid(solid, joined = joined)
                    // each face its own color, one after another round the colors
                    val order = made.faceList.withIndex().associate { (i, f) -> f to i }
                    shown += made.edged { f -> ColorHSVa((order.getValue(f) * 137.508) % 360.0, 0.4, 1.0).toRGBa() }
                }
            }
            drawer.clear(HALF_EDGE_GREY)
            for ((s, y) in shown.zip(listOf(0.55, -0.55))) drawer.isolated {
                translate(0.0, y, 0.0)
                s.draw(this)
            }
        }
        ended.listen { shown.forEach { it.close() } }
    }
}
