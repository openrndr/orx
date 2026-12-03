import org.openrndr.extra.kdtree.KDTreeNode
import org.openrndr.extra.kdtree.buildKDTree
import org.openrndr.extra.kdtree.findAllNodes
import org.openrndr.extra.kdtree.intVector2Mapper
import org.openrndr.extra.kdtree.kdTree
import org.openrndr.math.IntVector2
import org.openrndr.math.Vector2
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class TestKDTreeInsertRemove {
    private val random = Random(3)
    private fun vector2s(n: Int) = List(n) { Vector2(random.nextDouble(), random.nextDouble()) }

    /** the node that holds [item]; nodes can change items when another node is removed, so look it up each time */
    private fun <T> KDTreeNode<T>.nodeOf(item: T) = findAllNodes(this).single { it.item === item }

    @Test
    fun `insert returns the leaf that holds the new point`() {
        val tree = vector2s(100).kdTree()
        val point = Vector2(0.5, 0.5)
        val node = tree.insert(point)
        assertSame(point, node.item)
        assertSame(node, tree.nodeOf(point))
        assertTrue(node.isLeaf)
    }

    @Test
    fun `inserted points are found by queries`() {
        val points = vector2s(300)
        val inserted = vector2s(300)
        val tree = points.kdTree()
        inserted.forEach { tree.insert(it) }

        assertValidKDTree(tree)
        assertEquals((points + inserted).counts(), tree.items().counts())
        assertQueriesMatchBruteForce(tree, points + inserted, vector2s(50), k = 7, radius = 0.1)
    }

    @Test
    fun `a tree grown from one point by inserting the others is valid`() {
        val points = vector2s(300)
        val tree = points.take(1).kdTree()
        points.drop(1).forEach { tree.insert(it) }

        assertValidKDTree(tree)
        assertEquals(points.counts(), tree.items().counts())
        assertQueriesMatchBruteForce(tree, points, vector2s(50), k = 7, radius = 0.1)
    }

    @Test
    fun `points inserted into an empty tree are found`() {
        val points = vector2s(300)
        val tree = emptyList<Vector2>().kdTree()
        assertSame(tree, tree.insert(points.first()), "the first point does not go into the root")
        points.drop(1).forEach { tree.insert(it) }

        assertValidKDTree(tree)
        assertEquals(points.counts(), tree.items().counts())
        assertQueriesMatchBruteForce(tree, points, vector2s(50), k = 7, radius = 0.1)
    }

    @Test
    fun `a tree whose points are all removed finds nothing and can be filled again`() {
        val points = vector2s(50)
        val tree = points.kdTree()
        for (point in points) {
            tree.remove(tree.nodeOf(point))
        }
        val query = Vector2(0.5, 0.5)
        assertNull(tree.findNearest(query))
        assertEquals(emptyList(), tree.findKNearest(query, 3))
        assertEquals(emptyList(), tree.findAllInRadius(query, 1.0))

        points.forEach { tree.insert(it) }
        assertValidKDTree(tree)
        assertEquals(points.counts(), tree.items().counts())
    }

    @Test
    fun `removed points are no longer found`() {
        val points = vector2s(300)
        val removed = points.shuffled(random).take(250)
        val tree = points.kdTree()
        for (point in removed) {
            tree.remove(tree.nodeOf(point))
            assertValidKDTree(tree)
        }

        val remaining = points - removed.toSet()
        assertEquals(remaining.counts(), tree.items().counts())
        assertQueriesMatchBruteForce(tree, remaining, vector2s(50), k = 7, radius = 0.1)
    }

    @Test
    fun `removed points among many equal coordinates are no longer found`() {
        val points = List(300) { IntVector2(2 * random.nextInt(10), 2 * random.nextInt(10)) }
        val queries = List(50) { IntVector2(2 * random.nextInt(10) + 1, 2 * random.nextInt(10) + 1) }
        val removed = points.shuffled(random).take(200)
        val tree = buildKDTree(points.toMutableList(), 2, ::intVector2Mapper)
        for (point in removed) {
            tree.remove(tree.nodeOf(point))
            assertValidKDTree(tree)
        }

        // the points are compared by identity, since equal points are still different items
        val remaining = points.filter { point -> removed.none { it === point } }
        assertEquals(remaining.counts(), tree.items().counts())
        assertQueriesMatchBruteForce(tree, remaining, queries, k = 7, radius = 3.0)
    }

    @Test
    fun `removing a leaf detaches it from its parent`() {
        val tree = vector2s(100).kdTree()
        val leaf = findAllNodes(tree).first { it.isLeaf }
        val parent = leaf.parent!!
        val point = leaf.item!!

        tree.remove(leaf)

        assertTrue(parent.children.none { it === leaf })
        assertTrue(tree.items().none { it === point })
        assertValidKDTree(tree)
    }

    @Test
    fun `removing the root keeps the other points`() {
        val points = vector2s(100)
        val tree = points.kdTree()
        val root = tree.item!!

        tree.remove(tree)

        assertNull(tree.parent)
        assertEquals((points - root).counts(), tree.items().counts())
        assertValidKDTree(tree)
    }

    @Test
    fun `removing a node that only has a right subtree keeps the other points`() {
        // each point lies right of the root in x, so the root has no left subtree
        val points = listOf(Vector2(0.0, 0.0), Vector2(1.0, 0.5), Vector2(2.0, 0.2), Vector2(3.0, 0.8), Vector2(1.5, 0.1))
        val tree = points.take(1).kdTree()
        points.drop(1).forEach { tree.insert(it) }
        assertNull(tree.children[0])

        tree.remove(tree)

        assertEquals(points.drop(1).counts(), tree.items().counts())
        assertValidKDTree(tree)
    }
}
