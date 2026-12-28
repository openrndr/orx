import org.openrndr.application
import org.openrndr.color.ColorRGBa
import org.openrndr.draw.DrawPrimitive
import org.openrndr.draw.VertexBuffer
import org.openrndr.draw.isolated
import org.openrndr.draw.loadFont
import org.openrndr.draw.shadeStyle
import org.openrndr.extra.mesh.halfedge.HalfEdgeMesh
import org.openrndr.extra.mesh.halfedge.deformRigid
import org.openrndr.extra.mesh.halfedge.edgeSegments
import org.openrndr.extra.mesh.halfedge.flippedFaces
import org.openrndr.extra.mesh.halfedge.ofShape
import org.openrndr.extra.mesh.halfedge.position2
import org.openrndr.extra.mesh.halfedge.rimContours
import org.openrndr.extra.mesh.halfedge.toFlatTriangles
import org.openrndr.extra.mesh.halfedge.warpByCage
import org.openrndr.math.Vector2
import org.openrndr.math.Vector3
import org.openrndr.shape.Rectangle
import org.openrndr.shape.ShapeContour
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Flat half-edge tutorial 5: bending.
 *
 * A flat mesh made by [HalfEdgeMesh.ofFlat] or [HalfEdgeMesh.ofShape] has texture coordinates from 0 to 1 across it,
 * so that a picture laid over it stays on it as it is bent. [toFlatTriangles] gives it to the drawer as triangles, with
 * those coordinates and the colors of its vertices; here a shade style draws a checkerboard by them.
 *
 * On the left [warpByCage] bends a grid by a cage about it, black: each vertex is so much of each corner of the cage,
 * by mean value coordinates, and goes to where it is as much of the corners as they are moved. The mouse moves the
 * corners in and out in turns.
 *
 * On the right [deformRigid] bends a bar of triangles as stiffly as it can: the vertices at its left end are held
 * where they are, those at its right end turned up or down with the mouse, and all others go where every triangle is
 * turned but as little stretched as can be. Neither turns a face over; [flippedFaces] would give those that were.
 */
fun main() = application {
    configure {
        width = 720
        height = 720
    }
    program {
        val font = loadFont("demo-data/fonts/IBMPlexMono-Regular.ttf", 14.0)
        val checkers = shadeStyle {
            fragmentTransform = """
                vec2 c = floor(va_texCoord0 * p_cells);
                x_fill = mod(c.x + c.y, 2.0) < 1.0 ? vec4(1.0) : vec4(0.95, 0.19, 0.19, 1.0);
            """.trimIndent()
            parameter("cells", Vector2(8.0, 8.0))
        }

        val middle = Vector2(180.0, 380.0)
        val grid = flatGrid(180.0, 12).apply { for (v in vertexList) position2(v, position2(v) + middle) }
        val cage = (0 until 8).map { i -> (2.0 * PI * (i + 0.5) / 8).let { a -> middle + Vector2(cos(a), sin(a)) * 150.0 } }

        val bar = HalfEdgeMesh.ofShape(Rectangle(400.0, 350.0, 280.0, 60.0).shape, size = 14.0)
        val held = bar.vertexList.filter { bar.position2(it).x < 401.0 }
        val pulled = bar.vertexList.filter { bar.position2(it).x > 679.0 }

        class Bent(val cage: List<Vector2>, val meshes: List<HalfEdgeMesh>, val buffers: List<VertexBuffer>)
        val bent = MouseMade { amount ->
            val by = (amount - 0.5) * 0.5
            val moved = cage.mapIndexed { i, c -> middle + (c - middle) * (1.0 + if (i % 2 == 0) by else -by) }
            val warped = grid.copy().apply { warpByCage(cage, moved) }

            // the right end turned up or down by as much as the mouse is from the middle, and put where it is on a ring through both ends
            val turn = (amount - 0.5) * 0.9 * PI
            fun pulledTo(p: Vector2): Vector2 {
                val across = p.y - 380.0
                if (abs(turn) < 1e-6) return p
                val radius = 280.0 / turn
                val end = Vector2(400.0 + radius * sin(turn), 380.0 - radius * (1.0 - cos(turn)))
                return end + Vector2(sin(turn), cos(turn)) * across
            }
            val stiff = bar.copy().apply { deformRigid(held.associateWith { position(it) } + pulled.associateWith { position2(it).let { p -> pulledTo(p).let { Vector3(it.x, it.y, 0.0) } } }) }
            val meshes = listOf(warped, stiff)
            Bent(moved, meshes, meshes.map { it.toFlatTriangles() })
        }

        extend {
            drawer.clear(HALF_EDGE_GREY)
            val now = bent.at(this@program) { old -> old.buffers.forEach { it.destroy() } }
            for ((mesh, buffer) in now.meshes.zip(now.buffers)) drawer.isolated {
                checkers.parameter("cells", if (mesh === now.meshes[0]) Vector2(8.0, 8.0) else Vector2(14.0, 3.0))
                shadeStyle = checkers
                vertexBuffer(buffer, DrawPrimitive.TRIANGLES)
                shadeStyle = null
                stroke = ColorRGBa.BLACK.opacify(0.35)
                strokeWeight = 1.0
                lineSegments(mesh.edgeSegments())
                stroke = ColorRGBa.BLACK
                strokeWeight = 2.0
                fill = null
                contours(mesh.rimContours())
            }
            drawer.fill = null
            drawer.stroke = ColorRGBa.BLACK
            drawer.strokeWeight = 1.5
            drawer.contour(ShapeContour.fromPoints(now.cage, closed = true))
            drawer.fill = ColorRGBa.BLACK
            drawer.stroke = null
            drawer.circles(now.cage, 5.0)
            drawer.fill = HALF_EDGE_YELLOW
            drawer.stroke = ColorRGBa.BLACK
            drawer.circles((held + pulled).map { now.meshes[1].position2(it) }, 3.0)
            drawer.caption(font, listOf(
                "warpByCage: ${now.meshes[0].flippedFaces().size} faces turned over",
                "deformRigid, ${held.size} vertices held, ${pulled.size} pulled: ${now.meshes[1].flippedFaces().size} faces turned over"
            ))
        }
        ended.listen { bent.made?.buffers?.forEach { it.destroy() } }
    }
}
