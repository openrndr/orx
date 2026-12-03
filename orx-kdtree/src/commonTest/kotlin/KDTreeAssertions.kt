import org.openrndr.extra.kdtree.KDTreeNode
import org.openrndr.extra.kdtree.findAllNodes
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** the squared distance between [a] and [b], measured the way the tree measures it */
internal fun <T> KDTreeNode<T>.sqrDistance(a: T, b: T): Double {
    var sum = 0.0
    for (i in 0 until dimensions) {
        val d = mapper(a, i) - mapper(b, i)
        sum += d * d
    }
    return sum
}

/** the items held by the nodes of the tree */
internal fun <T> KDTreeNode<T>.items(): List<T> = findAllNodes(this).map { assertNotNull(it.item) }

/** how many times each element occurs, to compare lists regardless of their order */
internal fun <T> List<T>.counts(): Map<T, Int> = groupingBy { it }.eachCount()

/**
 * Asserts the invariants that the queries rely on: every node holds an item and splits space at that item's
 * coordinate in the node's dimension, the dimension cycles from parent to child, children point back to their
 * parent, and the items on the left of a split are at or below it and the items on the right at or above it.
 */
internal fun <T> assertValidKDTree(root: KDTreeNode<T>) {
    for (node in findAllNodes(root)) {
        val item = assertNotNull(node.item, "a node holds no item")
        assertEquals(node.mapper(item, node.dimension), node.median, "a median is not the coordinate of its item")
        for ((side, child) in node.children.withIndex()) {
            if (child == null) continue
            assertSame(node, child.parent, "a child does not point back to its parent")
            assertEquals((node.dimension + 1) % node.dimensions, child.dimension, "a child splits the wrong dimension")
            for (descendant in child.items()) {
                val value = node.mapper(descendant, node.dimension)
                if (side == 0) {
                    assertTrue(value <= node.median, "an item left of a split lies above it")
                } else {
                    assertTrue(value >= node.median, "an item right of a split lies below it")
                }
            }
        }
    }
}

/**
 * Asserts that the three queries of [tree] agree with a brute-force search of [points] for each of [queries].
 * Results are compared by their distances, so that points at equal distances may come in any order.
 */
internal fun <T> assertQueriesMatchBruteForce(
    tree: KDTreeNode<T>,
    points: List<T>,
    queries: List<T>,
    k: Int,
    radius: Double
) {
    for (query in queries) {
        val expected = points.sortedBy { tree.sqrDistance(it, query) }

        val nearest = assertNotNull(tree.findNearest(query))
        assertEquals(tree.sqrDistance(expected.first(), query), tree.sqrDistance(nearest, query))

        assertEquals(
            expected.take(k).map { tree.sqrDistance(it, query) },
            tree.findKNearest(query, k).map { tree.sqrDistance(it, query) }
        )

        assertEquals(
            expected.filter { tree.sqrDistance(it, query) <= radius * radius }.counts(),
            tree.findAllInRadius(query, radius).counts()
        )
    }
}
