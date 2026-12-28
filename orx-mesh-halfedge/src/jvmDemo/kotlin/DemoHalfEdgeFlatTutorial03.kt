import org.openrndr.application
import org.openrndr.color.ColorRGBa
import org.openrndr.draw.isolated
import org.openrndr.draw.loadFont
import org.openrndr.extra.mesh.halfedge.HalfEdgeMesh
import org.openrndr.extra.mesh.halfedge.clip
import org.openrndr.extra.mesh.halfedge.cut
import org.openrndr.extra.mesh.halfedge.edgeSegments
import org.openrndr.extra.mesh.halfedge.flatIndex
import org.openrndr.extra.mesh.halfedge.flatIntersect
import org.openrndr.extra.mesh.halfedge.flatSubtract
import org.openrndr.extra.mesh.halfedge.flatUnion
import org.openrndr.extra.mesh.halfedge.ofShape
import org.openrndr.extra.mesh.halfedge.overlay
import org.openrndr.extra.mesh.halfedge.pointInFace
import org.openrndr.extra.mesh.halfedge.position2
import org.openrndr.math.Vector2
import org.openrndr.shape.Circle
import org.openrndr.shape.LineSegment
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Flat half-edge tutorial 3: cutting and combining.
 *
 * At the top, from left to right: [cut] takes a mesh of squares apart along a line through it, the edges it makes in
 * red, turning with the mouse; [clip] cuts it along the outline of a shape, a circle as large as the mouse is to the
 * right, and takes away the faces outside; [overlay] cuts it along every edge of another mesh, a disc of triangles,
 * so that each face is wholly in the disc, pink, or wholly out of it.
 *
 * Below, the same squares and disc as solids, the disc going from left to right with the mouse: [flatUnion] makes
 * them one, the squares cut along the edges of the disc where it lies over them and what of the disc is outside them,
 * of group 1, pink; [flatSubtract] takes the disc out of the squares; and [flatIntersect] keeps what of the squares
 * is under the disc. Along where the two meet, their faces share vertices,
 * so what comes out hangs together as a mesh.
 */
fun main() = application {
    configure {
        width = 720
        height = 720
    }
    program {
        val font = loadFont("demo-data/fonts/IBMPlexMono-Regular.ttf", 14.0)
        val squares = flatGrid(170.0, 6)
        val disc = HalfEdgeMesh.ofShape(Circle(0.0, 0.0, 60.0).shape, size = 24.0)
        fun moved(mesh: HalfEdgeMesh, by: Vector2) = mesh.copy().also { m -> for (v in m.vertexList) m.position2(v, m.position2(v) + by) }

        class Panel(val mesh: HalfEdgeMesh, val name: String, val marked: (Int) -> Boolean = { false }, val lines: List<LineSegment> = emptyList())

        val panels = MouseMade { amount ->
            val turn = PI * amount
            val way = Vector2(cos(turn), sin(turn)) * 130.0
            val cutUp = squares.copy()
            val made = cutUp.cut(listOf(-way + Vector2(0.0, 10.0), way + Vector2(0.0, 10.0)))

            val clipped = squares.copy().apply { clip(Circle(0.0, 0.0, 40.0 + 75.0 * amount).shape) }

            val laid = squares.copy().apply { overlay(moved(disc, Vector2(30.0, 25.0))) }
            val inDisc = moved(disc, Vector2(30.0, 25.0)).flatIndex()

            val ball = moved(disc, Vector2(-55.0 + 110.0 * amount, 20.0))
            val union = squares.flatUnion(ball)
            listOf(
                Panel(cutUp, "cut", lines = cutUp.edgeSegments(made)),
                Panel(clipped, "clip"),
                Panel(laid, "overlay", { inDisc.placeOf(laid.pointInFace(it)) != null }),
                Panel(union, "flatUnion", { union.group(it) == 1 }),
                Panel(squares.flatSubtract(ball), "flatSubtract"),
                Panel(squares.flatIntersect(ball), "flatIntersect")
            )
        }

        extend {
            drawer.clear(HALF_EDGE_GREY)
            for ((i, panel) in panels.at(this@program).withIndex()) {
                val at = Vector2(120.0 + 240.0 * (i % 3), 190.0 + 330.0 * (i / 3))
                drawer.isolated {
                    translate(at)
                    flatMesh(panel.mesh) { if (panel.marked(it)) HALF_EDGE_PINK else ColorRGBa.WHITE }
                    stroke = ColorRGBa.RED
                    strokeWeight = 3.0
                    lineSegments(panel.lines)
                }
                drawer.label(font, at + Vector2(-85.0, 118.0), listOf(panel.name, "${panel.mesh.faceList.size} faces"))
            }
        }
    }
}
