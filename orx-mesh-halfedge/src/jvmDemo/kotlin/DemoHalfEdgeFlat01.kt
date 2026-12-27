import org.openrndr.application
import org.openrndr.color.ColorRGBa
import org.openrndr.extra.mesh.halfedge.*
import org.openrndr.shape.Circle
import org.openrndr.shape.Shape

/**
 * Three flat meshes of a ring: triangles of about the same size, the Voronoi cells of those triangles' vertices,
 * and the outline of the triangles' edges as bars, the first two side by side and the third below them
 */
fun main() = application {
    configure {
        width = 720
        height = 720
    }
    program {
        val ring = Shape(listOf(Circle(0.0, 0.0, 130.0).contour, Circle(25.0, -15.0, 50.0).contour.reversed))
        val triangles = HalfEdgeMesh.ofShape(ring, tolerance = 0.2, size = 22.0)
        val cells = triangles.flatDual(circumcentres = true)
        val bars = triangles.flatWireframe(2.5)

        extend {
            drawer.clear(ColorRGBa.fromHex("#f4f1ea"))
            drawer.stroke = ColorRGBa.fromHex("#2b2b2b")
            drawer.strokeWeight = 1.0

            drawer.translate(180.0, 180.0)
            drawer.fill = ColorRGBa.fromHex("#9ec1cf")
            drawer.contours(triangles.faceContours())

            drawer.translate(360.0, 0.0)
            for ((i, f) in cells.faceList.withIndex()) {
                drawer.fill = ColorRGBa.fromHex("#e8a87c").mix(ColorRGBa.fromHex("#85cdca"), (i * 0.618) % 1.0)
                drawer.contour(cells.faceContour(f))
            }
            drawer.fill = ColorRGBa.fromHex("#2b2b2b")
            drawer.stroke = null
            drawer.circles(triangles.vertexList.map { triangles.position2(it) }, 1.5)

            drawer.translate(-180.0, 360.0)
            drawer.fill = ColorRGBa.fromHex("#41436a")
            drawer.stroke = null
            drawer.shape(bars.rimShape())
        }
    }
}
