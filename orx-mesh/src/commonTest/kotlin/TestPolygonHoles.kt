import org.openrndr.extra.mesh.IMeshData
import org.openrndr.extra.mesh.IndexedPolygon
import org.openrndr.extra.mesh.MeshData
import org.openrndr.extra.mesh.VertexData
import org.openrndr.extra.mesh.isTriangular
import org.openrndr.extra.mesh.join
import org.openrndr.extra.mesh.mapTextureCoords
import org.openrndr.extra.mesh.toFlatMeshData
import org.openrndr.extra.mesh.transform
import org.openrndr.extra.mesh.weld
import org.openrndr.extra.mesh.wireframe
import org.openrndr.extra.mesh.withPlanarTextureCoords
import org.openrndr.math.Vector2
import org.openrndr.math.Vector3
import org.openrndr.math.transforms.buildTransform
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TestPolygonHoles {
    private fun loop(indices: List<Int>) = IndexedPolygon(indices, indices, emptyList(), emptyList(), emptyList(), emptyList())

    /**
     * a square of 4 in the xy-plane, counterclockwise seen from +z, with a square hole of 2 in its middle, the hole
     * counterclockwise too or the other way round
     */
    private fun frame(holeReversed: Boolean): MeshData {
        val outer = listOf(Vector3(-2.0, -2.0, 0.0), Vector3(2.0, -2.0, 0.0), Vector3(2.0, 2.0, 0.0), Vector3(-2.0, 2.0, 0.0))
        val inner = listOf(Vector3(-1.0, -1.0, 0.0), Vector3(1.0, -1.0, 0.0), Vector3(1.0, 1.0, 0.0), Vector3(-1.0, 1.0, 0.0))
        val positions = outer + inner
        val hole = if (holeReversed) listOf(7, 6, 5, 4) else listOf(4, 5, 6, 7)
        return MeshData(
            VertexData(positions, textureCoords = positions.map { it.xy }),
            listOf(loop(listOf(0, 1, 2, 3)).copy(holes = listOf(loop(hole))))
        )
    }

    /** the area of the triangles of [mesh], each counted positive when counterclockwise seen from +z */
    private fun area(mesh: IMeshData): Double {
        val p = mesh.vertexData.positions
        return mesh.triangulate().polygons.sumOf { t ->
            val (a, b, c) = t.positions.map { p[it] }
            (b - a).cross(c - a).z / 2.0
        }
    }

    @Test
    fun aPolygonWithAHoleIsTriangulatedAroundTheHoleWhicheverWayTheHoleGoes() {
        for (reversed in listOf(false, true)) {
            val mesh = frame(reversed)
            assertFalse(mesh.isTriangular())
            val triangles = mesh.triangulate().polygons
            assertTrue(triangles.all { it.positions.size == 3 && it.holes.isEmpty() })
            assertEquals(12.0, area(mesh), 1E-9, "hole reversed: $reversed")
            // no triangle lies in the hole
            val p = mesh.vertexData.positions
            assertTrue(triangles.none { t ->
                val centroid = t.positions.map { p[it] }.reduce { a, b -> a + b } / 3.0
                abs(centroid.x) < 1.0 && abs(centroid.y) < 1.0
            })
            // the corners of the hole keep their texture coordinates
            assertTrue(triangles.all { t -> t.positions.zip(t.textureCoords).all { (a, b) -> p[a].xy == mesh.vertexData.textureCoords[b] } })
        }
    }

    @Test
    fun theTrianglesFaceTheWayThePolygonDoesInAnyPlane() {
        for (rotation in listOf(buildTransform { rotate(Vector3.UNIT_X, 90.0) }, buildTransform { rotate(Vector3(1.0, 2.0, 3.0), 123.0) },
            buildTransform { rotate(Vector3.UNIT_Y, 180.0) })) {
            for (reversed in listOf(false, true)) {
                val mesh = frame(reversed).transform(rotation)
                val p = mesh.vertexData.positions
                val facing = (rotation * Vector3.UNIT_Z.xyz0).xyz
                val triangles = mesh.triangulate().polygons
                assertTrue(triangles.all { t ->
                    val (a, b, c) = t.positions.map { p[it] }
                    (b - a).cross(c - a).dot(facing) > 0.0
                })
                assertEquals(12.0, triangles.sumOf { t ->
                    val (a, b, c) = t.positions.map { p[it] }
                    (b - a).cross(c - a).length / 2.0
                }, 1E-9)
            }
        }
    }

    @Test
    fun holesSurviveJoinWeldAndTransform() {
        val a = frame(false)
        val joined = listOf(a, a.transform(buildTransform { translate(10.0, 0.0, 0.0) })).join()
        assertEquals(2, joined.polygons.count { it.holes.size == 1 })
        assertEquals(24.0, area(joined), 1E-9)
        // the second frame refers to its own positions, its hole too
        assertEquals(listOf(12, 13, 14, 15), joined.polygons[1].holes.single().positions)

        val welded = listOf(a, a).join().weld(10)
        assertEquals(8, welded.vertexData.positions.size)
        assertTrue(welded.polygons.all { it.holes.size == 1 })

        // a mirror reverses the polygon and its hole, which keep facing the way they did
        val mirrored = a.transform(buildTransform { scale(-1.0, 1.0, 1.0) })
        assertEquals(12.0, area(mirrored), 1E-9)
    }

    @Test
    fun textureCoordinatesOfHolesAreMappedToo() {
        val planar = frame(false).withPlanarTextureCoords(Vector3.UNIT_X, Vector3.UNIT_Y)
        assertEquals(planar.polygons.single().positions, planar.polygons.single().textureCoords)
        assertEquals(planar.polygons.single().holes.single().positions, planar.polygons.single().holes.single().textureCoords)
        val scaled = frame(false).mapTextureCoords { it * 2.0 }
        assertEquals(Vector2(2.0, 2.0), scaled.vertexData.textureCoords[6])
    }

    @Test
    fun theWireframeOutlinesTheHoles() {
        val loops = frame(false).wireframe()
        assertEquals(2, loops.size)
        assertEquals(4, loops[1].size)
        assertTrue(loops[1].all { abs(it.x) == 1.0 && abs(it.y) == 1.0 })
    }

    @Test
    fun flatMeshDataHasTheTrianglesAroundTheHole() {
        val flat = frame(true).toFlatMeshData()
        assertEquals(8, flat.vertexCount)
        assertEquals(12.0, area(flat.toMeshData()), 1E-9)
    }
}
