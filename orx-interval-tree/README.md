# orx-interval-tree

Query a data set containing time segments (with start and end time)
to get all entries containing a specific time value. Useful when creating a timeline.

For more information on interval trees read the [wikipedia page](https://en.wikipedia.org/wiki/Interval_tree).

An interval tree sorts intervals around center values, so that a query only visits the intervals
near the queried value instead of testing every item. With 100,000 items, a query that finds 5% of
them is about 15 times faster than filtering the whole list, and the fewer items a query finds,
the larger the difference. [DemoBenchmark01](src/demo/kotlin/DemoBenchmark01.kt) measures this
and prints the results to the console. Use it to find which clips, events or
animations are active at the current time, or which ranges of any other one-dimensional value
contain a given value.

## Usage

`buildIntervalTree` takes a list of items of any type and a function that returns the start and
end of an item's interval:

```kotlin
// -- the item class we want to search for
class Item(val start: Double, val end: Double)

// -- the items we want to search in
val items = List(100000) { Item(Math.random(), 1.0 + Math.random()) }

// -- build the interval tree, note how buildIntervalTree accepts a function that returns the start and end of the interval.
val tree = buildIntervalTree(items) {
    Pair(it.start, it.end)
}

// -- search for all items that intersect 0.05
val results = tree.queryPoint(0.05)
```

`queryPoint(x)` returns a new list with the items whose interval contains `x`, in no particular order.

### Intervals include their start, not their end

An interval from `start` to `end` contains `x` when `start <= x < end`. Intervals that follow
each other, like `[0.0, 1.0)` and `[1.0, 2.0)`, never both contain the same value: at
exactly `1.0` only the second one is found.

Intervals with `start >= end`, or with a `NaN` start or end, contain no values. `buildIntervalTree`
leaves them out, so they are never found. Infinite starts and ends are fine: an item from `0.0` to
`Double.POSITIVE_INFINITY` is found at every value from `0.0` on.

### A timeline

The tree is built once and does not change: build it again when items are added, removed or
moved. Querying it every frame is cheap, which suits a timeline of clips that are active at
the current time:

```kotlin
class Clip(val start: Double, val end: Double, val color: ColorRGBa)

fun main() = application {
    program {
        val clips = List(1000) {
            val start = Random.nextDouble(0.0, 60.0)
            Clip(start, start + Random.nextDouble(0.5, 5.0), rgb(Random.nextDouble(), 0.5, 0.8))
        }
        val tree = buildIntervalTree(clips) { it.start to it.end }

        extend {
            val active = tree.queryPoint(seconds % 60.0)
            for ((i, clip) in active.withIndex()) {
                drawer.fill = clip.color
                drawer.rectangle(10.0, 10.0 + i * 12.0, (seconds % 60.0 - clip.start) * 50.0, 10.0)
            }
        }
    }
}
```
