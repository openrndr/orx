import org.openrndr.application
import org.openrndr.extra.camera.Orbital
import org.openrndr.extra.mesh.halfedge.bend
import org.openrndr.extra.mesh.halfedge.displace
import org.openrndr.extra.mesh.halfedge.smooth
import org.openrndr.extra.mesh.halfedge.taper
import org.openrndr.extra.mesh.halfedge.twist
import org.openrndr.math.Vector3
import kotlin.math.sin

/**
 * Half-edge tutorial 8: deforming.
 *
 * A deformer moves vertices and changes nothing else: the faces and what is next to what stay as they were. It needs
 * vertices to move, so each of these columns is a box of ten by ten squares a side, stretched up.
 *
 * From left to right, as far as the mouse is to the right: [twist] turns the column about its axis, more the higher
 * up; [bend] lays it round an arc; [taper] makes it narrower towards the top; and [displace] moves every vertex along
 * its normal by an amount of its own, here rings by the height, after which [smooth] rounds off what that leaves, keeping
 * the edges of the box sharp.
 *
 * Drag to orbit, scroll to zoom.
 */
fun main() = application {
    configure {
        width = 720
        height = 720
    }
    program {
        // a column from the floor at y = -0.5 up to 0.5
        val column = gridCube(1.0, 10).apply { for (v in vertexList) position(v, position(v) * Vector3(0.22, 1.0, 0.22)) }
        val floor = Vector3(0.0, -0.5, 0.0)

        val meshes = MouseMeshes { amount ->
            val twisted = column.copy().apply { twist(floor, Vector3.UNIT_Y, 180.0 * amount, 0.0, 1.0) }
            val bent = column.copy().apply { bend(floor, Vector3.UNIT_Y, Vector3.UNIT_X, 60.0 * amount, 0.0, 1.0) }
            val tapered = column.copy().apply { taper(floor, Vector3.UNIT_Y, 1.0 - 0.8 * amount, 0.0, 1.0) }
            val rippled = column.copy().apply {
                displace { v -> 0.05 * amount * sin(position(v).y * 12.0) }
                smooth(2, keepSharp = 60.0)
            }
            listOf(twisted, bent, tapered, rippled).mapIndexed { i, m -> m.movedBy(Vector3(-1.05 + 0.7 * i, 0.0, 0.0)).edged() }
        }

        extend(Orbital()) {
            eye = Vector3(0.0, 0.8, 3.9)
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
