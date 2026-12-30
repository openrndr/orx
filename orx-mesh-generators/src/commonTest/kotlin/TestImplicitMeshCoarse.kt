import org.openrndr.extra.mesh.MeshData
import org.openrndr.extra.meshgenerators.implicit.Sdf
import org.openrndr.extra.meshgenerators.implicit.implicitMesh
import org.openrndr.math.Vector3
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TestImplicitMeshCoarse {
    private fun assertSame(expected: MeshData, actual: MeshData, name: String) {
        assertEquals(expected.vertexData.positions, actual.vertexData.positions, "$name: positions")
        assertEquals(expected.vertexData.normals, actual.vertexData.normals, "$name: normals")
        assertEquals(expected.polygons, actual.polygons, "$name: polygons")
    }

    /** the mesh with [lipschitz] is the same as that of every corner, sharp and not, for fewer asks of the field */
    private fun check(name: String, min: Vector3, max: Vector3, cell: Double, lipschitz: Double, field: (Vector3) -> Double) {
        for (sharp in listOf(false, true)) {
            var asked = 0
            val counted = { p: Vector3 -> asked++; field(p) }
            val full = implicitMesh(min, max, cell, sharp = sharp, field = counted)
            val fullAsks = asked
            asked = 0
            val coarse = implicitMesh(min, max, cell, sharp = sharp, lipschitz = lipschitz, field = counted)
            assertTrue(full.vertexData.positions.isNotEmpty(), "$name: a surface to mesh")
            assertSame(full, coarse, "$name, sharp $sharp")
            assertTrue(asked < fullAsks, "$name, sharp $sharp: fewer asks, $asked of $fullAsks")
        }
    }

    @Test
    fun thinPartsAreKept() {
        val cell = 0.1
        // a plate and a rod thinner than a cell, and a small ball, by distances, which change by 1 a unit
        check("thin", Vector3(-1.0, -1.0, -1.0), Vector3(1.0, 1.0, 1.0), cell, 1.0) { p ->
            minOf(
                Sdf.box(p - Vector3(0.0, 0.3, 0.0), Vector3(0.7, 0.015, 0.7)),
                Sdf.cylinder(p - Vector3(0.33, -0.2, 0.17), 0.03, 0.6),
                Sdf.sphere(p - Vector3(-0.55, -0.55, -0.45), 0.06)
            )
        }
    }

    @Test
    fun aWarpedFieldWithItsBoundIsKept() {
        // the place moved by a * sin(w ...) along each axis: steeper by at most a * w
        val a = 0.06
        val w = 9.0
        check("warped", Vector3(-1.0, -1.0, -1.0), Vector3(1.0, 1.0, 1.0), 0.06, 1.0 + a * w) { p ->
            val q = p + Vector3(sin(w * p.y), sin(w * p.z), sin(w * p.x)) * a
            Sdf.union(Sdf.torus(q, 0.6, 0.05), Sdf.sphere(q, 0.3), 0.05)
        }
    }

    @Test
    fun cellsThatDoNotComeInFoursAreKept() {
        // 25 by 29 by 13 cells
        check("odd", Vector3(-1.25, -1.45, -0.65), Vector3(1.25, 1.45, 0.65), 0.1, 1.0) { p ->
            Sdf.roundBox(p - Vector3(0.1, 0.0, 0.0), Vector3(0.45, 0.7, 0.2), 0.05)
        }
    }

    @Test
    fun aSurfaceThroughCornersAndCutByTheBoxIsKept() {
        val min = Vector3(-1.0, -1.0, -1.0)
        val cell = 0.1
        // a plane through a layer of corners, 0 at them exactly, and a ball larger than the box, both cut open by it
        check("plane", min, Vector3(1.0, 1.0, 1.0), cell, 1.0) { p -> p.x - (min.x + 7 * cell) }
        check("ball", min, Vector3(1.0, 1.0, 1.0), cell, 1.0) { p -> Sdf.sphere(p - Vector3(0.4, 0.3, 0.2), 1.1) }
    }

    @Test
    fun aBoundTooSmallLosesSurface() {
        // a ball of a cell's radius at the middle of a block of four cells, its corners all more than 2.4 cells off
        val cell = 0.1
        val min = Vector3.ZERO
        val max = Vector3(0.8, 0.8, 0.8)
        val field = { p: Vector3 -> Sdf.sphere(p - Vector3(0.2, 0.2, 0.2), 0.1) }
        val full = implicitMesh(min, max, cell, field = field)
        val right = implicitMesh(min, max, cell, lipschitz = 1.0, field = field)
        val wrong = implicitMesh(min, max, cell, lipschitz = 0.5, field = field)
        assertTrue(full.vertexData.positions.isNotEmpty())
        assertSame(full, right, "right")
        assertTrue(wrong.vertexData.positions.isEmpty(), "lost, ${wrong.vertexData.positions.size}")
    }
}
