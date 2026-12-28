import org.openrndr.application
import org.openrndr.color.ColorRGBa
import org.openrndr.draw.loadFont
import org.openrndr.extra.mesh.halfedge.FlatIndex
import org.openrndr.extra.mesh.halfedge.FlatPlace
import org.openrndr.extra.mesh.halfedge.HalfEdgeMesh
import org.openrndr.extra.mesh.halfedge.beautify
import org.openrndr.extra.mesh.halfedge.flatArea
import org.openrndr.extra.mesh.halfedge.flatIndex
import org.openrndr.extra.mesh.halfedge.ofShape
import org.openrndr.extra.mesh.halfedge.position2
import org.openrndr.extra.mesh.halfedge.rims
import org.openrndr.extra.mesh.halfedge.texCoord
import org.openrndr.math.Vector2
import org.openrndr.shape.Circle
import org.openrndr.shape.Shape
import org.openrndr.shape.ShapeContour
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Flat half-edge tutorial 2: what is where.
 *
 * In a flat mesh the question is often which face is at a place. A [FlatIndex], made by [flatIndex], answers it fast:
 * it cuts the faces into triangles and keeps them in the cells of a grid. Its [FlatIndex.placeOf] gives a [FlatPlace]:
 * the face the place is in, red, and three corners of that face with how much the place is of each, yellow, the
 * larger the more. These weights add up to 1, so anything the corners have, where they are, their texture
 * coordinates, their colors, is had at the place by them.
 *
 * Getting around is as in 3D: the faces across the edges of the face, pink, are those of the twins of its half-edges.
 * The half-edges of the [rims] have no face; there are two rims here, the outline and that of the hole. The triangles
 * are made of Delaunay with [beautify], as even as the points allow.
 *
 * Move the mouse over the mesh.
 */
fun main() = application {
    configure {
        width = 720
        height = 720
    }
    program {
        val font = loadFont("demo-data/fonts/IBMPlexMono-Regular.ttf", 14.0)
        val middle = Vector2(360.0, 380.0)
        // the outline in pieces about as long as the edges asked for, as those of a polygon are kept as they are
        val outline = (0 until 36).map { i -> (2.0 * PI * i / 36).let { a -> middle + Vector2(cos(a), sin(a)) * 260.0 * (1.0 + 0.12 * cos(3.0 * a + 0.4)) } }
        val hole = Circle(middle + Vector2(-60.0, 30.0), 60.0).contour.reversed
        val mesh = HalfEdgeMesh.ofShape(Shape(listOf(ShapeContour.fromPoints(outline, closed = true), hole)), size = 48.0)
        mesh.beautify()
        val index = mesh.flatIndex()

        extend {
            drawer.clear(HALF_EDGE_GREY)
            val place = index.placeOf(mouse.position)
            val f = place?.face ?: -1
            val across = if (f < 0) emptySet() else mesh.faceEdges(f).map { mesh.face[mesh.twin(it)] }.filter { it >= 0 }.toSet()
            drawer.flatMesh(mesh) { if (it == f) ColorRGBa.RED else if (it in across) HALF_EDGE_PINK else ColorRGBa.WHITE }

            val caption = mutableListOf("${mesh.faceList.size} faces, ${mesh.rims().size} rims")
            if (place != null) {
                drawer.stroke = ColorRGBa.BLACK
                drawer.fill = HALF_EDGE_YELLOW
                for ((h, w) in place.corners.zip(place.weights.toList())) drawer.circle(mesh.position2(mesh.origin[h]), 3.0 + 12.0 * w)
                drawer.fill = ColorRGBa.BLACK
                drawer.circle(mouse.position, 3.0)
                val t = mesh.texCoord(place)
                caption += "face $f, ${mesh.sides(f)} sides, area ${"%.0f".format(mesh.flatArea(f))}, ${across.size} faces across"
                caption += "of corners ${place.corners.joinToString { "${mesh.origin[it]}" }} by ${place.weights.joinToString { "%.2f".format(it) }}"
                caption += "texture coordinate ${"%.2f".format(t.x)}, ${"%.2f".format(t.y)}"
            } else caption += "not on the mesh"
            drawer.caption(font, caption)
        }
    }
}
