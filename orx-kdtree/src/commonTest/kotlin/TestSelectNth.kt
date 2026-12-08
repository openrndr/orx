import org.openrndr.extra.kdtree.selectNth
import org.openrndr.math.Vector2
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TestSelectNth {
    private val random = Random(0)

    /** asserts that selecting each position of [values] gives the value a full sort would put there */
    private fun assertSelectsEveryPosition(values: List<Double>) {
        val sorted = values.sorted()
        for (n in values.indices) {
            val items = values.toMutableList()
            val selected = selectNth(items, n) { it }
            assertEquals(sorted[n], selected)
            assertEquals(selected, items[n], "the selected value is not at position $n")
            assertEquals(sorted, items.sorted(), "the list is not a reordering of the original")
            assertTrue(items.subList(0, n).all { it <= selected }, "a larger value comes before position $n")
            assertTrue(items.subList(n + 1, items.size).all { it >= selected }, "a smaller value comes after position $n")
        }
    }

    @Test
    fun `the nth smallest of distinct values is selected`() {
        assertSelectsEveryPosition(List(101) { random.nextDouble() })
    }

    @Test
    fun `the nth smallest of values with many duplicates is selected`() {
        assertSelectsEveryPosition(List(101) { random.nextInt(5).toDouble() })
    }

    @Test
    fun `the nth smallest of sorted and reverse sorted values is selected`() {
        assertSelectsEveryPosition(List(50) { it.toDouble() })
        assertSelectsEveryPosition(List(50) { -it.toDouble() })
    }

    @Test
    fun `a list of one or two values is handled`() {
        assertSelectsEveryPosition(listOf(1.0))
        assertSelectsEveryPosition(listOf(2.0, 1.0))
        assertSelectsEveryPosition(listOf(1.0, 1.0))
    }

    @Test
    fun `items are ordered by the value the mapper gives them`() {
        val items = MutableList(51) { Vector2(random.nextDouble(), random.nextDouble()) }
        val byY = items.sortedBy { it.y }
        assertEquals(byY[25], selectNth(items, 25) { it.y })
    }
}
