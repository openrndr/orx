# orx-kdtree

Fast search of points closest to the queried point in a data set. 2D, 3D and 4D.

A [k-d tree](https://en.wikipedia.org/wiki/K-d_tree) splits the points by one coordinate
at a time, alternating between axes, so a query only visits the parts of the tree that can
hold a match. It answers three kinds of questions:

 - which point is nearest to a query point
 - which `k` points are nearest to a query point, ordered from nearest to farthest
 - which points lie within a radius of a query point

Trees can be built directly from lists of `Vector2`, `Vector3` and `Vector4`, or from any
other type with a mapper function. On the JVM the tree is built concurrently.

## Usage

```kotlin
val tree = points.kdTree()

val nearest = tree.findNearest(query)                    // Vector2?
val kNearest = tree.findKNearest(query, k = 7)           // List<Vector2>
val inRange = tree.findAllInRadius(query, radius = 50.0) // List<Vector2>
```

### Getting the indices of the points found

Build the tree from `points.withIndex()` and the queries return `IndexedValue`s,
which carry both the position of each point found and its index in the original list.
Use the index to look up data kept alongside the points, such as colors or velocities.

```kotlin
val tree = points.withIndex().kdTree()

val nearestIndex = tree.findNearest(query)?.index
val kNearestIndices = tree.findKNearest(query, k = 7).map { it.index }
val inRangeIndices = tree.findAllInRadius(query, radius = 50.0).map { it.index }
```

Points at the same position keep their own indices.

### Neighbours of a point in the set

By default, a query leaves the query point itself out of the results, so passing one of
the points in the tree finds its neighbours rather than the point itself:

```kotlin
val tree = points.kdTree()
val neighbours = tree.findKNearest(points[0], k = 3) // does not contain points[0]
```

Pass `includeQuery = true` to keep it. Queries on an indexed tree never leave a point out:
querying with one of the points in the set returns that point as well, which you can drop by its index.

### Other types of items

`buildKDTree` builds a tree of any type, given the number of dimensions and a mapper
function that returns the coordinate of an item along a dimension. The mappers
`vector2Mapper`, `vector3Mapper`, `vector4Mapper` and `intVector2Mapper` cover the
common vector types:

```kotlin
class Particle(val position: Vector2, var color: ColorRGBa)

// buildKDTree reorders the list it receives, pass a copy
val tree = buildKDTree(particles.toMutableList(), 2) { particle, dimension ->
    vector2Mapper(particle.position, dimension)
}

val neighbours = tree.findAllInRadius(particles[0], radius = 20.0)
```

Distances are Euclidean, measured over the coordinates the mapper returns. Queries take an
item of the same type as the tree, so to query an arbitrary position, wrap it in an item
of that type.

### Changing the tree

`insert(item)` adds an item to an existing tree and returns the node that holds it.
`remove(node)` takes that node out again, so keep the nodes returned by `insert` for the
items you plan to remove. `findAllNodes(tree)` lists every node of a tree, which can be used
to look up the node of an item.

Inserting does not rebalance the tree, so queries get slower as many items are added.
When most of the points change, for example points that move every frame, building a new
tree is usually faster than updating the existing one.

## Related

[orx-quadtree](https://github.com/openrndr/orx/tree/master/orx-quadtree) and
[orx-hash-grid](https://github.com/openrndr/orx/tree/master/orx-hash-grid) also index 2D points.
[orx-bvh](https://github.com/openrndr/orx/tree/master/orx-bvh) indexes objects that have a size,
such as circles or shapes, and finds which of them overlap.

<!-- __demos__ -->
## Demos
### DemoIndexedKNearestNeighbour01

Demonstrates a KD-tree that returns the indices of the points it finds, not only their positions.

Building the tree from `points.withIndex()` makes every query return `IndexedValue`s, which carry
both the position of a point and its index in the original list. The index is used to update data
kept in a parallel array: each of the 7 points nearest to the cursor is heated up, and its heat slowly
fades afterward, leaving a trail behind the cursor. The index of each nearest point is written next to it.

![DemoIndexedKNearestNeighbour01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-kdtree/images/DemoIndexedKNearestNeighbour01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoIndexedKNearestNeighbour01.kt)

### DemoKNearestNeighbour01

This demo initializes an interactive graphical application where 1000 randomly distributed points
are displayed on a 2D canvas. A KD-tree structure is used for spatial querying of the points, enabling
efficient nearest-neighbor searches based on the user's cursor position. The closest 7 points to the
cursor are highlighted with circles and lines connecting them to the cursor.

Key features:
- Generates 1000 random 2D points within the canvas.
- Builds a KD-tree from the list of points for optimized spatial querying.
- Visualizes the points and highlights the 7 nearest neighbors to the user's cursor position dynamically.
- Highlights include red-colored circles around the nearest points and red lines connecting them to the cursor.

![DemoKNearestNeighbour01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-kdtree/images/DemoKNearestNeighbour01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoKNearestNeighbour01.kt)

### DemoNearestNeighbour01

Initializes an interactive graphical application that displays 1000 randomly distributed 2D points.
The points are organized into a KD-tree for efficient spatial querying.

Key functionality:
- Displays the points as small circles on the canvas.
- Dynamically highlights the nearest point to the cursor's position by drawing a larger circle around it.

Highlights:
- KD-tree structure enables efficient nearest-neighbor searches.
- The nearest point to the cursor is determined and visually emphasized in real-time as the cursor moves.

![DemoNearestNeighbour01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-kdtree/images/DemoNearestNeighbour01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoNearestNeighbour01.kt)

### DemoRangeQuery01

Initializes an interactive graphical application that demonstrates spatial querying with KD-trees.
A canvas is populated with 1000 randomly distributed 2D points, and a KD-tree is used for efficient
spatial operations. The program dynamically highlights points within a specified radius from the
user's cursor position.

Key features:
- Generates and displays 1000 random 2D points within the canvas.
- Builds a KD-tree structure for optimized querying of spatial data.
- Dynamically highlights points within a specified radius (50.0) from the cursor position.
- Visualizes the current query radius around the cursor as an outline circle.
- Uses different fill and stroke styles to distinguish highlighted points and query visuals.

![DemoRangeQuery01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-kdtree/images/DemoRangeQuery01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoRangeQuery01.kt)
