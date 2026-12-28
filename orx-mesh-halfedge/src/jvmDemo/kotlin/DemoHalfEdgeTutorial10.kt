import org.openrndr.application
import org.openrndr.color.ColorRGBa
import org.openrndr.draw.isolated
import org.openrndr.extra.camera.Orbital
import org.openrndr.extra.mesh.halfedge.HalfEdgeMesh
import org.openrndr.extra.mesh.halfedge.intersect
import org.openrndr.extra.mesh.halfedge.slice
import org.openrndr.extra.mesh.halfedge.subtract
import org.openrndr.extra.mesh.halfedge.toObj
import org.openrndr.extra.mesh.halfedge.union
import org.openrndr.math.Vector3

/**
 * Half-edge tutorial 10: booleans and slices.
 *
 * Closed meshes can be combined as solids. A cube, white, and a ball, pink, each with its faces in a group of its own,
 * so that what comes of them can still tell them apart. At the top left [union] makes them one, at the top right
 * [subtract] takes the ball out of the cube, and at the bottom left [intersect] keeps what is in both: the sides of
 * the cube, cut round by the ball. The mouse moves the ball through the cube from left to right. Faces that the cutting
 * cut into pieces are made whole again, less what was cut away.
 *
 * At the bottom right what is in both is cut by a slanted plane with [slice]: what is behind the plane is taken away,
 * and with `cap` the hole this leaves is closed, red.
 *
 * What comes out is a [HalfEdgeMesh] again, to go on modelling with, to draw with toMeshData, or to save as the text of
 * an obj file with [toObj].
 *
 * Drag to orbit, scroll to zoom.
 */
fun main() = application {
    configure {
        width = 720
        height = 720
    }
    program {
        val cube = gridCube(0.6, 1).apply { for (f in faceList) group(f, 1) }
        val ball = geodesicSphere(0.32).apply { for (f in faceList) group(f, 2) }
        val places = listOf(Vector3(-0.55, 0.55, 0.0), Vector3(0.55, 0.55, 0.0), Vector3(-0.55, -0.55, 0.0), Vector3(0.55, -0.55, 0.0))

        val meshes = MouseMeshes(30) { amount ->
            val moved = ball.movedBy(Vector3(-0.45 + 0.9 * amount, 0.2, 0.2))
            val both = cube.intersect(moved)
            val sliced = both.copy()
            // cut by a plane facing down and a little away from the camera, so that the cap faces up and towards it
            val caps = sliced.slice(Vector3(0.1, 0.1, 0.1), Vector3(-0.3, -1.0, -0.4)).toSet()
            listOf(cube.union(moved), cube.subtract(moved), both, sliced).map { m ->
                m.edged { f -> if (m === sliced && f in caps) ColorRGBa.RED else if (m.group(f) == 2) HALF_EDGE_PINK else ColorRGBa.WHITE }
            }
        }

        extend(Orbital()) {
            eye = Vector3(0.0, 0.0, 4.2)
            fov = 35.0
            near = 0.02
        }
        extend {
            drawer.clear(HALF_EDGE_GREY)
            for ((m, at) in meshes.at(this@program).zip(places)) drawer.isolated {
                translate(at)
                // turned, so that three sides of the cube show
                rotate(Vector3.UNIT_X, 25.0)
                rotate(Vector3.UNIT_Y, -35.0)
                m.draw(this)
            }
        }
        ended.listen { meshes.close() }
    }
}
