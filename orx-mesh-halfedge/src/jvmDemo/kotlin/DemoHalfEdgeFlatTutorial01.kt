import org.openrndr.application
import org.openrndr.color.ColorRGBa
import org.openrndr.draw.isolated
import org.openrndr.draw.loadFont
import org.openrndr.extra.mesh.halfedge.HalfEdgeMesh
import org.openrndr.extra.mesh.halfedge.faceContours
import org.openrndr.extra.mesh.halfedge.ofFlat
import org.openrndr.extra.mesh.halfedge.ofPoints
import org.openrndr.extra.mesh.halfedge.ofShape
import org.openrndr.extra.mesh.halfedge.position2
import org.openrndr.extra.mesh.halfedge.rimShape
import org.openrndr.math.Vector2
import org.openrndr.shape.Circle
import org.openrndr.shape.Shape
import kotlin.random.Random

/**
 * Flat half-edge tutorial 1: making a flat mesh.
 *
 * A flat mesh is a [HalfEdgeMesh] like any other, its vertices in the plane of x and y, its faces going round so that
 * their area is above 0. All that the 3D tutorial does with a mesh works on it as well; what is here is what only makes
 * sense in two dimensions. It can be made in three ways.
 *
 * At the top left [HalfEdgeMesh.ofFlat] takes points and the polygons between them, by hand: a house of four squares
 * and two triangles. At the top right [HalfEdgeMesh.ofPoints] takes only points, and joins them in triangles as far as
 * their hull, by the triangulation of Delaunay.
 *
 * Below, [HalfEdgeMesh.ofShape] fills a shape with its holes with triangles, its curves cut in straight pieces. On its
 * own, at the bottom left, that makes as few triangles as it can, long and thin. Given a `size`, at the bottom right,
 * it makes them all much alike, their edges about that long, smaller as the mouse goes to the right.
 *
 * To draw one, [faceContours] gives each face as a contour, and [rimShape] the whole as a shape.
 */
fun main() = application {
    configure {
        width = 720
        height = 720
    }
    program {
        val font = loadFont("demo-data/fonts/IBMPlexMono-Regular.ttf", 14.0)
        fun counts(mesh: HalfEdgeMesh) = "${mesh.vertexList.size} V, ${mesh.edgeList.size} E, ${mesh.faceList.size} F"

        // a wall of two by two squares and a roof of two triangles over it, y going down the window
        val house = HalfEdgeMesh.ofFlat(
            listOf(
                Vector2(-90.0, 90.0), Vector2(0.0, 90.0), Vector2(90.0, 90.0),
                Vector2(-90.0, 0.0), Vector2(0.0, 0.0), Vector2(90.0, 0.0),
                Vector2(-90.0, -90.0), Vector2(0.0, -90.0), Vector2(90.0, -90.0),
                Vector2(0.0, -150.0)
            ),
            listOf(intArrayOf(0, 1, 4, 3), intArrayOf(1, 2, 5, 4), intArrayOf(3, 4, 7, 6), intArrayOf(4, 5, 8, 7), intArrayOf(6, 7, 9), intArrayOf(7, 8, 9))
        )
        val random = Random(7)
        val scattered = generateSequence { Vector2(random.nextDouble(-130.0, 130.0), random.nextDouble(-130.0, 130.0)) }.filter { it.length < 130.0 }.take(40).toList()
        val dots = HalfEdgeMesh.ofPoints(scattered)
        val ring = Shape(listOf(Circle(0.0, 0.0, 130.0).contour, Circle(25.0, -15.0, 50.0).contour.reversed))
        val coarse = HalfEdgeMesh.ofShape(ring, tolerance = 2.0)
        val fine = MouseMade { amount -> HalfEdgeMesh.ofShape(ring, size = 40.0 - 28.0 * amount) }

        extend {
            drawer.clear(HALF_EDGE_GREY)
            val panels = listOf(
                Triple(house, Vector2(180.0, 190.0), "ofFlat"),
                Triple(dots, Vector2(540.0, 180.0), "ofPoints"),
                Triple(coarse, Vector2(180.0, 520.0), "ofShape"),
                Triple(fine.at(this@program), Vector2(540.0, 520.0), "ofShape, size")
            )
            for ((mesh, at, name) in panels) drawer.isolated {
                translate(at)
                flatMesh(mesh)
                fill = ColorRGBa.BLACK
                stroke = null
                circles(mesh.vertexList.map { mesh.position2(it) }, 2.5)
            }
            for ((mesh, at, name) in panels) drawer.label(font, at + Vector2(-160.0, 168.0), listOf("$name: ${counts(mesh)}"))
        }
    }
}
