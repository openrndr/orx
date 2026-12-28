import org.openrndr.application
import org.openrndr.color.ColorRGBa
import org.openrndr.extra.camera.Orbital
import org.openrndr.extra.mesh.halfedge.HalfEdgeMesh
import org.openrndr.extra.mesh.halfedge.bevelEdges
import org.openrndr.extra.mesh.halfedge.loopCut
import org.openrndr.extra.mesh.halfedge.slide
import org.openrndr.math.Vector3
import kotlin.math.abs

/**
 * Half-edge tutorial 6: loop cuts, slides and bevels.
 *
 * [loopCut] cuts across every quad of an edge ring, adding a new edge loop. On the left a box gets two loops round it,
 * drawn in black, and [slide] moves the upper one along the edges that go off it, down towards the other loop or up
 * towards the top, as the mouse moves from left to right. Loops like these give later steps, as subdivision, more to
 * hold on to.
 *
 * [bevelEdges] replaces edges by faces of their own, and the vertices where they meet by faces too. In the middle all
 * edges of a box are bevelled, as wide as the mouse is to the right. On the right only its four upright edges are,
 * each in four segments, which rounds them; the faces of the bevel are pink, those at the vertices red.
 *
 * Drag to orbit, scroll to zoom.
 */
fun main() = application {
    configure {
        width = 720
        height = 720
    }
    program {
        var lines = emptyList<Vector3>()
        val meshes = MouseMeshes { amount ->
            // two loops round a box, each cut across the ring of an upright edge that goes past a height, at that height
            val cut = gridCube(0.6, 1)
            fun cutAt(y: Double): List<Int> {
                val h = cut.edgeList.first { isUpright(cut, it) && (cut.position(cut.origin[it]).y - y) * (cut.position(cut.target(it)).y - y) < 0.0 }
                val from = cut.position(cut.origin[h]).y
                return cut.loopCut(h, (y - from) / (cut.position(cut.target(h)).y - from))
            }
            val first = cutAt(-0.1)
            val second = cutAt(0.1)
            // slid towards one side or the other, by less than nothing to the right of the way the loop goes
            cut.slide(second, -0.9 + 1.8 * amount)
            val moved = cut.movedBy(Vector3(-0.9, 0.0, 0.0))
            lines = moved.edgeLines(first + second)

            val all = gridCube(0.6, 1)
            val (allAlong, allAt) = all.bevelEdges(0.01 + 0.09 * amount)

            val rounded = gridCube(0.6, 1)
            val uprights = rounded.edgeList.filter { isUpright(rounded, it) }
            val (roundAlong, roundAt) = rounded.bevelEdges(0.01 + 0.15 * amount, uprights, segments = 4)

            fun tint(along: List<Int>, at: List<Int>) = { f: Int -> if (f in at) ColorRGBa.RED else if (f in along) HALF_EDGE_PINK else ColorRGBa.WHITE }
            listOf(
                moved.edged(),
                all.edged(tint = tint(allAlong, allAt)),
                rounded.movedBy(Vector3(0.9, 0.0, 0.0)).edged(tint = tint(roundAlong, roundAt))
            )
        }

        extend(Orbital()) {
            eye = Vector3(0.0, 1.8, 4.6)
            fov = 35.0
            near = 0.02
        }
        extend {
            drawer.clear(HALF_EDGE_GREY)
            for (m in meshes.at(this@program)) m.draw(drawer)
            drawer.screenLines(lines)
        }
        ended.listen { meshes.close() }
    }
}

/** whether the edge of [h] stands upright */
private fun isUpright(mesh: HalfEdgeMesh, h: Int) = abs((mesh.position(mesh.target(h)) - mesh.position(mesh.origin[h])).normalized.y) > 0.9
