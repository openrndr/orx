import org.openrndr.application
import org.openrndr.color.ColorRGBa
import org.openrndr.draw.loadFont
import org.openrndr.extra.camera.Orbital
import org.openrndr.extra.mesh.halfedge.HalfEdgeMesh
import org.openrndr.extra.mesh.halfedge.index
import org.openrndr.math.Vector3
import org.openrndr.math.Vector4

/**
 * Half-edge tutorial 2: getting around.
 *
 * Every edge of a [HalfEdgeMesh] is two half-edges, one going each way. A half-edge is a number, and its twin, the
 * other half of its edge, is the number next to it: [HalfEdgeMesh.twin]. For each half-edge the mesh keeps the vertex
 * it leaves, `origin`, the face on its left, `face`, and the half-edge after it round that face, `next`. With these
 * you can get from any vertex, edge or face to everything next to it.
 *
 * Move the mouse over the mesh. The face under it is red. Its half-edges are the black arrows, found by following
 * `next` round the face, [HalfEdgeMesh.faceEdges]. The twin of each arrow, white, lies in the face across that edge,
 * pink, and goes the other way. The faces round the corner nearest the mouse are yellow: the faces of the half-edges
 * that leave that vertex, [HalfEdgeMesh.outgoing]. The face under the mouse is found with an [index] of the mesh, which
 * casts the line from the camera through the mouse.
 *
 * Drag to orbit, scroll to zoom.
 */
fun main() = application {
    configure {
        width = 720
        height = 720
    }
    program {
        // a cube of three by three squares a side, puffed halfway to a ball
        val mesh = gridCube(1.0, 3).apply {
            for (v in vertexList) position(v, position(v) * 0.5 + position(v).normalized * 0.4)
        }
        val index = mesh.index()
        val font = loadFont("demo-data/fonts/IBMPlexMono-Regular.ttf", 14.0)

        var picked: Pair<Int, Int>? = null
        var shown: EdgedMesh? = null
        var arrows = emptyList<Vector3>()
        var twins = emptyList<Vector3>()
        var lines = emptyList<String>()

        extend(Orbital()) {
            eye = Vector3(0.6, 0.8, 2.6)
            fov = 35.0
            near = 0.02
        }
        extend {
            // the line from the camera through the mouse, from the near side of what the camera sees to the far side
            val back = (drawer.projection * drawer.view).inversed
            fun at(depth: Double) = (back * Vector4(2.0 * mouse.position.x / width - 1.0, 1.0 - 2.0 * mouse.position.y / height, depth, 1.0)).let { it.xyz / it.w }
            val from = at(-1.0)
            val way = at(1.0) - from
            val hit = index.raycast(from, way)
            val face = hit?.first ?: -1
            // the corner of that face nearest to where the line meets it
            val corner = if (hit == null) -1 else (from + way * hit.second).let { p -> mesh.faceVertices(face).minBy { (mesh.position(it) - p).squaredLength } }

            if (face to corner != picked) {
                picked = face to corner
                shown?.close()
                val round = if (face < 0) emptyList() else mesh.faceEdges(face)
                val across = round.map { mesh.face[mesh.twin(it)] }.toSet()
                val about = if (corner < 0) emptySet() else mesh.outgoing(corner).map { mesh.face[it] }.toSet()
                shown = mesh.edged { f ->
                    when (f) {
                        face -> ColorRGBa.RED
                        in about -> HALF_EDGE_YELLOW
                        in across -> HALF_EDGE_PINK
                        else -> ColorRGBa.WHITE
                    }
                }
                arrows = round.flatMap { mesh.halfEdgeArrow(it) }
                twins = round.flatMap { mesh.halfEdgeArrow(mesh.twin(it)) }
                lines = if (face < 0) listOf("move the mouse over the mesh") else listOf(
                    "face $face has ${mesh.sides(face)} sides, its half-edges round it: ${round.joinToString()}",
                    "their twins, across: ${round.joinToString { mesh.twin(it).toString() }}",
                    "the faces across: ${round.joinToString { mesh.face[mesh.twin(it)].toString() }}",
                    "vertex $corner has ${mesh.valence(corner)} edges, leaving it: ${mesh.outgoing(corner).joinToString()}"
                )
            }

            drawer.clear(HALF_EDGE_GREY)
            shown?.draw(drawer)
            drawer.screenLines(arrows, ColorRGBa.BLACK, 2.0)
            drawer.screenLines(twins, ColorRGBa.WHITE, 2.0)
            drawer.caption(font, lines)
        }
        ended.listen { shown?.close() }
    }
}
