import org.openrndr.extra.mesh.distance.distanceGrid
import org.openrndr.extra.mesh.IMeshData
import org.openrndr.extra.meshgenerators.implicit.Sdf
import org.openrndr.extra.meshgenerators.implicit.creasedNormals
import org.openrndr.extra.meshgenerators.implicit.implicitMesh
import org.openrndr.extra.meshgenerators.implicit.sdfDualContouring
import org.openrndr.math.Vector3
import org.openrndr.math.transforms.buildTransform
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TestImplicitMesh {
    /** the volume of [mesh], positive when it is wound such that its faces turn out */
    private fun volume(mesh: IMeshData): Double = mesh.polygons.sumOf { t ->
        val (a, b, c) = t.positions.map { mesh.vertexData.positions[it] }
        a.dot(b.cross(c)) / 6.0
    }

    /** true when every edge is shared by exactly two triangles, once in each direction */
    private fun closed(mesh: IMeshData): Boolean {
        val edges = mutableMapOf<Pair<Int, Int>, Int>()
        for (t in mesh.polygons) for (k in 0 until 3) {
            val edge = t.positions[k] to t.positions[(k + 1) % 3]
            edges[edge] = (edges[edge] ?: 0) + 1
        }
        return edges.all { (edge, count) -> count == 1 && edges[edge.second to edge.first] == 1 }
    }

    /**
     * true when every edge is crossed as often one way as the other: closed and wound alike, also where the surface
     * touches itself at an edge, as surface nets make it where the grid cannot tell two sheets apart
     */
    private fun balanced(mesh: IMeshData): Boolean {
        val edges = mutableMapOf<Pair<Int, Int>, Int>()
        for (t in mesh.polygons) for (k in 0 until 3) {
            val edge = t.positions[k] to t.positions[(k + 1) % 3]
            edges[edge] = (edges[edge] ?: 0) + 1
        }
        return edges.all { (edge, count) -> edges[edge.second to edge.first] == count }
    }

    /** true when the normals at the corners of the triangles turn the way their faces do */
    private fun normalsOutward(mesh: IMeshData): Boolean = mesh.polygons.all { t ->
        val (a, b, c) = t.positions.map { mesh.vertexData.positions[it] }
        val face = (b - a).cross(c - a)
        t.normals.all { mesh.vertexData.normals[it].dot(face) > 0.0 }
    }

    @Test
    fun theShapesOfSdfAreTheirDistances() {
        assertEquals(1.0, Sdf.box(Vector3(2.0, 0.0, 0.0), Vector3(1.0, 1.0, 1.0)), 1e-9)
        assertEquals(-0.5, Sdf.box(Vector3(0.5, 0.0, 0.0), Vector3(1.0, 1.0, 1.0)), 1e-9)
        assertEquals(1.0, Sdf.cylinder(Vector3(0.0, 2.0, 0.0), 0.5, 1.0), 1e-9)
        assertEquals(0.0, Sdf.torus(Vector3(1.0, 0.25, 0.0), 1.0, 0.25), 1e-9)
        assertEquals(0.5, Sdf.box2(1.5, 0.0, 1.0, 1.0), 1e-9)
        assertEquals(0.2, Sdf.extrude(-1.0, 0.7, 0.5), 1e-9)
        assertEquals(0.5, Sdf.sphere(Vector3(0.0, 1.5, 0.0), 1.0), 1e-9)
        // a smooth union is never further out than either
        assertTrue(Sdf.union(0.1, 0.2, 0.3) <= 0.1)
    }

    @Test
    fun aSphereByItsFieldIsClosedRoundAndTurnedOut() {
        val cell = 0.1
        val mesh = implicitMesh(Vector3(-1.2, -1.2, -1.2), Vector3(1.2, 1.2, 1.2), cell) { Sdf.sphere(it, 1.0) }
        assertTrue(mesh.polygons.isNotEmpty())
        assertTrue(closed(mesh), "every edge between two triangles")
        assertTrue(volume(mesh) > 0.0, "turned out")
        assertEquals(4.0 / 3.0 * kotlin.math.PI, volume(mesh), 0.1)
        for (p in mesh.vertexData.positions) assertEquals(1.0, p.length, 0.2 * cell)
        assertTrue(normalsOutward(mesh))
    }

    @Test
    fun aBoxWithSharpFeaturesKeepsItsCorners() {
        val cell = 0.1
        val half = Vector3(0.43, 0.37, 0.31)
        val field = { p: Vector3 -> Sdf.box(p, half) }
        val sharp = implicitMesh(Vector3(-0.6, -0.6, -0.6), Vector3(0.6, 0.6, 0.6), cell, sharp = true, field = field)
        val smooth = implicitMesh(Vector3(-0.6, -0.6, -0.6), Vector3(0.6, 0.6, 0.6), cell, field = field)
        val corners = listOf(-1.0, 1.0).flatMap { a ->
            listOf(-1.0, 1.0).flatMap { b -> listOf(-1.0, 1.0).map { c -> Vector3(a * half.x, b * half.y, c * half.z) } }
        }
        fun corner(mesh: IMeshData) = corners.maxOf { c -> mesh.vertexData.positions.minOf { (it - c).length } }
        assertTrue(corner(sharp) < 0.05 * cell, "corners met, ${corner(sharp)}")
        assertTrue(corner(smooth) > corner(sharp), "rounder by surface nets")
        assertTrue(closed(sharp))
        assertTrue(volume(sharp) > 0.0)
        assertEquals(8 * half.x * half.y * half.z, volume(sharp), 1e-3)
        assertTrue(normalsOutward(sharp))
        // a face of the box is shaded flat: each corner's normal along an axis
        assertTrue(sharp.vertexData.normals.all { n -> listOf(n.x, n.y, n.z).maxOf { abs(it) } > 0.999 })
    }

    @Test
    fun creasedNormalsSplitAtSharpEdgesOnly() {
        val cell = 0.1
        val mesh = implicitMesh(Vector3(-1.2, -1.2, -1.2), Vector3(1.2, 1.2, 1.2), cell) { Sdf.sphere(it, 1.0) }
        val creased = mesh.creasedNormals(40.0)
        assertEquals(mesh.vertexData.positions.size, creased.vertexData.positions.size)
        // a sphere has no sharp edges: every corner of a position gets about the same normal
        for (t in creased.polygons) for (k in 0 until 3) {
            val p = creased.vertexData.positions[t.positions[k]]
            assertTrue(creased.vertexData.normals[t.normals[k]].dot(p.normalized) > 0.95)
        }
    }

    @Test
    fun aTurnedBoxComesOutWithItsCornersFromItsDistancesAlone() {
        // a box turned such that none of its faces, edges or corners lie along the grid
        val half = Vector3(0.3, 0.3, 0.3)
        val turn = buildTransform { rotate(Vector3(1.0, 2.0, 0.5).normalized, 27.0) }
        val back = turn.inversed
        fun box(p: Vector3) = Sdf.box((back * p.xyz1).xyz, half)
        val corners = listOf(-1.0, 1.0).flatMap { a ->
            listOf(-1.0, 1.0).flatMap { b -> listOf(-1.0, 1.0).map { c -> (turn * Vector3(a * 0.3, b * 0.3, c * 0.3).xyz1).xyz } }
        }
        val cell = 0.1
        val min = Vector3(-0.5, -0.5, -0.5)
        val grid = distanceGrid(min, -min, cell, band = 10.0) { box(it) }

        val guessed = implicitMesh(grid.min, grid.max, cell, sharp = true) { grid.at(it) }
        val ours = sdfDualContouring(grid, outer = 10)

        fun corner(mesh: IMeshData) = corners.maxOf { c -> mesh.vertexData.positions.minOf { (it - c).length } } / cell
        fun off(mesh: IMeshData) = mesh.vertexData.positions.map { abs(box(it)) }
        assertTrue(corner(ours) < corner(guessed), "better than guessing the crossings and normals, ${corner(ours)}, ${corner(guessed)}")
        assertTrue(off(ours).average() < off(guessed).average(), "closer to the box on average")
        assertTrue(balanced(ours), "closed")
        assertTrue(volume(ours) > 0.0, "turned out, ${volume(ours)}")
    }
}
