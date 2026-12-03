import kotlinx.coroutines.runBlocking
import org.openrndr.extra.bvh.BVHNode2D
import org.openrndr.extra.bvh.findIntersectingPairs
import org.openrndr.math.Vector2
import org.openrndr.shape.Rectangle
import kotlin.test.Test
import kotlin.test.assertEquals

class TestBVHNode2D {
    @Test
    fun `objects with equal centers build and query`() {
        val same = List(37) { Rectangle(Vector2.ZERO, 1.0, 1.0) }
        val tree = runBlocking { BVHNode2D.fromObjects(same) { it } }
        assertEquals(same.indices.toSet(), tree.queryPoint(Vector2(0.5, 0.5)).toSet())
        assertEquals(37 * 36 / 2, findIntersectingPairs(tree).size)

        // more than half at the median along the split axis
        val skewed = List(40) { Rectangle(Vector2(if (it < 5) -3.0 else 0.0, it * 0.1), 10.0, 0.05) }
        val skewedTree = runBlocking { BVHNode2D.fromObjects(skewed) { it } }
        assertEquals(skewed.indices.toSet(), skewedTree.queryRectangle(Rectangle(-5.0, -1.0, 20.0, 10.0)).toSet())
    }
}
