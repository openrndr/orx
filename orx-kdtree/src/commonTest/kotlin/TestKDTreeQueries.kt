import org.openrndr.extra.kdtree.buildKDTree
import org.openrndr.extra.kdtree.intVector2Mapper
import org.openrndr.extra.kdtree.kdTree
import org.openrndr.math.IntVector2
import org.openrndr.math.Vector2
import org.openrndr.math.Vector3
import org.openrndr.math.Vector4
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class TestKDTreeQueries {
    private val random = Random(2)
    private fun vector2() = Vector2(random.nextDouble(), random.nextDouble())
    private fun vector3() = Vector3(random.nextDouble(), random.nextDouble(), random.nextDouble())
    private fun vector4() = Vector4(random.nextDouble(), random.nextDouble(), random.nextDouble(), random.nextDouble())

    private val points = List(1000) { vector2() }
    private val tree = points.kdTree()

    @Test
    fun `queries in 2D match a brute-force search`() {
        assertQueriesMatchBruteForce(tree, points, List(50) { vector2() }, k = 7, radius = 0.1)
    }

    @Test
    fun `queries in 3D match a brute-force search`() {
        val points = List(1000) { vector3() }
        assertQueriesMatchBruteForce(points.kdTree(), points, List(50) { vector3() }, k = 7, radius = 0.2)
    }

    @Test
    fun `queries in 4D match a brute-force search`() {
        val points = List(1000) { vector4() }
        assertQueriesMatchBruteForce(points.kdTree(), points, List(50) { vector4() }, k = 7, radius = 0.3)
    }

    @Test
    fun `queries among many equal coordinates and distances match a brute-force search`() {
        // the points have even coordinates and the queries odd ones, so no query is a point of the tree
        val points = List(1000) { IntVector2(2 * random.nextInt(10), 2 * random.nextInt(10)) }
        val queries = List(50) { IntVector2(2 * random.nextInt(10) + 1, 2 * random.nextInt(10) + 1) }
        val tree = buildKDTree(points.toMutableList(), 2, ::intVector2Mapper)
        assertQueriesMatchBruteForce(tree, points, queries, k = 7, radius = 3.0)
    }

    @Test
    fun `a point of the tree is left out of its own results by default`() {
        for (query in points.take(20)) {
            val others = points.filter { it !== query }.sortedBy { tree.sqrDistance(it, query) }
            assertEquals(others.first(), tree.findNearest(query))
            assertEquals(others.take(7), tree.findKNearest(query, 7))
            assertEquals(
                others.filter { it.distanceTo(query) <= 0.1 }.counts(),
                tree.findAllInRadius(query, 0.1).counts()
            )
        }
    }

    @Test
    fun `a point of the tree is in its own results with includeQuery`() {
        for (query in points.take(20)) {
            assertSame(query, tree.findNearest(query, includeQuery = true))
            assertSame(query, tree.findKNearest(query, 7, includeQuery = true).first())
            assertTrue(tree.findAllInRadius(query, 0.1, includeQuery = true).any { it === query })
        }
    }

    @Test
    fun `findKNearest with k beyond the number of points returns every point, nearest first`() {
        val points = List(10) { vector2() }
        val query = vector2()
        assertEquals(points.sortedBy { it.distanceTo(query) }, points.kdTree().findKNearest(query, 20))
    }

    @Test
    fun `findKNearest with k of zero returns no points`() {
        assertEquals(emptyList(), tree.findKNearest(vector2(), 0))
    }

    @Test
    fun `findKNearest with a negative k fails`() {
        assertFailsWith<IllegalArgumentException> { tree.findKNearest(vector2(), -1) }
    }

    @Test
    fun `findAllInRadius includes points at exactly the radius`() {
        val onCircle = listOf(Vector2(3.0, 4.0), Vector2(-5.0, 0.0), Vector2(0.0, -5.0))
        val outside = listOf(Vector2(3.0, 4.001), Vector2(6.0, 0.0))
        val found = (onCircle + outside).kdTree().findAllInRadius(Vector2.ZERO, 5.0)
        assertEquals(onCircle.counts(), found.counts())
    }

    @Test
    fun `a tree of one point finds that point`() {
        val point = vector2()
        val tree = listOf(point).kdTree()
        val query = vector2()
        assertSame(point, tree.findNearest(query))
        assertEquals(listOf(point), tree.findKNearest(query, 3))
        assertEquals(listOf(point), tree.findAllInRadius(query, 2.0))
        assertNull(tree.findNearest(point))
    }

    @Test
    fun `an empty tree finds nothing`() {
        val tree = emptyList<Vector2>().kdTree()
        assertNull(tree.findNearest(Vector2.ZERO))
        assertEquals(emptyList(), tree.findKNearest(Vector2.ZERO, 3))
        assertEquals(emptyList(), tree.findAllInRadius(Vector2.ZERO, 1.0))
    }
}
