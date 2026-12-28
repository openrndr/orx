import org.openrndr.extra.mesh.distance.parallelLayers
import org.openrndr.extra.mesh.distance.signedDistanceGrid
import kotlin.test.Test

class TestParallelLayers {
    @Test
    fun theDistanceGridInParallelIsThatOneLayerAfterTheOther() {
        val ball = sphere(0.3, 48, 24)
        assertSameGrid(signedDistanceGrid(ball, 0.01, 0.05), signedDistanceGrid(ball, 0.01, 0.05, parallelLayers), 0.0)
    }
}
