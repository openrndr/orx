# orx-marching-squares

Extract contours from mathematical functions.

The function takes a point and returns a number: negative inside the shape, positive or zero
outside. Marching squares samples it on a grid and traces the lines where it changes sign. Any
shape that can be written as such a function becomes a list of `ShapeContour`s: signed distance
functions, metaballs, lines of equal height in noise, or areas of equal brightness in an image.

## Usage

### findContours

`findContours` samples the function over an area, on a grid with square cells of `cellSize`:

```kotlin
fun f(v: Vector2) = v.distanceTo(drawer.bounds.center) - 200.0
val contours = findContours(::f, drawer.bounds, 16.0)
drawer.contours(contours)
```

Here `f` is negative within 200 units of the center, so the contour is a circle.

The contours are closed. Parts of a shape that extend past the area are closed along its edge.
Each contour is wound by how deeply it is nested: outlines are clockwise and holes
counter-clockwise, as OPENRNDR expects. `Shape(contours)` is therefore the region where the function
is negative, holes included, ready to be filled or used in boolean operations:

```kotlin
drawer.fill = ColorRGBa.PINK
drawer.shape(Shape(contours))
```

### Lines of equal value

To trace the places where a function equals some other value than zero, subtract that value. Functions that
repeatedly cross zero produce nested contours. Wrapping a distance in a cosine gives concentric rings:

```kotlin
fun f(v: Vector2) = cos((v.distanceTo(drawer.bounds.center) / 100.0) * 2 * PI)
val contours = findContours(::f, drawer.bounds.offsetEdges(32.0), 16.0)
drawer.contours(contours)
```

The same works for noise, giving lines of equal height like on a map, or for the pixels of an image.
For an image, download its shadow once and read from it, returning a value for points outside
the image as well:

```kotlin
val image = loadImage("data/images/photo.png")
image.shadow.download()
val threshold = 0.5

fun f(v: Vector2): Double {
    val x = v.x.toInt()
    val y = v.y.toInt()
    val luminance = if (x in 0 until image.width && y in 0 until image.height) image.shadow[x, y].luminance else 0.0
    return threshold - luminance   // negative where the image is brighter than threshold
}
```

### Resolution and cost

The function is called once for every corner of the grid, so halving `cellSize` makes four times as
many calls. Small cells follow the shape closely and cost more; large cells are cheap but cut
corners and miss details smaller than a cell. Calling `findContours` every frame with a function of
`seconds` animates the contours, as long as the grid stays coarse enough.

Pick a `cellSize` that divides the width and height of the area: the grid only covers whole cells,
and a remaining strip along the right or bottom edge is left out.

Where a contour crosses a cell, its position is interpolated between the values at the corners.
With `useInterpolation = false` it is placed halfway instead, which gives a stepped look.

### Adaptive contours

`findContoursAdaptive` and `findContoursAdaptiveMarchingSquares` work on a quadtree instead of a
uniform grid. The quadtree is subdivided only where the boundary passes, down to `maxDepth`; areas
that are completely inside or outside the shape collapse into single cells.

```kotlin
val contours = findContoursAdaptive(::f, drawer.bounds, 7)
```

Instead of a cell size they take `maxDepth`: the longer side of the area is split into `2^maxDepth`
cells, so a depth of 6 on a 720 × 720 area gives cells of about 11 units. The cells are always square.

`findContoursAdaptive` uses dual contouring, as described in
[Matt Keeter's article on 2D contouring](https://www.mattkeeter.com/projects/contours/). It places
contour points on sharp features: on a rotated square, its corner lands within a hundredth of a unit
of the real corner, where the grid-based methods miss it by several units. It is also the slowest of
the three. `findContoursAdaptiveMarchingSquares` runs plain marching squares in each quadtree cell, so
corners come out bevelled, like with `findContours`.

The quadtree still evaluates the function at every corner of the finest grid, so neither method
makes fewer calls than `findContours` with the same cell size, and the contours have about as many points.

### Quadtrees

The quadtree behind the adaptive methods is available on its own. `QuadTree.buildQuadTree` builds it,
and `findDualGraph` turns it into a mesh: one point at the center of each cell, and polygons that
connect the points of neighbouring cells:

```kotlin
val tree = QuadTree.buildQuadTree(::f, area, 7)
val (points, polygons) = tree.findDualGraph()

for (polygon in polygons) {
    drawer.contour(ShapeContour.fromPoints(polygon.map { points[it] }, closed = true))
}
```

Each `QuadTree` node has a `cell` and either four `children` (lower-left, lower-right, upper-left,
upper-right) or none. A node without children is `isFull` (inside the shape), `isEmpty` (outside) or
`isLeaf` (crossed by the boundary).

### Things to keep in mind

* Values of exactly zero count as outside, and the area's border is treated as zero.
* `findContours` with interpolation currently fails when the function returns exactly 0 at grid
  points, as a function returning -1 inside and 0 outside does: it throws an exception. Return a
  positive value outside, such as 1, or use `findContoursAdaptive`.

<!-- __demos__ -->
## Demos
### DemoCollapse01

Demonstrates how, given a user-defined SDF
function that takes a [Vector2] as input and outputs a signed Double,
[QuadTree.buildQuadTree](https://orx.openrndr.org/orx-marching-squares/org.openrndr.extra.marchingsquares/build-quad-tree.html)
is used to build a quad tree out of that SDF function, and
[QuadTree.findDualGraph](https://orx.openrndr.org/orx-marching-squares/org.openrndr.extra.marchingsquares/find-dual-graph.html),
converts the quad tree into a list of vertices and a list of vertex indices defining polygonal faces.

The program uses these tools to render an animated SDF as a segment-based polygonal mesh.

![DemoCollapse01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-marching-squares/images/DemoCollapse01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoCollapse01.kt)

### DemoCompareContours01

Demonstrates three different marching squares methods:
- [findContours](https://orx.openrndr.org/orx-marching-squares/org.openrndr.extra.marchingsquares/find-contours.html) (dodger-blue, top-left)
- [findContoursAdaptive](https://orx.openrndr.org/orx-marching-squares/org.openrndr.extra.marchingsquares/find-contours-adaptive.html) (pink-red, top-right)
- [findContoursAdaptiveMarchingSquares](https://orx.openrndr.org/orx-marching-squares/org.openrndr.extra.marchingsquares/find-contours-adaptive-marching-squares.html) (acid-green, bottom-left)

One can appreciate that the animated effect of the adaptive methods is smoother than what the plain
[findContours] provides.

![DemoCompareContours01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-marching-squares/images/DemoCompareContours01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoCompareContours01.kt)

### DemoEigenModesContours01

Advanced demonstration using
[Shape.extractEigenModes](https://orx.openrndr.org/orx-shapes/org.openrndr.extra.shapes.eigenmodes/extract-eigen-modes.html)
to generate 36 Eigen modes for the given contour (by default, a 2D hexagon). The program produces both
heatmap color buffers and contours for those heatmaps.

Computationally heavy: it takes several seconds to do the calculations and render the color buffers.

![DemoEigenModesContours01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-marching-squares/images/DemoEigenModesContours01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoEigenModesContours01.kt)

### DemoFindContours01

A simple demonstration of using the `findContours` method provided by `orx-marching-squares`.

`findContours` lets one generate contours by providing a mathematical function to be
sampled within the provided area and with the given cell size. Contours are generated
between the areas in which the function returns positive and negative values.

In this example, the `f` function returns the distance of a point to the center of the window minus 200.0.
Therefore, sampled locations which are less than 200 pixels away from the center return
negative values and all others return positive values, effectively generating a circle of radius 200.0.

Try increasing the cell size to see how the precision of the circle reduces.

The circular contour created in this program has over 90 segments. The number of segments depends on the cell
size, and the resulting radius.

![DemoFindContours01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-marching-squares/images/DemoFindContours01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoFindContours01.kt)

### DemoFindContours02

This Marching Square demonstration shows the effect of wrapping a distance function
within a cosine (or sine). These mathematical functions return values that periodically
alternate between negative and positive, creating nested contours as the distance increases.

The `/ 100.0) * 2 * PI` part of the formula is only a scaling factor, more or less
equivalent to 0.06. Increasing or decreasing this value will change how close the generated
parallel curves are to each other.


![DemoFindContours02Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-marching-squares/images/DemoFindContours02Kt.webp)

[source code](src/jvmDemo/kotlin/DemoFindContours02.kt)

### DemoFindContours03

Demonstrates how Marching Squares can be used to generate animations, by using a time-related
variable like `seconds`. The evaluated function is somewhat more complex than previous ones,
but one can arrive to such functions by exploration and experimentation, nesting trigonometrical
functions and making use of `seconds`, v.x and v.y.


![DemoFindContours03Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-marching-squares/images/DemoFindContours03Kt.webp)

[source code](src/jvmDemo/kotlin/DemoFindContours03.kt)

### DemoFindContours04

Demonstrates using Marching Squares while reading the pixel colors of a loaded image.

Notice how the area defined when calling `findContours` is larger than the window.

Using point coordinates from such an area to read from image pixels might cause problems when points are
outside the image bounds, therefore the `f` function checks whether the requested `v` is within bounds,
and only reads from the image when it is.

The `seconds` built-in variable is used to generate an animated effect, serving as a shifting cut-off point
that specifies at which brightness level to create curves.

![DemoFindContours04Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-marching-squares/images/DemoFindContours04Kt.webp)

[source code](src/jvmDemo/kotlin/DemoFindContours04.kt)
