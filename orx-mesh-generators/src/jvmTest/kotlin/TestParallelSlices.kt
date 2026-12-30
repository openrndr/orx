import org.openrndr.extra.mesh.MeshData
import org.openrndr.extra.meshgenerators.implicit.Sdf
import org.openrndr.extra.meshgenerators.implicit.implicitMesh
import org.openrndr.extra.meshgenerators.implicit.parallelSlices
import org.openrndr.math.Vector3
import kotlin.test.Test
import kotlin.test.assertEquals

class TestParallelSlices {
    private val min = Vector3(-1.5, -1.5, -1.5)
    private val max = Vector3(1.5, 1.5, 1.5)

    // a sphere with a box cut out of it, for sharp edges, and a thin ring through it
    private val field = { p: Vector3 ->
        minOf(maxOf(p.length - 1.0, -Sdf.box(p - Vector3(0.6, 0.6, 0.6), Vector3(0.5, 0.5, 0.5))), Sdf.torus(p, 1.2, 0.05))
    }

    private fun assertSame(expected: MeshData, actual: MeshData) {
        assertEquals(expected.vertexData.positions, actual.vertexData.positions)
        assertEquals(expected.vertexData.normals, actual.vertexData.normals)
        assertEquals(expected.polygons, actual.polygons)
    }

    @Test
    fun parallelSlicesGiveTheSameMeshAsSequentialOnes() {
        for (sharp in listOf(false, true)) {
            val sequential = implicitMesh(min, max, 0.1, sharp = sharp, field = field)
            val parallel = implicitMesh(min, max, 0.1, sharp = sharp, forEachSlice = parallelSlices, field = field)
            assertSame(sequential, parallel)
        }
    }

    @Test
    fun parallelSlicesWithABoundGiveTheSameMesh() {
        for (sharp in listOf(false, true)) {
            val full = implicitMesh(min, max, 0.1, sharp = sharp, field = field)
            val parallel = implicitMesh(min, max, 0.1, sharp = sharp, lipschitz = 1.0, forEachSlice = parallelSlices, field = field)
            assertSame(full, parallel)
        }
    }

    @Test
    fun withoutNormalsTheShapeIsTheSame() {
        for (sharp in listOf(false, true)) {
            val with = implicitMesh(min, max, 0.1, sharp = sharp, forEachSlice = parallelSlices, field = field)
            val without = implicitMesh(min, max, 0.1, sharp = sharp, normals = false, forEachSlice = parallelSlices, field = field)
            assertEquals(with.vertexData.positions, without.vertexData.positions)
            assertEquals(with.vertexData.textureCoords, without.vertexData.textureCoords)
            assertEquals(with.polygons.map { it.positions }, without.polygons.map { it.positions })
            assertEquals(emptyList(), without.vertexData.normals)
            assertEquals(true, without.polygons.all { it.normals.isEmpty() })
        }
    }
}
