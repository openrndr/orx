import org.openrndr.extra.bvh.BVHNode3D
import org.openrndr.extra.bvh.Ray3D
import org.openrndr.extra.bvh.findIntersectingPairs
import org.openrndr.math.Vector3
import org.openrndr.shape.Box
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TestBVHNode3D {
    private val random = Random(7)

    private fun randomVector(scale: Double) =
        Vector3(random.nextDouble(-scale, scale), random.nextDouble(-scale, scale), random.nextDouble(-scale, scale))

    private val boxes = List(400) {
        Box(randomVector(10.0), random.nextDouble(0.1, 2.0), random.nextDouble(0.1, 2.0), random.nextDouble(0.1, 2.0))
    }

    private fun Box.contains(p: Vector3) =
        p.x in corner.x..corner.x + width && p.y in corner.y..corner.y + height && p.z in corner.z..corner.z + depth

    private fun Box.overlaps(o: Box) =
        corner.x <= o.corner.x + o.width && o.corner.x <= corner.x + width &&
                corner.y <= o.corner.y + o.height && o.corner.y <= corner.y + height &&
                corner.z <= o.corner.z + o.depth && o.corner.z <= corner.z + depth

    /** brute force slab test, the entry distance or null */
    private fun Box.hit(ray: Ray3D): Double? {
        var near = 0.0
        var far = Double.POSITIVE_INFINITY
        val lo = listOf(corner.x, corner.y, corner.z)
        val hi = listOf(corner.x + width, corner.y + height, corner.z + depth)
        val o = listOf(ray.origin.x, ray.origin.y, ray.origin.z)
        val d = listOf(ray.direction.x, ray.direction.y, ray.direction.z)
        for (i in 0 until 3) {
            if (d[i] == 0.0) {
                if (o[i] < lo[i] || o[i] > hi[i]) return null
            } else {
                val t0 = (lo[i] - o[i]) / d[i]
                val t1 = (hi[i] - o[i]) / d[i]
                near = max(near, min(t0, t1))
                far = min(far, max(t0, t1))
            }
        }
        return if (near <= far) near else null
    }

    private fun Box.distanceTo(p: Vector3): Double {
        val dx = max(max(corner.x - p.x, 0.0), p.x - corner.x - width)
        val dy = max(max(corner.y - p.y, 0.0), p.y - corner.y - height)
        val dz = max(max(corner.z - p.z, 0.0), p.z - corner.z - depth)
        return sqrt(dx * dx + dy * dy + dz * dz)
    }

    private val tree = BVHNode3D.build(boxes) { it }

    @Test
    fun `point and box queries agree with brute force`() {
        repeat(200) {
            val p = randomVector(11.0)
            assertEquals(boxes.indices.filter { boxes[it].contains(p) }.toSet(), tree.queryPoint(p).toSet())
            val q = Box(randomVector(10.0), 3.0, 2.0, 1.0)
            assertEquals(boxes.indices.filter { boxes[it].overlaps(q) }.toSet(), tree.queryBox(q).toSet())
        }
    }

    @Test
    fun `intersecting pairs agree with brute force`() {
        val expected = mutableSetOf<Pair<Int, Int>>()
        for (i in boxes.indices) for (j in i + 1 until boxes.size) {
            if (boxes[i].overlaps(boxes[j])) expected.add(i to j)
        }
        val pairs = findIntersectingPairs(tree)
        assertEquals(pairs.size, pairs.map { (a, b) -> min(a, b) to max(a, b) }.toSet().size, "each pair once")
        assertEquals(expected, pairs.map { (a, b) -> min(a, b) to max(a, b) }.toSet())

        val others = List(100) { Box(randomVector(10.0), 1.0, 1.0, 1.0) }
        val otherTree = BVHNode3D.build(others) { it }
        val bipartite = mutableSetOf<Pair<Int, Int>>()
        for (i in boxes.indices) for (j in others.indices) if (boxes[i].overlaps(others[j])) bipartite.add(i to j)
        assertEquals(bipartite, findIntersectingPairs(tree, otherTree).toSet())
    }

    @Test
    fun `rays agree with brute force`() {
        repeat(200) {
            val ray = Ray3D(randomVector(15.0), randomVector(1.0))
            val expected = boxes.indices.mapNotNull { i -> boxes[i].hit(ray)?.let { i to it } }.sortedBy { it.second }
            val first = tree.intersect(ray) { boxes[it].hit(ray) }
            if (expected.isEmpty()) {
                assertNull(first)
            } else {
                assertNotNull(first)
                assertEquals(expected.first().second, first.distance, 1E-9)
            }
            val all = tree.intersectAll(ray) { boxes[it].hit(ray) }
            assertEquals(expected.map { it.first }.toSet(), all.map { it.index }.toSet())
            assertTrue(all.zipWithNext().all { (a, b) -> a.distance <= b.distance })
        }
    }

    @Test
    fun `nearest agrees with brute force`() {
        repeat(200) {
            val p = randomVector(20.0)
            val expected = boxes.minOf { it.distanceTo(p) }
            val nearest = tree.nearest(p) { boxes[it].distanceTo(p) }
            assertNotNull(nearest)
            assertEquals(expected, nearest.distance, 1E-12)
        }
    }

    @Test
    fun `objects with equal centers build and query`() {
        val same = List(37) { Box(Vector3.ZERO, 1.0, 1.0, 1.0) }
        val sameTree = BVHNode3D.build(same) { it }
        assertEquals(same.indices.toSet(), sameTree.queryPoint(Vector3(0.5, 0.5, 0.5)).toSet())
        assertEquals(37 * 36 / 2, findIntersectingPairs(sameTree).size)

        // equal along the split axis only, with more than half at the median
        val flat = List(40) { Box(Vector3(if (it < 5) -3.0 else 0.0, it * 0.1, 0.0), 10.0, 0.05, 0.05) }
        val flatTree = BVHNode3D.build(flat) { it }
        assertEquals(flat.indices.toSet(), flatTree.queryBox(Box(Vector3(-5.0, -1.0, -1.0), 20.0, 10.0, 2.0)).toSet())
    }
}
