# orx-triangulation

**Delaunay** triangulation and **Voronoi** diagrams.

A Delaunay triangulation connects a set of points into triangles such that no point lies inside the
circle through the corners of any triangle. This avoids long, thin triangles where possible, which
makes it a good way to turn points into a mesh. The Voronoi diagram of the same points divides the
plane into one cell per point, holding everything closer to that point than to any other. The two
are each other's dual: the triangulation connects the points whose Voronoi cells touch.

`orx-triangulation` also computes **constrained** Delaunay triangulations of shapes, which keep the
shape's edges and leave out the triangles outside it and in its holes.

The functionality comes from ports of the following libraries:

* [delaunator](https://github.com/ricardomatias/delaunator) (external)
* [d3-delaunay](https://github.com/d3/d3-delaunay) (the port is included in this package)
* [TRIPACK](https://people.math.sc.edu/Burkardt/f_src/tripack/tripack.html), for constrained triangulations (the port is included in this package)

## Usage

### Delaunay triangulation

The entry point is the `DelaunayTriangulation` class:

```kotlin
val points: List<Vector2>
val delaunay = DelaunayTriangulation(points)

// or

val delaunay = points.delaunayTriangulation()
```

This is how you retrieve the triangulation results:

```kotlin
val triangles: List<Triangle> = delaunay.triangles()
val halfedges: List<ShapeContour> = delaunay.halfedges()
val hull: ShapeContour = delaunay.hull()
```

* `triangles()` returns the triangles, wound clockwise like other OPENRNDR shapes. Draw them with
  `drawer.contours(triangles.map { it.contour })`.
* `halfedges()` returns the edges between the triangles, each once, as single-segment contours. The
  edges of the convex hull are not included.
* `hull()` returns the convex hull of the points, the outline of the triangulation.

`triangleIndices()` returns the same triangles as triples of indices into `points`, which is handy
for building a mesh or looking up data stored per point. `triangles()` accepts a predicate on these
indices to keep only some triangles:

```kotlin
// leave out the triangles between the boundary points, which all come after the interior points
val triangles = delaunay.triangles { a, b, c -> a < interiorCount || b < interiorCount || c < interiorCount }
```

A triangulation also answers questions about its points: `neighbors(i)` returns the indices of the
points connected to point `i` by an edge, `neighborPoints(i)` their positions, and `nearest(query)`
the index of the point closest to `query`, with `nearestPoint(query)` returning the point itself.

To triangulate the inside of a shape with unconstrained Delaunay, combine points scattered inside
it with points along its outline:

```kotlin
val circle = Circle(Vector2(400.0), 250.0)
val points = circle.shape.scatter(30.0) + circle.contour.equidistantPositions(40)
val triangles = points.delaunayTriangulation().triangles()
```

This only works well for convex shapes, because the triangulation always fills the convex hull of
the points. For other shapes, use a constrained triangulation, described below.

### Voronoi diagram

The bounds specify where the Voronoi diagram will be clipped. The cells of the outermost points are
open towards the outside, so this rectangle closes them.

```kotlin
val bounds: Rectangle

val delaunay = points.delaunayTriangulation()
val voronoi = delaunay.voronoiDiagram(bounds)
// or
val voronoi = points.voronoiDiagram(bounds)
```

Without `bounds`, the diagram is clipped to the bounding rectangle of the points themselves, which cuts
the outer cells off at the outermost points.

See [To Infinity and Back Again](https://observablehq.com/@mbostock/to-infinity-and-back-again) for an interactive explanation of Voronoi cell clipping.

This is how you retrieve the results:

```kotlin
val cells: List<ShapeContour> = voronoi.cellPolygons()   // one per point, in the order of the points
val cell: ShapeContour = voronoi.cellPolygon(i)          // the cell of point i
val neighbors: Sequence<Int> = voronoi.neighbors(i)      // the cells that share an edge with cell i
val circumcenters: List<Vector2> = voronoi.circumcenters // the corners of the cells, one per triangle
```

`cellArea(i)` and `cellCentroid(i)` measure a cell, and `cellCentroids()` returns the centroids of all
cells. Moving every point to the centroid of its cell, and repeating, spreads the points out evenly
(Lloyd relaxation):

```kotlin
var points = drawer.bounds.scatter(20.0)
repeat(10) {
    points = points.voronoiDiagram(drawer.bounds).cellCentroids()
}
```

`internalEdges()` returns the edges of the diagram that do not touch its bounds, as a list of vertices
and a list of index pairs into it:

```kotlin
val (vertices, edges) = voronoi.internalEdges()
drawer.lineSegments(edges.map { (a, b) -> LineSegment(vertices[a], vertices[b]) })
```

### Constrained Delaunay triangulation

`constrainedDelaunayTriangulation` triangulates a `Shape`. Every edge of its contours becomes an edge
of the triangulation, and only the triangles inside the shape are kept, so the result also works for
concave shapes and shapes with holes:

```kotlin
val outline = ShapeContour.fromPoints(starPoints, closed = true)
val hole = Rectangle(260.0, 260.0, 60.0, 60.0).contour.reversed
val shape = Shape(listOf(outline, hole))

val cdt = shape.constrainedDelaunayTriangulation()
drawer.contours(cdt.triangles().map { it.contour })
```

* The contours must consist of straight segments only. Convert curves first, for example with
  `contour.sampleLinear(4.0)`; otherwise the constructor throws an `IllegalArgumentException`.
* A hole must be wound in the opposite direction to the outline around it, as with `.reversed` above.
  Shapes produced by boolean operations such as `difference` already are. A hole with the same
  winding is filled in.
* The triangulation only has vertices on the contours. To get more, smaller triangles, pass extra
  points that lie inside the shape:

  ```kotlin
  val cdt = shape.constrainedDelaunayTriangulation(interiorPoints = shape.scatter(20.0))
  ```

  In `cdt.points`, the interior points come first, followed by the vertices of the contours.

A constrained triangulation has the same functions as an unconstrained one, apart from `halfedges()`
and `hull()`. Its Voronoi diagram is clipped to the shape as well, and its `internalEdges()` are the
ones that lie inside the shape. For a finely sampled outline, these edges approximate the shape's
skeleton, the line that runs through its middle:

```kotlin
val shape = hobbyCurve(points, closed = true).sampleLinear(4.0).shape
val (vertices, edges) = shape.constrainedDelaunayTriangulation().voronoiDiagram().internalEdges()
```

### Evenly spread points in a shape

`smoothScatter` scatters points inside a shape and then relaxes them a number of times as described
above, while points along the outline keep them from drifting out. The result is more evenly spread
than plain `scatter`:

```kotlin
val points = Circle(drawer.bounds.center, 300.0).shape.smoothScatter(20.0, iterations = 10)
```

`placementRadius` is the approximate distance between the points, `distanceToEdge` how far the
initial points stay from the outline, and `smoothing` how much of its old position each point keeps
per iteration. `smoothScatterSeq` returns a sequence that yields the points after every iteration,
to watch the relaxation happen.

### Lower-level access

`DelaunayTriangulation.delaunay` is the underlying `Delaunay` object, a port of d3-delaunay's class
with the same flat arrays (`triangles`, `halfedges`, `hull`), for code that follows d3's examples.

### Things to keep in mind

* Duplicate points are left out of the triangulation, and their Voronoi cells are empty contours.
  Check `cell.segments.isEmpty()` before drawing or measuring a cell.
* Fewer than three points, or points that all lie on one line, give triangles with zero area and
  a warning on the console.
* Points must be finite: `NaN` or infinite coordinates throw an `IllegalArgumentException`.

### Authors

Ricardo Matias / [@ricardomatias](https://github.com/ricardomatias)
Edwin Jakobs / [@edwinRNDR](https://github.com/edwinRNDR)
<!-- __demos__ -->
## Demos
### DemoConstrainedDelaunay01

Visualizes a constrained Delaunay triangulation (left) and its dual constrained Voronoi
diagram (right) of a non-convex (star-shaped) outer contour with two rectangular holes,
to confirm neither triangles nor Voronoi cells leak outside the shape or into the holes.

![DemoConstrainedDelaunay01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-triangulation/images/DemoConstrainedDelaunay01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoConstrainedDelaunay01.kt)

### DemoConstrainedDelaunay02

Demonstrates
[Shape.constrainedDelaunayTriangulation](https://orx.openrndr.org/orx-triangulation/org.openrndr.extra.triangulation/constrained-delaunay-triangulation.html).

The program first creates a list of scattered points sorted via `hilbertOrder`, then connects those points using
a Hobby curve. By sorting the points this way, the resulting curve does not cross itself.

Next, it calculates a constrained Delaunay triangulation of the curve's shape and a Voronoi diagram for it.

The program then draws the hobby curve, the Voronoi cells, and the internal Voronoi edges in RED, revealing the
inner contours of the blob.

![DemoConstrainedDelaunay02Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-triangulation/images/DemoConstrainedDelaunay02Kt.webp)

[source code](src/jvmDemo/kotlin/DemoConstrainedDelaunay02.kt)

### DemoDelaunay01

This demo shows how to use Delaunay triangulation to convert a Shape into a list of triangular ShapeContours.

The program starts by creating a Circle, then creates two sets of points:
- Points generated within the circle using a scatter algorithm that
maintains specific spacing and avoids clustering.
- Points sampled along the contour of the circle.

The `delaunayTriangulation()` method is called on the combined point set.
Next, it queries the resulting triangles and converts them into ShapeContour
instances.

Finally, it renders the triangles assigning unique fill and stroke colors
based on the triangle's index.

This method demonstrates concepts of computational geometry and procedural
rendering.

![DemoDelaunay01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-triangulation/images/DemoDelaunay01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoDelaunay01.kt)

### DemoDelaunay02

Demonstrates the `DelaunayTriangulation.halfedges()` method,
which returns the boundaries between the triangles in the set.

It also draws the result of the `hull()` method in green:
a ShapeContour of the convex hull containing
all the points in the set.

![DemoDelaunay02Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-triangulation/images/DemoDelaunay02Kt.webp)

[source code](src/jvmDemo/kotlin/DemoDelaunay02.kt)

### DemoVoronoi01

This program generates a Voronoi diagram within a defined circular area and visualizes it.

The program performs the following:
- Defines a circular area and a rectangular bounding frame within the canvas.
- Uses Poisson Disk Sampling to generate points within the circular area.
- Computes the Delaunay triangulation for the generated points, including equidistant points on the circle boundary.
- Derives the Voronoi diagram using the Delaunay triangulation and the bounding frame.
- Extracts the cell polygons of the Voronoi diagram.
- Renders the Voronoi cell polygons on the canvas, with a pink stroke on a black background.

![DemoVoronoi01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-triangulation/images/DemoVoronoi01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoVoronoi01.kt)

### DemoVoronoi02

A demo rendering four layers including a Voronoi diagram and a Delaunay triangulation,
producing a complex pattern.

A 8x8 grid of rectangles is produced, leaving a 50 pixel margin around the bounds of the window.
Those rectangles are mapped to circles, and each circle contour sampled in 6 locations.
This is the set of points used for the Delaunay triangulation.

Next, the four layers are rendered:

1. A white dot for each point in the set.
2. Pink contours for the Delaunay half edges.
3. Yellow contours with the Voronoi cells, clipped to the 50 pixel margin
4. Gray contours with the Delaunay triangles.

The structure is recalculated on every animation frame, making it easy
to animate some of the parameters.

![DemoVoronoi02Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-triangulation/images/DemoVoronoi02Kt.webp)

[source code](src/jvmDemo/kotlin/DemoVoronoi02.kt)

### DemoVoronoi03

A variation of DemoVoronoi02.kt, also rendering four layers including
a Voronoi diagram and a Delaunay triangulation,
producing a complex pattern.

A 3x6 grid of rectangles is produced, leaving a 100 pixel margin around the bounds of the window.
Those rectangles are mapped to circles, and each circle contour sampled in 16 locations.
This is the set of points used for the Delaunay triangulation.

Next, four layers are rendered:

1. A white dot for each point in the set.
2. Pink contours for the Delaunay half edges.
3. A Voronoi diagram with yellow contours with translucent fill.
4. Gray contours with the Delaunay triangles.

The structure is recalculated on every animation frame, making it easy
to animate some of the parameters. Try replacing the 0.0 rotation
of the circles by other values or even `seconds` and observe what happens.

![DemoVoronoi03Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-triangulation/images/DemoVoronoi03Kt.webp)

[source code](src/jvmDemo/kotlin/DemoVoronoi03.kt)
