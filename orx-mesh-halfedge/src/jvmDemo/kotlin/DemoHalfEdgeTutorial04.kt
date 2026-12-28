import org.openrndr.application
import org.openrndr.color.ColorRGBa
import org.openrndr.draw.loadFont
import org.openrndr.extra.camera.Orbital
import org.openrndr.extra.mesh.halfedge.HalfEdgeMesh
import org.openrndr.extra.mesh.halfedge.Selection
import org.openrndr.extra.mesh.halfedge.edgeLoop
import org.openrndr.extra.mesh.halfedge.edgeRing
import org.openrndr.extra.mesh.halfedge.faceLoop
import org.openrndr.extra.mesh.halfedge.selectFaces
import org.openrndr.math.Vector3
import kotlin.math.roundToInt

/**
 * Half-edge tutorial 4: selections and loops.
 *
 * Most modelling works on part of a mesh. A [Selection] is a set of vertex, edge or face numbers that knows its mesh,
 * so it can grow, shrink, find its outline, or give the vertices of its faces. Pass it to anything that takes numbers.
 *
 * On the left, [selectFaces] picks the faces that face up, red, and [Selection.grown] adds the faces next to them,
 * once for each step the mouse is to the right, pink. Its [Selection.outline] is drawn in black.
 *
 * On a mesh of quads the half-edges also lead along rows. On the right, the [edgeLoop] of an edge, black, goes on
 * straight through every vertex with four edges, here all round the ball. The [edgeRing] of an edge goes sideways
 * across quads, and [faceLoop] gives the quads it crosses: a band, pink and yellow. The mouse moves the pink band up.
 * Loops and rings go on until they come round, or stop at a vertex with other than four edges, such as the corners of
 * the cube the ball was made of.
 *
 * Drag to orbit, scroll to zoom.
 */
fun main() = application {
    configure {
        width = 720
        height = 720
    }
    program {
        val n = 6
        val cube = gridCube(1.0, n)
        // a half-edge of the front of the cube near a place: those along y for rings across, along x for rings up
        fun edgeAt(place: Vector3) = cube.edgeList.minBy { h -> ((cube.position(cube.origin[h]) + cube.position(cube.target(h))) * 0.5 - place).length }
        // the ball: the same mesh, its vertices pushed out to a sphere, so the loops can be found on the cube
        val ball = cube.copy().apply { for (v in vertexList) position(v, position(v).normalized * 0.55) }
        val font = loadFont("demo-data/fonts/IBMPlexMono-Regular.ttf", 14.0)
        var caption = emptyList<String>()
        var lines = emptyList<Vector3>()

        val meshes = MouseMeshes(n) { amount ->
            val steps = (amount * n).roundToInt()

            val left = ball.movedBy(Vector3(-0.65, 0.0, 0.0))
            val up = left.selectFaces { left.faceNormal(it).normalized.y > 0.75 }
            val grown = up.grown(steps)

            val right = ball.movedBy(Vector3(0.65, 0.0, 0.0))
            val row = steps.coerceAtMost(n - 1)
            val across = right.faceLoop(edgeAt(Vector3(0.0, (row + 0.5) / n - 0.5, 0.5)))
            val upward = right.faceLoop(edgeAt(Vector3(0.5 / n, 0.0, 0.5)))
            val loop = right.edgeLoop(edgeAt(Vector3(0.0, 0.5 / n, 0.5)))

            lines = left.edgeLines(grown.outline()) + right.edgeLines(loop)
            caption = listOf(
                "${up.size} faces facing up, grown $steps times: ${grown.size} faces, ${grown.outline().size} edges round them",
                "an edge loop of ${loop.size} edges, an edge ring of ${right.edgeRing(edgeAt(Vector3(0.0, 0.5 / n, 0.5))).size} edges",
                "face loops of ${across.size} and ${upward.size} faces"
            )
            listOf(
                left.edged { if (it in up) ColorRGBa.RED else if (it in grown) HALF_EDGE_PINK else ColorRGBa.WHITE },
                right.edged { if (it in across) HALF_EDGE_PINK else if (it in upward) HALF_EDGE_YELLOW else ColorRGBa.WHITE }
            )
        }

        extend(Orbital()) {
            eye = Vector3(0.0, 1.4, 3.6)
            fov = 35.0
            near = 0.02
        }
        extend {
            drawer.clear(HALF_EDGE_GREY)
            for (m in meshes.at(this@program)) m.draw(drawer)
            drawer.screenLines(lines)
            drawer.caption(font, caption)
        }
        ended.listen { meshes.close() }
    }
}
