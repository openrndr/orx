import org.openrndr.extra.kdtree.findAllInRadius
import org.openrndr.extra.kdtree.findKNearest
import org.openrndr.extra.kdtree.findNearest
import org.openrndr.extra.kdtree.kdTree
import org.openrndr.math.Vector2
import org.openrndr.math.Vector3
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals

class TestIndexedKDTree {
    private val random = Random(0)
    private val points = List(1000) { Vector2(random.nextDouble(), random.nextDouble()) }
    private val tree = points.withIndex().kdTree()
    private val query = Vector2(0.5, 0.5)

    private fun bruteForceOrder() = points.indices.sortedBy { points[it].squaredDistanceTo(query) }

    @Test
    fun `findNearest returns the index of the nearest point`() {
        assertEquals(bruteForceOrder().first(), tree.findNearest(query)?.index)
    }

    @Test
    fun `findKNearest returns the indices of the k nearest points`() {
        assertEquals(bruteForceOrder().take(7), tree.findKNearest(query, 7).map { it.index })
    }

    @Test
    fun `findAllInRadius returns the indices of all points within the radius`() {
        val expected = points.indices.filter { points[it].distanceTo(query) <= 0.1 }.toSet()
        assertEquals(expected, tree.findAllInRadius(query, 0.1).map { it.index }.toSet())
    }

    @Test
    fun `duplicate points keep distinct indices`() {
        val duplicates = listOf(Vector3.ZERO, Vector3.ONE, Vector3.ZERO, Vector3.ZERO)
        val found = duplicates.withIndex().kdTree().findAllInRadius(Vector3.ZERO, 0.01)
        assertEquals(setOf(0, 2, 3), found.map { it.index }.toSet())
    }
}
