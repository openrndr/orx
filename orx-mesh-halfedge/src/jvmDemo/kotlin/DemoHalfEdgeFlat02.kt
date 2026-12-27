import org.openrndr.application
import org.openrndr.color.ColorHSVa
import org.openrndr.color.ColorRGBa
import org.openrndr.draw.DrawPrimitive
import org.openrndr.draw.VertexBuffer
import org.openrndr.draw.isolated
import org.openrndr.draw.shadeStyle
import org.openrndr.extra.mesh.halfedge.HalfEdgeMesh
import org.openrndr.extra.mesh.halfedge.beautify
import org.openrndr.extra.mesh.halfedge.edgeSegments
import org.openrndr.extra.mesh.halfedge.flatDual
import org.openrndr.extra.mesh.halfedge.ofShape
import org.openrndr.extra.mesh.halfedge.rimContours
import org.openrndr.extra.mesh.halfedge.toFlatTriangles
import org.openrndr.extra.mesh.halfedge.warpByCage
import org.openrndr.math.Vector2
import org.openrndr.shape.Shape
import org.openrndr.shape.ShapeContour
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * The cells of a flat mesh, bent by a cage, by [HalfEdgeMesh]: a shape with a hole in it, made a mesh of triangles,
 * and its dual, a cell for each vertex of the triangles, each its own color, filling the shape to its rim. About it
 * a cage of eight corners, drawn black: the mouse moves its corners in and out in turns, and every vertex of the
 * cells goes to where it is as much of the corners as it was, by mean values, so that the cells bend with the cage.
 *
 * Keys: c the cells by the middles of the circles through the corners of the triangles, the cells of Voronoi, each
 * what is nearest its vertex, in place of the middles of the triangles themselves; t the triangles drawn over them.
 */
fun main() = application {
    configure {
        width = 1280
        height = 720
    }
    program {
        val paper = ColorRGBa(0.93, 0.92, 0.89)
        val ink = ColorRGBa(0.1, 0.1, 0.12)
        // n points round a middle, each as far from it as radius gives for its angle
        fun roundLoop(n: Int, radius: (Double) -> Double) = (0 until n).map { i -> (2.0 * PI * i / n).let { a -> Vector2(cos(a), sin(a)) * radius(a) } }

        val middle = Vector2(640.0, 360.0)
        val outline = roundLoop(160) { a -> 225.0 * (1.0 + 0.16 * cos(3.0 * a + 0.4)) }.map { it * Vector2(1.5, 1.0) + middle }
        val hole = roundLoop(60) { 62.0 }.map { it + middle + Vector2(-90.0, 20.0) }.reversed()
        val triangles = HalfEdgeMesh.ofShape(Shape(listOf(ShapeContour.fromPoints(outline, closed = true), ShapeContour.fromPoints(hole, closed = true))), size = 34.0)
        // of Delaunay, so that the cells by the middles of circles are those of Voronoi
        triangles.beautify()
        val cage = roundLoop(8) { 1.0 }.map { it * Vector2(470.0, 320.0) + middle }
        val colors = shadeStyle { fragmentTransform = "x_fill = va_color;" }

        var voronoi = false
        var trianglesShown = false
        keyboard.character.listen {
            when (it.character) {
                'c' -> voronoi = !voronoi
                't' -> trianglesShown = !trianglesShown
            }
        }
        var last: Pair<Double, Boolean>? = null
        var buffer: VertexBuffer? = null
        var shown = listOf<HalfEdgeMesh>()
        var moved = cage

        extend {
            val amount = mouseAmount(60)
            if (amount to voronoi != last) {
                last = amount to voronoi
                val by = (amount - 0.5) * 0.7
                moved = cage.mapIndexed { i, c -> middle + (c - middle) * (1.0 + if (i % 2 == 0) by else -by) }
                val cells = triangles.flatDual(voronoi)
                shown = listOf(cells, triangles.copy()).onEach { it.warpByCage(cage, moved) }
                // each cell a color of its own, one after another round the colors
                val order = cells.faceList.withIndex().associate { (i, f) -> f to i }
                buffer?.destroy()
                buffer = cells.toFlatTriangles { f -> ColorHSVa((order.getValue(f) * 137.508) % 360.0, 0.45, 0.95).toRGBa() }
            }
            drawer.clear(paper)
            drawer.isolated {
                shadeStyle = colors
                vertexBuffer(buffer!!, DrawPrimitive.TRIANGLES)
            }
            drawer.stroke = ink.opacify(0.8)
            drawer.strokeWeight = 1.5
            drawer.lineSegments(shown[0].edgeSegments())
            if (trianglesShown) {
                drawer.stroke = ColorRGBa(0.8, 0.1, 0.1, 0.55)
                drawer.strokeWeight = 1.0
                drawer.lineSegments(shown[1].edgeSegments())
            }
            drawer.fill = null
            drawer.stroke = ink
            drawer.strokeWeight = 2.5
            drawer.contours(shown[1].rimContours())
            drawer.strokeWeight = 1.5
            drawer.contour(ShapeContour.fromPoints(moved, closed = true))
            drawer.fill = ink
            drawer.stroke = null
            drawer.circles(moved, 6.0)
        }
        ended.listen { buffer?.destroy() }
    }
}
