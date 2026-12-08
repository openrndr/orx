# orx-hash-grid

2D and 3D space partitioning for fast minimum-distance tests between points.

A hash grid divides space into square cells (cubes in 3D) and stores each point in the cell
it falls in. Only cells that hold points are kept, in a hash map, so the grid has no fixed
bounds and stays small for sparse data.

The grid is built around one question: is a position at least `radius` away from every point
already in the grid? That is what you need to place points that keep a minimum distance from
each other, as in Poisson disk sampling, to thin out a dense set of points, or to place
labels or objects without overlaps. The cells are sized so that this test only has to look at
a few cells around the query position.

## Usage

`orx-hash-grid` provides the classes `HashGrid` and `Cell`, in most cases only `HashGrid` is used.

Create a hash grid for a given radius. 
```kotlin
val grid = HashGrid(radius)
```

Check for a given query point if the grid is free, i.e. there is no point in the grid at
distance `radius` or less from the query point.

```kotlin
grid.isFree(query)
```

Add a point to the hash grid structure: 
```kotlin
grid.insert(point)
```

The usual pattern combines the two, inserting only the candidates that are far enough from
the points accepted so far:

```kotlin
val grid = HashGrid(20.0)
repeat(10_000) {
    val candidate = drawer.bounds.uniform()
    if (grid.isFree(candidate)) {
        grid.insert(candidate)
    }
}
```

`insert` does not check the distance itself, so a point can be inserted next to others when needed.

Iterate over all points in the hash grid. Each point comes as a `Pair` of its position and its owner
(see below):
```kotlin 
for ((point, owner) in grid.points()) {
    // do something with point
}
```

`grid.size` is the number of points in the grid, and `grid.random()` returns one of them at random.
It picks a random cell first, then a random point in it, so points in sparsely filled cells are
picked more often; it throws when the grid is empty.

### Owners

A point can be inserted with an owner, any object that identifies the group it belongs to:

```kotlin
grid.insert(point, owner = shape)
```

`isFree(query, ignoreOwners)` then leaves out the points of the owners in the set. This lets the
points of one group sit close to each other while keeping their distance to the points of
other groups, for example when spacing out the points of several curves:

```kotlin
grid.isFree(candidate, ignoreOwners = setOf(shape))
```

### Cells

`grid.cells()` returns the cells that hold points, and `grid.cell(query)` the cell a position
falls in, or `null` when that cell is empty. Each `Cell` has:

 - `x`, `y`: its integer coordinates in the grid
 - `bounds`: the area it covers
 - `contentBounds`: the bounding rectangle of the points it holds
 - `points()`: its points, as pairs of position and owner

The side of a cell, `grid.cellSize`, is `radius / sqrt(2.0)`, so a cell's diagonal equals `radius`:
any two points in the same cell are within `radius` of each other, and a grid filled through
`isFree` holds at most one point per cell.

Drawing the cells helps to see how the grid fills:

```kotlin
drawer.rectangles(grid.cells().map { it.bounds }.toList())
```

## Extensions to standard library

`orx-hash-grid` provides short-hand extension functions to `List<Vector2>`

<hr>

```kotlin
fun List<Vector2>.filter(radius: Double) : List<Vector2>
 ``` 

filters the points in the list such that only points with an inter-distance of `radius` remain.
Points are kept in list order: a point is dropped when it is too close to a point kept before it.
The returned list is not in the original order.

```kotlin
val points = (0 until 10_000).map { drawer.bounds.uniform() }
val filtered = points.filter(20.0)
```

<hr>

```kotlin 
fun List<Vector2>.hashGrid(radius: Double) : HashGrid
```
constructs a (mutable) `HashGrid` containing all points in the list.

```kotlin
val points = (0 until 10_000).map { drawer.bounds.uniform() }
val hashGrid = points.hashGrid(20.0)
```

<hr>

## 3D

`HashGrid3D` and `Cell3D` work the same way for `Vector3` points, with cube cells of side
`radius / sqrt(3.0)` and `Box` bounds. The extensions `List<Vector3>.filter(radius)` and
`List<Vector3>.hashGrid(radius)` are available as well.

```kotlin
val points = (0 until 10_000).map { Vector3.uniform(-100.0, 100.0) }
val filtered = points.filter(10.0)
```

## Limitations

 - The radius is fixed when the grid is created; all points keep the same minimum distance.
 - Points cannot be removed. Build a new grid when the points change.
 - There are no nearest-neighbour or range queries. For those use
   [orx-kdtree](https://github.com/openrndr/orx/tree/master/orx-kdtree) or
   [orx-quadtree](https://github.com/openrndr/orx/tree/master/orx-quadtree).

## References

 * `orx-noise` uses `HashGrid` to generate Poisson distributed points. [Link](https://github.com/openrndr/orx/blob/master/orx-noise/src/commonMain/kotlin/PoissonDisk.kt)
 * [orx-bvh](https://github.com/openrndr/orx/tree/master/orx-bvh) finds overlaps between objects that have a size, such as circles or shapes.

<!-- __demos__ -->
## Demos
### DemoFilter01


The program performs the following steps:
- Generates 10,000 random points uniformly distributed within the drawable bounds.
- Filters the generated points to enforce a minimum distance of 20.0 units between them.
- Visualizes the filtered points as circles with a radius of 10.0 units on the canvas.

The `filter` method is provided by `orx-hash-grid`.

![DemoFilter01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-hash-grid/images/DemoFilter01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoFilter01.kt)

### DemoFilter3D01

Demonstrates how to use a 3D hash-grid `filter` operation to remove points from a random 3D point-collection
that are too close to each other. The resulting points are displayed as small spheres.

The program performs the following key steps:
- Generates 10,000 random 3D points located between a minimum and maximum radius.
- Filters the points to ensure a minimum distance between any two points using a spatial hash grid.
- Creates a small sphere mesh that will be instanced for each filtered point.
- Sets up an orbital camera to allow viewing the 3D scene interactively.
- Renders the filtered points by translating the sphere mesh to each point's position and applying a shader that modifies the fragment color based on the view normal.

![DemoFilter3D01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-hash-grid/images/DemoFilter3D01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoFilter3D01.kt)

### DemoHashGrid01

This demo creates a `HashGrid` to manage points in a 2D space.
Notice the desired cell size in the HashGrid constructor.

On every animation frame, it attempts to insert 100 random points into the HashGrid.
When a HashGrid cell is free, a point is inserted.

The visual output includes:
- Rectangles representing the bounds of the occupied cells in the grid.
- Circles representing the generated random points.

![DemoHashGrid01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-hash-grid/images/DemoHashGrid01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoHashGrid01.kt)
