import org.openrndr.application
import org.openrndr.color.ColorHSVa
import org.openrndr.color.ColorRGBa
import org.openrndr.draw.isolated
import org.openrndr.draw.loadFont
import org.openrndr.extra.mesh.halfedge.HalfEdgeMesh
import org.openrndr.extra.mesh.halfedge.beautify
import org.openrndr.extra.mesh.halfedge.flatDual
import org.openrndr.extra.mesh.halfedge.flatJoints
import org.openrndr.extra.mesh.halfedge.flatStruts
import org.openrndr.extra.mesh.halfedge.flatWireframe
import org.openrndr.extra.mesh.halfedge.ofShape
import org.openrndr.extra.mesh.halfedge.position2
import org.openrndr.math.Vector2
import org.openrndr.shape.Circle
import org.openrndr.shape.Shape
import org.openrndr.shape.ShapeContour
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Flat half-edge tutorial 4: cells and bars.
 *
 * A mesh of triangles, at the top left, made of Delaunay by [beautify]. Its dual, [flatDual], has a cell for each of
 * its vertices: at the top right round the middles of the triangles about it, and at the bottom left, with
 * `circumcentres`, round the middles of the circles through their corners, which makes them the cells of Voronoi,
 * each what is nearer its vertex than any other. Both fill the shape to its rim.
 *
 * At the bottom right [flatWireframe] makes bars of the edges, as wide as the mouse is to the right: a flat mesh of a
 * quad along each edge and a face where bars meet, the joints, of group 1, pink. For bars that are to be bent
 * afterwards, [flatStruts] makes each one apart, and [flatJoints] a polygon about each vertex.
 */
fun main() = application {
    configure {
        width = 720
        height = 720
    }
    program {
        val font = loadFont("demo-data/fonts/IBMPlexMono-Regular.ttf", 14.0)
        // the outline in pieces about as long as the edges asked for, as those of a polygon are kept as they are
        val outline = (0 until 30).map { i -> (2.0 * PI * i / 30).let { a -> Vector2(cos(a), sin(a)) * 140.0 * (1.0 + 0.15 * cos(3.0 * a + 0.4)) } }
        val hole = Circle(-35.0, 15.0, 35.0).contour.reversed
        val triangles = HalfEdgeMesh.ofShape(Shape(listOf(ShapeContour.fromPoints(outline, closed = true), hole)), size = 30.0)
        triangles.beautify()
        val cells = triangles.flatDual()
        val voronoi = triangles.flatDual(circumcentres = true)
        // each cell a color of its own, one after another round the colors
        fun hues(mesh: HalfEdgeMesh) = mesh.faceList.withIndex().associate { (i, f) -> f to ColorHSVa((i * 137.508) % 360.0, 0.45, 0.95).toRGBa() }
        val cellHues = hues(cells)
        val voronoiHues = hues(voronoi)
        val bars = MouseMade { amount -> triangles.flatWireframe(0.5 + 2.0 * amount) }

        extend {
            drawer.clear(HALF_EDGE_GREY)
            val wireframe = bars.at(this@program)
            val panels = listOf(
                Triple(triangles, "triangles", { _: Int -> ColorRGBa.WHITE }),
                Triple(cells, "flatDual", { f: Int -> cellHues.getValue(f) }),
                Triple(voronoi, "flatDual, circumcentres", { f: Int -> voronoiHues.getValue(f) }),
                Triple(wireframe, "flatWireframe", { f: Int -> if (wireframe.group(f) == 1) HALF_EDGE_PINK else ColorRGBa.WHITE })
            )
            for ((i, panel) in panels.withIndex()) {
                val (mesh, name, tint) = panel
                val at = Vector2(180.0 + 360.0 * (i % 2), 175.0 + 360.0 * (i / 2))
                drawer.isolated {
                    translate(at)
                    flatMesh(mesh, if (i == 3) 0.5 else 1.0, tint)
                    if (i < 3) {
                        fill = ColorRGBa.BLACK
                        stroke = null
                        circles(triangles.vertexList.map { triangles.position2(it) }, 2.0)
                    }
                }
                drawer.label(font, at + Vector2(-160.0, 170.0), listOf("$name: ${mesh.faceList.size} faces"))
            }
        }
    }
}
