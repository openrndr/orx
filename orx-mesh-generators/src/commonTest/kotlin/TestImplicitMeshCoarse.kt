import org.openrndr.extra.mesh.MeshData
import org.openrndr.extra.meshgenerators.implicit.Sdf
import org.openrndr.extra.meshgenerators.implicit.implicitMesh
import org.openrndr.math.Vector3
import kotlin.math.abs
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
    private fun check(
        name: String, min: Vector3, max: Vector3, cell: Double, lipschitz: Double?, lipschitzInside: Double? = lipschitz,
        fewer: Boolean = true, field: (Vector3) -> Double
    ) {
        for (sharp in listOf(false, true)) {
            var asked = 0
            val counted = { p: Vector3 -> asked++; field(p) }
            val full = implicitMesh(min, max, cell, sharp = sharp, field = counted)
            val fullAsks = asked
            asked = 0
            val coarse = implicitMesh(min, max, cell, sharp = sharp, lipschitz = lipschitz, lipschitzInside = lipschitzInside, field = counted)
            assertTrue(full.vertexData.positions.isNotEmpty(), "$name: a surface to mesh")
            assertSame(full, coarse, "$name, sharp $sharp")
            if (fewer) assertTrue(asked < fullAsks, "$name, sharp $sharp: fewer asks, $asked of $fullAsks")
            else assertTrue(asked <= fullAsks, "$name, sharp $sharp: no more asks, $asked of $fullAsks")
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

    @Test
    fun aJumpInsideIsKeptWithABoundOutsideOnly() {
        // a large ball blended with a flat ellipsoid: the distance of the ellipsoid jumps in its middle, from its least
        // radius, 0.12, under 3.5 cells, towards its largest, so no bound holds inside; outside it changes by less than 1.6
        val field = { p: Vector3 ->
            Sdf.union(Sdf.sphere(p, 0.6), Sdf.ellipsoid(p - Vector3(0.55, 0.3, 0.0), Vector3(0.5, 0.12, 0.3)), 0.05)
        }
        check("ellipsoid", Vector3(-1.1, -1.0, -1.0), Vector3(1.2, 1.0, 1.0), 0.05, 1.6, null, field = field)
    }

    @Test
    fun aShellAndAHollowAreKept() {
        // a shell, the solid between two outsides, the hollow within it and the space around it
        val shell = { p: Vector3 -> abs(Sdf.sphere(p, 0.6)) - 0.04 }
        // a box with a hollow ball within it, its walls thick enough for blocks inside them to be left out
        val hollow = { p: Vector3 -> maxOf(Sdf.box(p, Vector3(0.9, 0.85, 0.9)), -Sdf.sphere(p - Vector3(0.1, 0.0, 0.0), 0.35)) }
        val min = Vector3(-1.4, -1.4, -1.4)
        val max = Vector3(1.4, 1.4, 1.4)
        for ((name, field) in listOf("shell" to shell, "hollow" to hollow)) {
            check("$name, outside", min, max, 0.05, 1.0, null, field = field)
            // the solid of the shell is thinner than 3.5 cells, so that none of it is left out
            check("$name, inside", min, max, 0.05, null, 1.0, fewer = name != "shell", field = field)
            check("$name, both", min, max, 0.05, 1.0, 1.0, field = field)
        }
    }

    @Test
    fun eachSideIsLeftOutOnlyByItsOwnBound() {
        // a ball, with corners deep inside it and deep outside it, further than a block's diagonal and 3.5 cells
        val cell = 0.05
        val min = Vector3(-1.6, -1.6, -1.6)
        val max = Vector3(1.6, 1.6, 1.6)
        fun asks(lipschitz: Double?, lipschitzInside: Double?): Pair<Int, Int> {
            var deepInside = 0
            var deepOutside = 0
            implicitMesh(min, max, cell, lipschitz = lipschitz, lipschitzInside = lipschitzInside) { p ->
                val d = Sdf.sphere(p, 0.9)
                if (d < -0.6) deepInside++
                if (d > 0.6) deepOutside++
                d
            }
            return deepInside to deepOutside
        }
        val full = asks(null, null)
        val outside = asks(1.0, null)
        val inside = asks(null, 1.0)
        val both = asks(1.0, 1.0)
        assertTrue(full.first > 0 && full.second > 0)
        assertEquals(full.first, outside.first, "inside asked in full with a bound outside only")
        assertTrue(outside.second < full.second / 10, "outside left out, ${outside.second} of ${full.second}")
        assertEquals(full.second, inside.second, "outside asked in full with a bound inside only")
        assertTrue(inside.first < full.first / 10, "inside left out, ${inside.first} of ${full.first}")
        assertEquals(outside.second, both.second)
        assertEquals(inside.first, both.first)
    }

    @Test
    fun aBoundAloneHoldsOnBothSides() {
        // lipschitz alone asks the field at the same places, in the same order, as the same bound given for both sides
        val field = { p: Vector3 -> Sdf.union(Sdf.sphere(p, 0.5), Sdf.torus(p, 0.7, 0.1), 0.1) }
        fun asked(mesh: (field: (Vector3) -> Double) -> MeshData): List<Vector3> {
            val points = mutableListOf<Vector3>()
            mesh { p -> points += p; field(p) }
            return points
        }
        val min = Vector3(-1.0, -1.0, -1.0)
        val max = Vector3(1.0, 1.0, 1.0)
        for (sharp in listOf(false, true)) {
            val alone = asked { f -> implicitMesh(min, max, 0.05, sharp = sharp, lipschitz = 1.3, field = f) }
            val both = asked { f -> implicitMesh(min, max, 0.05, sharp = sharp, lipschitz = 1.3, lipschitzInside = 1.3, field = f) }
            assertEquals(both, alone, "sharp $sharp")
        }
    }
}
