import org.openrndr.extra.meshgenerators.implicit.implicitMesh
import org.openrndr.extra.meshgenerators.implicit.parallelSlices
import org.openrndr.math.Vector3
import kotlin.test.Test
import kotlin.test.assertEquals

class TestParallelSlices {
    @Test
    fun parallelSlicesGiveTheSameMeshAsSequentialOnes() {
        val min = Vector3(-1.5, -1.5, -1.5)
        val max = Vector3(1.5, 1.5, 1.5)
        val field = { p: Vector3 -> p.length - 1.0 }
        val sequential = implicitMesh(min, max, 0.1, field = field)
        val parallel = implicitMesh(min, max, 0.1, forEachSlice = parallelSlices, field = field)
        assertEquals(sequential.vertexData.positions, parallel.vertexData.positions)
        assertEquals(sequential.polygons, parallel.polygons)
    }
}
