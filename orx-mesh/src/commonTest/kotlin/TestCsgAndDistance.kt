import org.openrndr.extra.mesh.csg.solidOf
import org.openrndr.extra.mesh.distance.signedDistanceGrid
import org.openrndr.extra.mesh.distance.triangleDistance
import org.openrndr.extra.mesh.transform
import org.openrndr.math.Vector3
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TestCsgAndDistance {
    @Test
    fun solidsAddTakeAwayAndMeetAsTheirVolumesHaveIt() {
        // two cubes of 2, overlapping by a cube of 1
        val a = solidOf(cube(2.0))
        val b = solidOf(cube(2.0, Vector3(1.0, 1.0, 1.0)))
        assertEquals(8.0, volume(a.toMeshData()), 1e-6)
        assertEquals(15.0, volume((a + b).toMeshData()), 1e-6)
        assertEquals(7.0, volume((a - b).toMeshData()), 1e-6)
        assertEquals(1.0, volume(a.intersect(b).toMeshData()), 1e-6)
        assertTrue(woundAlongNormals((a - b).toMeshData()))
    }

    @Test
    fun aBallLessAShaftThroughIt() {
        val ball = sphere(1.0, 32, 16)
        val shaft = cube(1.0).transform(org.openrndr.math.transforms.buildTransform { scale(0.5, 4.0, 0.5) })
        val cut = (solidOf(ball) - solidOf(shaft)).toMeshData()
        val expected = volume(ball) - volume(solidOf(ball).intersect(solidOf(shaft)).toMeshData())
        assertEquals(expected, volume(cut), 1e-4)
        assertTrue(abs(volume(cut) - (4.0 / 3.0 * PI - 0.25 * 2.0)) < 0.15)
        assertTrue(woundAlongNormals(cut))
    }

    @Test
    fun whatIsCutKeepsItsTextureCoordinatesInterpolated() {
        val cut = (solidOf(cube(2.0)) - solidOf(cube(2.0, Vector3(1.0, 0.0, 0.0)))).toMeshData()
        assertTrue(cut.vertexData.textureCoords.all { it.x in -1e-6..1.000001 && it.y in -1e-6..1.000001 })
    }

    @Test
    fun theDistanceToATriangleFromItsFaceEdgesAndCorners() {
        val a = Vector3(0.0, 0.0, 0.0); val b = Vector3(1.0, 0.0, 0.0); val c = Vector3(0.0, 1.0, 0.0)
        assertEquals(0.5, triangleDistance(Vector3(0.2, 0.2, 0.5), a, b, c), 1e-12)
        assertEquals(0.5, triangleDistance(Vector3(0.5, -0.5, 0.0), a, b, c), 1e-12)
        assertEquals(1.0, triangleDistance(Vector3(-1.0, 0.0, 0.0), a, b, c), 1e-12)
        assertEquals(sqrt(0.5), triangleDistance(Vector3(1.0, 1.0, 0.0), a, b, c), 1e-12)
    }

    @Test
    fun theDistanceGridOfABallIsItsDistanceNegativeInside() {
        val ball = sphere(0.3, 48, 24)
        val grid = signedDistanceGrid(ball, 0.02, 0.08)
        // the facets lie within a few thousandths of the ball, the grid between its points within a little more
        for (p in listOf(Vector3(0.31, 0.0, 0.0), Vector3(0.0, -0.28, 0.0), Vector3(0.2, 0.2, 0.05), Vector3(0.0, 0.0, 0.335))) {
            assertEquals((p.length - 0.3).coerceIn(-0.08, 0.08), grid.at(p), 0.01, "at $p")
        }
        assertTrue(grid.at(Vector3.ZERO) <= -0.08 + 1e-9)
        assertTrue(grid.at(Vector3(1.0, 0.0, 0.0)) >= 0.08)
        val soft = grid.blurred(0.03)
        assertTrue(soft.at(Vector3.ZERO) < 0.0 && soft.at(Vector3(0.4, 0.0, 0.0)) > 0.0)
    }
}
