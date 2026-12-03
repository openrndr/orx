import org.openrndr.extra.kdtree.buildKDTree
import org.openrndr.extra.kdtree.findAllNodes
import org.openrndr.extra.kdtree.intVector2Mapper
import org.openrndr.extra.kdtree.kdTree
import org.openrndr.math.IntVector2
import org.openrndr.math.Vector2
import org.openrndr.math.Vector3
import org.openrndr.math.Vector4
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals

class TestKDTreeBuild {
    private val random = Random(1)

    @Test
    fun `a tree of 2D points holds every point and is valid`() {
        val points = List(1000) { Vector2(random.nextDouble(), random.nextDouble()) }
        val tree = points.kdTree()
        assertEquals(points.counts(), tree.items().counts())
        assertValidKDTree(tree)
    }

    @Test
    fun `a tree of 3D points holds every point and is valid`() {
        val points = List(1000) { Vector3(random.nextDouble(), random.nextDouble(), random.nextDouble()) }
        val tree = points.kdTree()
        assertEquals(points.counts(), tree.items().counts())
        assertValidKDTree(tree)
    }

    @Test
    fun `a tree of 4D points holds every point and is valid`() {
        val points = List(1000) {
            Vector4(random.nextDouble(), random.nextDouble(), random.nextDouble(), random.nextDouble())
        }
        val tree = points.kdTree()
        assertEquals(points.counts(), tree.items().counts())
        assertValidKDTree(tree)
    }

    @Test
    fun `a tree of points with many equal coordinates holds every point and is valid`() {
        val points = List(1000) { IntVector2(random.nextInt(10), random.nextInt(10)) }
        val tree = buildKDTree(points.toMutableList(), 2, ::intVector2Mapper)
        assertEquals(points.counts(), tree.items().counts())
        assertValidKDTree(tree)
    }

    @Test
    fun `the root splits the first dimension`() {
        val tree = List(10) { Vector3(random.nextDouble(), random.nextDouble(), random.nextDouble()) }.kdTree()
        assertEquals(0, tree.dimension)
    }

    @Test
    fun `findAllNodes lists each node once`() {
        val tree = List(1000) { Vector2(random.nextDouble(), random.nextDouble()) }.kdTree()
        val nodes = findAllNodes(tree)
        assertEquals(1000, nodes.size)
        assertEquals(1000, nodes.toSet().size)
    }

    @Test
    fun `a list that holds the same point object more than once gives a tree that holds it each time`() {
        val repeated = Vector2(0.5, 0.5)
        val points = listOf(repeated, Vector2(0.1, 0.9), repeated, Vector2(0.9, 0.1))
        val tree = points.kdTree()
        assertEquals(points.counts(), tree.items().counts())
        assertValidKDTree(tree)
    }
}
