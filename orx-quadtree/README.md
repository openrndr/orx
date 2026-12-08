# orx-quadtree

A [Quadtree](https://en.wikipedia.org/wiki/Quadtree) is a spatial
partitioning tree structure meant to provide fast spatial queries such as nearest points within a range.

The tree covers a fixed rectangle. Each node holds up to `maxObjects` items; when a node is
full it splits into four equal quadrants and hands its items down to them. A query only
visits the quadrants that overlap the area it searches.

Items can be of any type: the tree is given a mapper function that returns the 2D position
of each item. Unlike [orx-kdtree](https://github.com/openrndr/orx/tree/master/orx-kdtree),
which is built from a complete list, a quadtree is filled one item at a time and supports
removing items, which suits collections that change over time.

## Example

```kotlin
val box = Rectangle.fromCenter(Vector2(400.0), 750.0)

val quadTree = Quadtree<Vector2>(box) { it }

for (point in points) {
    quadTree.insert(point)
}

val nearestQuery = quadTree.nearest(points[4], 20.0)
```

## Usage

### Building the tree

```kotlin
class Particle(var position: Vector2, val color: ColorRGBa)

val quadTree = Quadtree<Particle>(drawer.bounds, maxObjects = 10) { it.position }
particles.forEach { quadTree.insert(it) }
```

 - `bounds` is the area the tree covers. It does not grow: `insert` returns `false` and
   ignores items whose position falls outside it.
 - `maxObjects` (default `10`) is how many items a node holds before it splits. Smaller
   values give a deeper tree, larger values more items to test per node.

### Querying

 - `nearest(item, radius)` searches around an item, leaving that same item out of the
   results, so passing an item from the tree finds its neighbours.
 - `nearestToPoint(point, radius)` searches around any position.

Both return a `QuadtreeQuery`, or `null` when no item lies within `radius`, or when the
query position is outside the bounds of the tree. A `QuadtreeQuery` holds:

 - `nearest`: the closest item
 - `neighbours`: all the items within `radius`, the nearest included, in no particular order
 - `quads`: the nodes of the tree that were searched, useful to visualize the query

```kotlin
quadTree.nearestToPoint(mouse.position, 50.0)?.let { query ->
    drawer.circle(query.nearest.position, 10.0)
    drawer.circles(query.neighbours.map { it.position }, 5.0)
}
```

### Changing the tree

 - `remove(item)` removes an item and returns `true` if it was found. Items are compared
   with `equals`. Nodes are not merged back after removal.
 - `clear()` removes all items and nodes.
 - `findNode(item)` returns the leaf node whose area contains the position of the item.

The tree places items by the position they had when they were inserted. When items move,
`clear()` the tree and insert them again, or remove each item before changing its position
and insert it again afterwards.

### Drawing the tree

`draw(drawer)` draws the outline of every node, and `batch(batchBuilder)` adds them to a
`RectangleBatchBuilder` for faster drawing. Both help to see how the tree divides the space.

### Concurrent access (JVM)

`ReadwriteQuadtree(quadTree)` wraps a tree with a read-write lock, so several threads can
query it at the same time while inserts, removals and clears wait for exclusive access.
Both classes implement the `IQuadtree` interface.

## Related

[orx-kdtree](https://github.com/openrndr/orx/tree/master/orx-kdtree) finds the k nearest
points to a query in 2D, 3D and 4D.
[orx-hash-grid](https://github.com/openrndr/orx/tree/master/orx-hash-grid) also indexes 2D points.
[orx-bvh](https://github.com/openrndr/orx/tree/master/orx-bvh) indexes objects that have a size,
such as circles or shapes, and finds which of them overlap.

## Author

Ricardo Matias / [@ricardomatias](https://github.com/ricardomatias)
<!-- __demos__ -->
## Demos
### DemoQuadTree01

Demonstrates how to create a `QuadTree` data structure,
how to add 2D points to it, and how to visualize all the quads
created for the current set of points.

The demo creates 1000 points using a Gaussian distribution, which
creates a higher density of points in the center of the window.

The `QuadTree` algorithm tries to keep the number of points
per quad balanced, which in this case leads to larger quads
near the edges of the window, and small quads at the center.

![DemoQuadTree01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-quadtree/images/DemoQuadTree01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoQuadTree01.kt)

### DemoQuadTree02

This demo shows how to query `QuadTree` points within a given radius
from a given point, using the `QuadTree.nearest()` method.

It also demonstrates how to iterate over the data returned by
`.nearest()`, including the `nearest` point, the `neighbours` points,
and the quads with borders within or touching the requested radius.


![DemoQuadTree02Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-quadtree/images/DemoQuadTree02Kt.webp)

[source code](src/jvmDemo/kotlin/DemoQuadTree02.kt)
