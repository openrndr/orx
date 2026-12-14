import org.openrndr.extra.intervaltree.buildIntervalTree
import kotlin.random.Random
import kotlin.system.exitProcess
import kotlin.time.Duration
import kotlin.time.DurationUnit
import kotlin.time.measureTime
import kotlin.time.measureTimedValue

/**
 * Compares the time of point queries in an interval tree with filtering the whole list,
 * printing the results to the console.
 */
fun main() {
    // skip this demo on CI
    if (System.getProperty("takeScreenshot") == "true") {
        exitProcess(0)
    }

    class Item(val start: Double, val end: Double)

    val itemCount = 100_000
    val queryCount = 10_000
    val x = 0.05

    // -- intervals that start between 0.0 and 1.0 and end between 1.0 and 2.0
    val random = Random(0)
    val items = List(itemCount) { Item(random.nextDouble(), 1.0 + random.nextDouble()) }

    val (tree, buildTime) = measureTimedValue {
        buildIntervalTree(items) { Pair(it.start, it.end) }
    }

    val filterMatches = items.filter { it.start <= x && it.end > x }
    val treeMatches = tree.queryPoint(x)
    check(filterMatches.toSet() == treeMatches.toSet()) { "the tree and the filter found different items" }

    // -- run both once before measuring, so that the JIT compiler has optimized them
    repeat(queryCount / 10) {
        items.filter { it.start <= x && it.end > x }
        tree.queryPoint(x)
    }

    val filterTime = measureTime {
        repeat(queryCount) { items.filter { it.start <= x && it.end > x } }
    }
    val treeTime = measureTime {
        repeat(queryCount) { tree.queryPoint(x) }
    }

    fun Duration.ms() = toString(DurationUnit.MILLISECONDS, 1)
    fun Duration.perQuery() = (this / queryCount).toString(DurationUnit.MICROSECONDS, 1)

    val percentage = "%.1f".format(100.0 * treeMatches.size / itemCount)
    val speedup = "%.1f".format(filterTime / treeTime)

    println(
        """
        Interval tree benchmark
          $itemCount items, $queryCount queries at x = $x, each finding ${treeMatches.size} items ($percentage%)
          building the tree took ${buildTime.ms()}

          filtering the list: ${filterTime.ms()} in total, ${filterTime.perQuery()} per query
          querying the tree:  ${treeTime.ms()} in total, ${treeTime.perQuery()} per query

          the tree was $speedup times faster
        """.trimIndent()
    )
}
