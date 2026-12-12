package org.openrndr.extra.intervaltree

/**
 * A node of an interval tree, built by [buildIntervalTree].
 *
 * Intervals contain their start but not their end: an interval from `start` to `end` contains `x`
 * when `start <= x < end`.
 */
class IntervalNode<T>(val center: Double) {
    val overlapBegin = mutableListOf<Pair<Double, T>>()
    val overlapEnd = mutableListOf<Pair<Double, T>>()

    var left: IntervalNode<T>? = null
    var right: IntervalNode<T>? = null

    /**
     * Returns the items whose interval contains [x], in no particular order.
     */
    fun queryPoint(x: Double): MutableList<T> {
        val results = mutableListOf<T>()
        queryPoint(x, results)
        return results
    }

    private fun queryPoint(x: Double, results: MutableList<T>) {
        if (x < center) {
            for ((start, item) in overlapBegin) {
                if (start <= x) {
                    results.add(item)
                } else {
                    break
                }
            }
            left?.queryPoint(x, results)
        } else if (x > center) {
            for ((end, item) in overlapEnd) {
                if (end > x) {
                    results.add(item)
                } else {
                    break
                }
            }
            right?.queryPoint(x, results)
        } else if (x == center) {
            results.addAll(overlapBegin.map { it.second })
        }
    }
}

/**
 * Builds an interval tree of [items].
 *
 * @param intervalFunction returns the start and end of an item's interval. Items with an empty
 * interval, where `start >= end` or either value is NaN, contain no values and are left out.
 */
fun <T : Any> buildIntervalTree(items: List<T>, intervalFunction: (T) -> Pair<Double, Double>): IntervalNode<T> {
    val intervals = items.mapNotNull { item ->
        val interval = intervalFunction(item)
        if (interval.first < interval.second) Pair(item, interval) else null
    }
    return buildIntervalNode(intervals)
}

private fun <T : Any> buildIntervalNode(intervals: List<Pair<T, Pair<Double, Double>>>): IntervalNode<T> {
    if (intervals.isEmpty()) {
        return IntervalNode(0.0)
    }

    // the average of the midpoints keeps the tree balanced for most data
    var center = intervals.sumOf { (_, interval) -> (interval.first + interval.second) / 2.0 } / intervals.size

    // The average can fail to split the intervals: with infinite bounds it becomes ±Infinity or NaN,
    // and with very short intervals rounding can push it just outside every interval. Then every
    // interval would go to the same child and the recursion would never end. Any interval's start
    // always works as a center, because that interval contains its own start; the median start also
    // keeps the tree balanced.
    val splits = center.isFinite() &&
            !intervals.all { (_, interval) -> interval.second <= center } &&
            !intervals.all { (_, interval) -> interval.first > center }
    if (!splits) {
        center = intervals.map { (_, interval) -> interval.first }.sorted()[intervals.size / 2]
    }

    val node = IntervalNode<T>(center)
    val leftIntervals = mutableListOf<Pair<T, Pair<Double, Double>>>()
    val rightIntervals = mutableListOf<Pair<T, Pair<Double, Double>>>()
    for (entry in intervals) {
        val (item, interval) = entry
        if (interval.first <= center && interval.second > center) {
            node.overlapBegin.add(Pair(interval.first, item))
            node.overlapEnd.add(Pair(interval.second, item))
        } else if (interval.second <= center) {
            leftIntervals.add(entry)
        } else {
            rightIntervals.add(entry)
        }
    }
    node.overlapBegin.sortBy { it.first }
    node.overlapEnd.sortByDescending { it.first }

    if (leftIntervals.isNotEmpty()) {
        node.left = buildIntervalNode(leftIntervals)
    }
    if (rightIntervals.isNotEmpty()) {
        node.right = buildIntervalNode(rightIntervals)
    }
    return node
}
