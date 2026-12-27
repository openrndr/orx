import org.openrndr.extra.mesh.IndexedPolygon
import org.openrndr.extra.mesh.MeshData
import org.openrndr.extra.mesh.VertexData
import org.openrndr.extra.mesh.noise.blueNoise
import org.openrndr.extra.mesh.noise.blueNoiseSamples
import org.openrndr.extra.mesh.noise.tiledBlueNoise
import org.openrndr.extra.mesh.noise.uniform
import org.openrndr.math.Vector2
import org.openrndr.math.Vector3
import org.openrndr.shape.Rectangle
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class TestSampleElimination {
    /** a ball of [radius] of [sides] around and [segments] from pole to pole, with normals, without triangulation */
    private fun ball(radius: Double, sides: Int, segments: Int): MeshData {
        val positions = mutableListOf<Vector3>()
        for (j in 0..segments) for (i in 0 until sides) {
            val theta = PI * j / segments
            val phi = 2 * PI * i / sides
            positions += Vector3(sin(theta) * cos(phi), cos(theta), sin(theta) * sin(phi)) * radius
        }
        fun at(i: Int, j: Int) = j * sides + i % sides
        val polygons = mutableListOf<IndexedPolygon>()
        for (j in 0 until segments) for (i in 0 until sides) {
            val quad = listOf(at(i, j), at(i + 1, j), at(i + 1, j + 1), at(i, j + 1))
            polygons += IndexedPolygon(quad, emptyList(), emptyList(), quad, emptyList(), emptyList())
        }
        return MeshData(VertexData(positions = positions, normals = positions.map { it.normalized }), polygons)
    }

    /** the largest disk radius for [count] points over [area], packed hexagonally, half as far as the nearest two are then */
    private fun largest(area: Double, count: Int) = sqrt(area / (count * 2.0 * sqrt(3.0)))

    private fun nearest(points: List<Vector3>): Double {
        var best = Double.MAX_VALUE
        for (i in points.indices) for (j in i + 1 until points.size) best = min(best, (points[i] - points[j]).length)
        return best
    }

    /** the distance between the nearest two of [points], wrapping about the unit square */
    private fun nearestWrapped(points: List<Vector2>): Double {
        var best = Double.MAX_VALUE
        for (i in points.indices) for (j in i + 1 until points.size) {
            var dx = abs(points[i].x - points[j].x)
            var dy = abs(points[i].y - points[j].y)
            dx = min(dx, 1 - dx)
            dy = min(dy, 1 - dy)
            best = min(best, sqrt(dx * dx + dy * dy))
        }
        return best
    }

    @Test
    fun blueNoiseInTheUnitSquareTilesItAndItsFirstPositionsAreSpreadOutToo() {
        val count = 256
        val positions = tiledBlueNoise(count, random = Random(0x4a1a))
        assertEquals(count, positions.size)
        assertTrue(positions.all { it.x >= 0.0 && it.x < 1.0 && it.y >= 0.0 && it.y < 1.0 }, "within the square")
        // as far apart across the edges as within: the nearest two, wrapping, at least 1.2 times the largest radius
        val apart = nearestWrapped(positions) / largest(1.0, count)
        assertTrue(apart > 1.2, "the nearest two, wrapping, 1.2 times the largest disk radius apart, $apart")
        val random = nearestWrapped(List(count) { Vector2(Random(it).nextDouble(), Random(it + count).nextDouble()) })
        assertTrue(apart > 3.0 * random / largest(1.0, count), "much further apart than at random")
        val first = nearestWrapped(positions.take(count / 4)) / largest(1.0, count / 4)
        assertTrue(first > 1.0, "the first quarter spread out too, $first")
    }

    @Test
    fun blueNoiseOverTheSurfaceOfABallIsOnItAndSpreadOut() {
        val r = 0.5
        val mesh = ball(r, 48, 24)
        val count = 400
        val samples = mesh.blueNoiseSamples(count, progressive = true, random = Random(0x5e11))
        assertEquals(count, samples.size)
        // on the faceted ball, between the inscribed and the circumscribed radius
        assertTrue(samples.all { it.position.length in r * 0.99..r + 1E-9 }, "on the ball")
        assertTrue(samples.all { it.normal.dot(it.position.normalized) > 0.99 }, "its normals out")
        val triangles = mesh.triangulate().polygons
        assertTrue(samples.all { it.triangle in triangles.indices }, "on triangles of the triangulated mesh")
        assertTrue(samples.all { abs(it.barycentric.x + it.barycentric.y + it.barycentric.z - 1.0) < 1E-9 })

        val area = 4 * PI * r * r
        val apart = nearest(samples.map { it.position }) / largest(area, count)
        val uniform = nearest(mesh.uniform(count, Random(0x5e11))) / largest(area, count)
        assertTrue(apart > 1.2, "the nearest two at least 1.2 times the largest disk radius apart, $apart")
        assertTrue(apart > 4.0 * uniform, "much further apart than uniform samples, $apart against $uniform")
        val first = nearest(samples.take(count / 4).map { it.position }) / largest(area, count / 4)
        assertTrue(first > 1.0, "the first quarter spread out too, $first")
    }

    @Test
    fun blueNoiseIsRepeatableBySeedAndGivesNoneForNone() {
        val mesh = ball(1.0, 12, 6)
        assertEquals(mesh.blueNoise(50, random = Random(1)), mesh.blueNoise(50, random = Random(1)))
        assertEquals(0, mesh.blueNoise(0).size)
        assertEquals(10, mesh.blueNoise(10, oversample = 1).size)
    }

    @Test
    fun blueNoiseInARectangleIsInItAndSpreadOut() {
        val rectangle = Rectangle(10.0, 20.0, 3.0, 2.0)
        val count = 400
        val positions = rectangle.blueNoise(count, progressive = true, random = Random(7))
        assertEquals(count, positions.size)
        assertTrue(positions.all { it in rectangle }, "in the rectangle")
        val apart = nearest(positions.map { it.xy0 }) / largest(rectangle.area, count)
        assertTrue(apart > 1.2, "the nearest two at least 1.2 times the largest disk radius apart, $apart")
        val first = nearest(positions.take(count / 4).map { it.xy0 }) / largest(rectangle.area, count / 4)
        assertTrue(first > 1.0, "the first quarter spread out too, $first")
    }

    @Test
    fun blueNoiseFollowsADensity() {
        // three times as dense on the right as on the left
        val rectangle = Rectangle(0.0, 0.0, 2.0, 1.0)
        val count = 2000
        val positions = rectangle.blueNoise(count, random = Random(3)) { if (it.x > 1.0) 3.0 else 1.0 }
        val (right, left) = positions.partition { it.x > 1.0 }
        assertEquals(0.75, right.size.toDouble() / count, 0.03, "three quarters on the right")
        // each half spread out for as many as are in it, away from where the two meet
        for ((half, x) in listOf(left to 0.0..0.9, right to 1.1..2.0)) {
            val inner = half.filter { it.x in x }.map { it.xy0 }
            val apart = nearest(inner) / largest(1.0, half.size)
            assertTrue(apart > 1.0, "the nearest two of a half at least the largest disk radius for it apart, $apart")
        }
        // nowhere where it is 0, and not where it is less than 0
        assertTrue(rectangle.blueNoise(200, random = Random(3)) { if (it.x > 1.0) 1.0 else 0.0 }.all { it.x > 1.0 })
        assertFailsWith<IllegalArgumentException> { rectangle.blueNoise(10) { -1.0 } }
        assertFailsWith<IllegalArgumentException> { rectangle.blueNoise(10) { 0.0 } }
    }

    @Test
    fun blueNoiseOverTheSurfaceOfABallFollowsADensity() {
        val mesh = ball(0.5, 48, 24)
        val samples = mesh.blueNoiseSamples(400, random = Random(5)) { p -> if (p.y > 0.0) 1.0 else 0.0 }
        assertEquals(400, samples.size)
        assertTrue(samples.all { it.position.y > 0.0 }, "on the upper half only")
        val apart = nearest(samples.map { it.position }) / largest(PI * 0.5, 400)
        assertTrue(apart > 1.1, "spread out over the upper half, $apart")
    }
}
