import org.openrndr.extra.mesh.IMeshData
import org.openrndr.extra.mesh.IndexedPolygon
import org.openrndr.extra.mesh.MeshData
import org.openrndr.extra.mesh.VertexData
import org.openrndr.extra.mesh.csg.Solid
import org.openrndr.extra.mesh.csg.closed
import org.openrndr.extra.mesh.csg.solidOf
import org.openrndr.extra.mesh.csg.toClosedMeshData
import org.openrndr.extra.mesh.transform
import org.openrndr.math.Vector3
import org.openrndr.math.transforms.buildTransform
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TestCsgClosing {
    /** the edges of [mesh] that are not shared by exactly two polygons running along them the opposite way */
    private fun openEdges(mesh: IMeshData): List<Pair<Int, Int>> {
        val count = HashMap<Pair<Int, Int>, Int>()
        for (p in mesh.polygons) {
            val i = p.positions
            for (k in i.indices) { val e = i[k] to i[(k + 1) % i.size]; count[e] = (count[e] ?: 0) + 1 }
        }
        return count.filter { (e, n) -> n != 1 || count[e.second to e.first] != 1 }.keys.toList()
    }

    private fun assertClosed(solid: Solid, name: String) {
        val mesh = solid.toClosedMeshData()
        val open = openEdges(mesh)
        assertTrue(open.isEmpty(), "$name: ${open.size} open edges of ${mesh.polygons.size} polygons")
        // nothing of the volume is lost by closing it
        assertEquals(volume(solid.toMeshData()), volume(mesh), 1e-4, name)
        assertTrue(woundAlongNormals(mesh), name)
    }

    /**
     * a tube along y of [rings] rings of [sides], each turned further and wider than the one before, such that its
     * quads are not flat, closed by a polygon at each end
     */
    private fun twistedLoft(sides: Int = 24, rings: Int = 12): MeshData {
        val positions = ArrayList<Vector3>()
        for (j in 0 until rings) for (i in 0 until sides) {
            val phi = 2 * PI * i / sides + j * 0.08
            val r = 1.0 + 0.3 * sin(PI * j / (rings - 1))
            positions += Vector3(cos(phi) * r, -1.5 + 3.0 * j / (rings - 1), sin(phi) * r)
        }
        fun at(i: Int, j: Int) = j * sides + i.mod(sides)
        val polygons = ArrayList<IndexedPolygon>()
        fun polygon(p: List<Int>) { polygons += IndexedPolygon(p, emptyList(), emptyList(), emptyList(), emptyList(), emptyList()) }
        for (j in 0 until rings - 1) for (i in 0 until sides) polygon(listOf(at(i, j), at(i, j + 1), at(i + 1, j + 1), at(i + 1, j)))
        polygon(List(sides) { at(it, 0) })
        polygon(List(sides) { at(sides - 1 - it, rings - 1) })
        return MeshData(VertexData(positions), polygons)
    }

    /** thin plates on [solid], about the y axis at the height [y] and [radius] */
    private fun withPlates(solid: Solid, radius: Double, y: Double): Solid = (0 until 4).fold(solid) { s, k ->
        val plate = cube(1.0).transform(buildTransform {
            rotate(Vector3.UNIT_Y, 90.0 * k + 20.0)
            translate(radius, y, 0.0)
            scale(0.2, 0.7, 0.5)
        })
        s + solidOf(plate)
    }

    @Test
    fun cubesCombinedAreClosed() {
        val a = solidOf(cube(2.0))
        val b = solidOf(cube(2.0, Vector3(1.0, 1.0, 1.0)))
        assertClosed(a + b, "union")
        assertClosed(a - b, "difference")
        assertClosed(a.intersect(b), "intersection")
    }

    @Test
    fun aBallLessATiltedBoxIsClosed() {
        val box = cube(1.0).transform(buildTransform {
            rotate(Vector3(1.0, 2.0, 0.5).normalized, 33.0)
            translate(0.6, 0.2, 0.1)
            scale(1.0, 0.7, 1.3)
        })
        assertClosed(solidOf(sphere(1.0, 48, 24)) - solidOf(box), "ball less box")
    }

    @Test
    fun aTwistedLoftWithPlatesLessABoxIsClosed() {
        val loft = withPlates(solidOf(twistedLoft()), 1.25, 0.0)
        val box = cube(1.0).transform(buildTransform {
            rotate(Vector3(0.3, 1.0, 0.2).normalized, 17.0)
            translate(1.1, 0.4, 0.3)
            scale(1.2, 1.1, 1.4)
        })
        assertClosed(loft, "plates")
        assertClosed(loft - solidOf(box), "plates then subtracted")
    }

    @Test
    fun closingASolidPutsItsCornersAtTheSamePlaces() {
        val cut = solidOf(sphere(1.0, 32, 16)) - solidOf(cube(1.0, Vector3(0.5, 0.3, 0.2)))
        val closed = cut.closed()
        val places = closed.polygons.flatMap { p -> p.vertices.map { it.position } }.toSet()
        assertEquals(closed.toClosedMeshData().vertexData.positions.size, places.size)
    }
}
