import org.openrndr.extra.mesh.FlatMeshData
import org.openrndr.extra.mesh.IndexedPolygon
import org.openrndr.extra.mesh.MeshData
import org.openrndr.extra.mesh.VertexData
import org.openrndr.extra.mesh.join
import org.openrndr.extra.mesh.mapTextureCoords
import org.openrndr.extra.mesh.scaleTextureCoords
import org.openrndr.extra.mesh.toFlatMeshData
import org.openrndr.extra.mesh.transform
import org.openrndr.extra.mesh.withPlanarTextureCoords
import org.openrndr.math.Vector2
import org.openrndr.math.Vector3
import org.openrndr.math.transforms.buildTransform
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TestMeshDataOperations {
    @Test
    fun flatMeshDataSharesVerticesThatShareAllAttributes() {
        // a sphere shares positions and normals: as many vertices as positions
        val ball = sphere(1.0, 16, 8)
        val flat = ball.toFlatMeshData()
        assertEquals(ball.vertexData.positions.size, flat.vertexCount)
        assertEquals(ball.triangulate().polygons.size, flat.triangleCount)
        // a cube has a normal per face: its corners split, four per face
        val box = cube(2.0).toFlatMeshData()
        assertEquals(24, box.vertexCount)
        assertEquals(12, box.triangleCount)
        assertTrue(box.normals != null && box.textureCoords != null && box.colors == null && box.tangents == null)
    }

    @Test
    fun flatMeshDataRoundTrips() {
        val box = cube(2.0, Vector3(1.0, 2.0, 3.0))
        val back = box.toFlatMeshData().toMeshData()
        assertEquals(8.0, volume(back), 1e-9)
        assertTrue(woundAlongNormals(back))
        assertEquals(12, back.polygons.size)
    }

    @Test
    fun flatTangentsCarryTheHandednessOfTheBitangents() {
        val positions = listOf(Vector3.ZERO, Vector3.UNIT_X, Vector3.UNIT_Y)
        val p = listOf(0, 1, 2)
        fun mesh(bitangent: Vector3) = MeshData(
            VertexData(positions, normals = List(3) { Vector3.UNIT_Z }, tangents = List(3) { Vector3.UNIT_X },
                bitangents = List(3) { bitangent }),
            listOf(IndexedPolygon(p, emptyList(), emptyList(), p, p, p))
        )
        assertEquals(1.0f, mesh(Vector3.UNIT_Y).toFlatMeshData().tangents!![3])
        val mirrored = mesh(-Vector3.UNIT_Y).toFlatMeshData()
        assertEquals(-1.0f, mirrored.tangents!![3])
        // and back: the bitangent is the cross of normal and tangent times the handedness
        assertEquals(-Vector3.UNIT_Y, mirrored.toMeshData().vertexData.bitangents[0])
    }

    @Test
    fun triangulatedQuadsKeepTheAttributesOfTheirCorners() {
        val box = cube(2.0)
        for (quad in box.polygons) {
            val corner = quad.positions.zip(quad.textureCoords).toMap()
            for (triangle in quad.triangulate(box.vertexData)) {
                assertEquals(triangle.positions.map { corner.getValue(it) }, triangle.textureCoords)
            }
        }
    }

    @Test
    fun textureCoordinatesAreMappedAndScaled() {
        val box = cube(1.0)
        val scaled = box.scaleTextureCoords(Vector2(2.0, 3.0))
        assertEquals(box.vertexData.textureCoords.map { it * Vector2(2.0, 3.0) }, scaled.vertexData.textureCoords)
        assertEquals(box.polygons, scaled.polygons)
        val flipped = box.mapTextureCoords { Vector2(1.0 - it.x, it.y) }
        assertEquals(box.vertexData.textureCoords.map { Vector2(1.0 - it.x, it.y) }, flipped.vertexData.textureCoords)
    }

    @Test
    fun aFlatMeshWithoutIndicesIsATriangleSoup() {
        val flat = FlatMeshData(floatArrayOf(0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f, 0f))
        assertEquals(1, flat.triangleCount)
        assertEquals(listOf(0, 1, 2), flat.toMeshData().polygons.single().positions)
    }

    @Test
    fun transformKeepsNormalsPerpendicularAndMirrorsKeepTheirWinding() {
        val ball = sphere(1.0, 24, 12)
        val stretched = ball.transform(buildTransform { scale(3.0, 1.0, 0.5) })
        // the normal of a point on an ellipsoid x²/a² + y²/b² + z²/c² = 1 is along (x/a², y/b², z/c²)
        for ((i, p) in stretched.vertexData.positions.withIndex()) {
            val expected = Vector3(p.x / 9.0, p.y, p.z / 0.25).normalized
            assertTrue(stretched.vertexData.normals[i].distanceTo(expected) < 1e-9, "normal at $p")
        }
        assertEquals(volume(ball) * 1.5, volume(stretched), 1e-9)
        val mirrored = ball.transform(buildTransform { scale(-1.0, 1.0, 1.0) })
        assertEquals(volume(ball), volume(mirrored), 1e-9)
        assertTrue(woundAlongNormals(mirrored))
    }

    @Test
    fun joiningAListAddsTheVolumes() {
        val joined = listOf(cube(1.0), cube(1.0, Vector3(5.0, 0.0, 0.0)), sphere(1.0)).join()
        assertEquals(2.0 + volume(sphere(1.0)), volume(joined), 1e-9)
        assertTrue(woundAlongNormals(joined))
        assertEquals(0, emptyList<MeshData>().join().polygons.size)
    }

    @Test
    fun mutableMeshDataConvertsBothWays() {
        val box = cube(1.0)
        val mutable = box.toMutableMeshData()
        assertEquals(box.polygons, mutable.toMeshData().polygons)
        assertEquals(2.0, volume(mutable.join(cube(1.0, Vector3(3.0, 0.0, 0.0)))), 1e-9)
    }

    @Test
    fun planarTextureCoordinatesAreWherePositionsFallOnThePlane() {
        val box = cube(2.0).withPlanarTextureCoords(Vector3(0.5, 0.0, 0.0), Vector3(0.0, 2.0, 0.0), Vector3(-1.0, -1.0, 0.0))
        for (polygon in box.polygons) {
            for (k in polygon.positions.indices) {
                val p = box.vertexData.positions[polygon.positions[k]]
                val uv = box.vertexData.textureCoords[polygon.textureCoords[k]]
                assertTrue(abs((p.x + 1.0) * 0.5 - uv.x) < 1e-12 && abs((p.y + 1.0) * 2.0 - uv.y) < 1e-12)
            }
        }
    }
}
