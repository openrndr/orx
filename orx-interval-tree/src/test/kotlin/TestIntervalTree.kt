import org.openrndr.extra.intervaltree.buildIntervalTree
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TestIntervalTree {
    private data class Item(val start: Double, val end: Double)

    private fun build(vararg items: Item) = buildIntervalTree(items.toList()) { it.start to it.end }

    private fun bruteForce(items: List<Item>, x: Double) = items.filter { it.start <= x && x < it.end }.toSet()

    @Test
    fun `intervals contain their start but not their end`() {
        val a = Item(0.0, 1.0)
        val b = Item(1.0, 2.0)
        val c = Item(0.5, 3.0)
        val tree = build(a, b, c)
        assertEquals(setOf(a), tree.queryPoint(0.0).toSet())
        assertEquals(setOf(a, c), tree.queryPoint(0.5).toSet())
        assertEquals(setOf(b, c), tree.queryPoint(1.0).toSet())
        assertEquals(setOf(c), tree.queryPoint(2.0).toSet())
        assertEquals(emptySet(), tree.queryPoint(3.0).toSet())
        assertEquals(emptySet(), tree.queryPoint(-1.0).toSet())
    }

    @Test
    fun `queries match a brute force filter`() {
        val random = Random(0)
        val items = List(2000) {
            val start = random.nextDouble(-10.0, 10.0)
            Item(start, start + random.nextDouble(0.01, 5.0))
        }
        val tree = buildIntervalTree(items) { it.start to it.end }
        repeat(500) {
            val x = random.nextDouble(-12.0, 17.0)
            assertEquals(bruteForce(items, x), tree.queryPoint(x).toSet(), "query at $x")
        }
        // -- at the interval ends themselves
        for (item in items.take(200)) {
            for (x in listOf(item.start, item.end)) {
                assertEquals(bruteForce(items, x), tree.queryPoint(x).toSet(), "query at $x")
            }
        }
    }

    @Test
    fun `each matching item is returned once`() {
        val items = List(100) { Item(0.0, 1.0 + it) }
        val tree = buildIntervalTree(items) { it.start to it.end }
        assertEquals(100, tree.queryPoint(0.5).size)
    }

    @Test
    fun `empty list gives an empty tree`() {
        assertTrue(build().queryPoint(0.0).isEmpty())
    }

    @Test
    fun `zero-length, reversed and NaN intervals are left out`() {
        val valid = Item(0.0, 2.0)
        val tree = build(
            Item(1.0, 1.0), Item(1.0, 1.0), Item(1.0, 1.0),
            Item(1.5, 0.5),
            Item(Double.NaN, 1.0), Item(0.0, Double.NaN),
            valid
        )
        assertEquals(listOf(valid), tree.queryPoint(1.0))
    }

    @Test
    fun `only zero-length intervals give an empty tree`() {
        val tree = build(Item(1.0, 1.0), Item(1.0, 1.0))
        assertTrue(tree.queryPoint(1.0).isEmpty())
    }

    @Test
    fun `identical intervals`() {
        val items = List(1000) { Item(2.0, 3.0) }
        val tree = buildIntervalTree(items) { it.start to it.end }
        assertEquals(1000, tree.queryPoint(2.5).size)
        assertEquals(0, tree.queryPoint(3.0).size)
    }

    @Test
    fun `intervals a single ulp long`() {
        val start = 1.0
        val end = Math.nextUp(start)
        val items = List(10) { Item(start, end) } + Item(5.0, 6.0)
        val tree = buildIntervalTree(items) { it.start to it.end }
        assertEquals(10, tree.queryPoint(start).size)
        assertEquals(0, tree.queryPoint(end).size)
    }

    @Test
    fun `infinite intervals`() {
        val always = Item(Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY)
        val fromZero = Item(0.0, Double.POSITIVE_INFINITY)
        val untilZero = Item(Double.NEGATIVE_INFINITY, 0.0)
        val finite = Item(1.0, 2.0)
        val items = listOf(always, fromZero, untilZero, finite)
        val tree = buildIntervalTree(items) { it.start to it.end }
        for (x in listOf(-1e300, -1.0, 0.0, 1.5, 2.0, 1e300)) {
            assertEquals(bruteForce(items, x), tree.queryPoint(x).toSet(), "query at $x")
        }
    }

    @Test
    fun `only infinite intervals`() {
        val items = List(5) { Item(0.0, Double.POSITIVE_INFINITY) }
        val tree = buildIntervalTree(items) { it.start to it.end }
        assertEquals(5, tree.queryPoint(10.0).size)
        assertEquals(0, tree.queryPoint(-10.0).size)
    }
}
