# orx-math

A toolbox of mathematical building blocks: interpolation between and across values, matching
two sets of points, smooth interpolation of scattered data, complex numbers, matrices and
vibration patterns of shapes.

The parts are independent, pick the one you need:

| Package | What it is for |
| --- | --- |
| [`linearrange`](#linear-ranges) | Blend between 2, 4, 8 or 16 values: colors, points, rectangles... |
| [`simplexrange`](#simplex-ranges) | Blend between 3, 4 or 5 values, evenly covering all mixtures |
| [`differential`](#derivatives-of-functions) | Rate of change (tangents, velocities) of any function |
| [`assignment`](#assignment) | Pair the items of two sets at the lowest total cost |
| [`rbf`](#radial-basis-function-interpolation) | Smoothly interpolate values known only at scattered points |
| [`complex`](#complex-numbers) | Complex numbers and their functions |
| [`matrix`](#matrices) | Matrices of any size, solving systems of equations, fitting, decompositions |
| [`eigenmodes`](#eigenmodes) | Standing wave patterns of 2D shapes and closed curves |

All packages are found under `org.openrndr.extra.math`.

## Linear ranges

Two values of the same type, with the `..` operator between them, make a range that can be sampled
anywhere between its ends. It works with every type that implements `LinearType`: `Vector2`,
`Vector3`, `ColorRGBa`, `Rectangle`, `Matrix44` and others.

```kotlin
val range = ColorRGBa.PINK..ColorRGBa.BLUE

range.value(0.0)  // pink
range.value(0.5)  // halfway between pink and blue
range.steps(5)    // a sequence of 5 colors, from pink to blue
```

A range between two ranges is a two-dimensional range, sampled with two numbers. This is
[bilinear interpolation](https://en.wikipedia.org/wiki/Bilinear_interpolation): four values
are placed at the corners of a square, and any point of the square returns a blend of them.

```kotlin
val range = (ColorRGBa.PINK..ColorRGBa.BLUE)..(ColorRGBa.WHITE..ColorRGBa.BLACK)

range.value(0.0, 0.0)  // pink
range.value(1.0, 0.0)  // blue
range.value(0.0, 1.0)  // white
range.value(0.5, 0.5)  // an equal blend of the four
```

The same can be repeated to get a `LinearRange3D` (8 values, at the corners of a cube) and a
`LinearRange4D` (16 values). Ranges are `LinearType`s themselves, so they can be added, subtracted
and scaled, and one can even blend between ranges.

Since a range of rectangles returns rectangles, and a range of points returns points, ranges are
a compact way to describe animations, grids and gradients.

## Simplex ranges

A simplex range blends three (`SimplexRange2D`), four (`SimplexRange3D`) or five
(`SimplexRange4D`) values. Think of the values as sitting at the corners of a triangle, or of a
[tetrahedron](https://en.wikipedia.org/wiki/Tetrahedron) (a pyramid with a triangular base):
every point inside is a different mixture of the corners.

```kotlin
val range = SimplexRange2D(ColorRGBa.PINK, ColorRGBa.RED, ColorRGBa.BLUE)
val color = range.value(u, v) // u and v between 0.0 and 1.0
```

The arguments of `value` are reshaped in such a way that evenly spread arguments produce
evenly spread mixtures. Calling `value` with random numbers gives random points that cover the
triangle or tetrahedron uniformly, instead of crowding in one corner. When used with colors, the
result is a palette made of all the mixtures of the given colors.

`SimplexRangeND` does the same for any number of values, taking its arguments as a `DoubleArray`
with one element less than the number of values.

## Derivatives of functions

The [derivative](https://en.wikipedia.org/wiki/Derivative) of a function tells how fast and in which direction its result
changes. For a function that returns a position over time it is the velocity; for a curve
it is the tangent. `diff()` turns a function into a new function which is its derivative, estimated numerically by
sampling the original slightly before and after the requested point:

```kotlin
val position = { t: Double -> Vector2(cos(t), sin(t * 2.0)) * 200.0 }
val velocity = position.diff()

val p = position(seconds)
drawer.lineSegment(p, p + velocity(seconds) * 0.2)
```

Functions with two or three arguments have `diffdx()`, `diffdy()` and `diffdz()`, giving the change along one of the
arguments only. The distance between the samples can be passed as an argument and defaults to `1e-4`.

## Assignment

Given two sets of things and a cost for every possible pairing, `linearSumAssignment` finds the
pairs that have the lowest total cost. This is called the
[assignment problem](https://en.wikipedia.org/wiki/Assignment_problem). With points, and distance
as the cost, it finds how to move one set of points onto another with the least total travel:
useful for morphing between two point clouds without the paths crossing chaotically.

The costs are provided as a matrix with a row for each item of the first set and a column for each item of the second:

```kotlin
val costs = Matrix(pointsA.size, pointsB.size) { i, j ->
    pointsA[i].distanceTo(pointsB[j])
}
val (rows, columns) = linearSumAssignment(costs)

for (i in rows.indices) {
    drawer.lineSegment(pointsA[rows[i]], pointsB[columns[i]])
}
```

The result is two arrays of indices of the same length: item `rows[i]` of the first set is paired with item `columns[i]` of the second.
When the sets differ in size, some items of the larger set are left without a partner.

## Radial basis function interpolation

Use this when values are known at a few scattered positions and a smooth value is needed
everywhere else: a color field defined by a handful of colored points, a height map from a few
measurements, a deformation controlled by some handles.
[Radial basis function](https://en.wikipedia.org/wiki/Radial_basis_function_interpolation) (RBF)
interpolation places a soft bump on each position and adds them up, with weights calculated so
that the sum matches the known values.

```kotlin
val points = listOf(Vector2(100.0, 100.0), Vector2(500.0, 200.0), Vector2(300.0, 600.0))
val colors = listOf(ColorRGBa.PINK, ColorRGBa.BLUE, ColorRGBa.WHITE)

val scale = 0.005
val interpolator = Rbf2DInterpolator(
    points,
    colors.map { doubleArrayOf(it.r, it.g, it.b) }.toTypedArray(),
    smoothing = 0.01,
    rbf = rbfGaussian(scale),
    rbfDerivative = rbfGaussianDerivative(scale)
)

val c = interpolator.interpolate(mouse.position)
drawer.fill = ColorRGBa(c[0], c[1], c[2])
```

- The values are arrays of numbers, one array per point. They can hold anything that can be expressed in
  numbers: color components, a height, a displacement.
- `scale` controls the size of the bumps: the larger the scale, the smaller the area each point
  influences. A good starting value is one divided by the typical distance between points.
- `smoothing` relaxes the result. With `0.0` the interpolation passes exactly through the given values;
  larger numbers trade exactness for a calmer result. A little smoothing also helps when creating
  the interpolator fails because points are too close together for the chosen scale.
- Three shapes of bumps are available, each with its derivative: `rbfGaussian`,
  `rbfInverseQuadratic` and `rbfInverseMultiQuadratic`.
- `Rbf3DInterpolator` and `Rbf4DInterpolator` take `Vector3` and `Vector4` positions.
- `interpolator.jacobian(position)` returns a matrix describing how each of the output numbers
  changes when the position moves along each axis, see the
  [Jacobian matrix](https://en.wikipedia.org/wiki/Jacobian_matrix_and_determinant).

The properties `weights`, `points` and `mean` of the interpolator are all that is needed to evaluate the same
interpolation in a shader. The demos below show how.

## Complex numbers

A [complex number](https://en.wikipedia.org/wiki/Complex_number) has a real and an imaginary part and can
be seen as a point in 2D, with the real part as x and the imaginary part as y. Multiplying complex
numbers rotates and scales, and functions of complex numbers bend the plane while preserving angles locally, which makes them a
classic tool for warping images and patterns.

```kotlin
val z = Complex(p.x, p.y)
val w = (z * z + Complex(1.0, 0.0)) / (z - Complex(0.0, 0.5))
val warped = Vector2(w.real, w.imaginary)
```

- Operators: `+`, `-`, `*` and `/` between complex numbers, `*` and `/` with a `Double`, and unary minus.
- Methods: `magnitude()`, `sqrMagnitude()`, `argument()` (the angle in radians),
  `conjugate()`, `normalize()`, `sqrt()` and `pow(exponent)`.
- Construction from an angle and a length: `Complex.fromPolar(magnitude, argument)` and `Complex.fromRadians(radians)`.
- Functions: `exp`, `ln`, `log`, `sin`, `cos`, `tan`, `cot`, `asin`, `acos`, `atan`, `sinh`,
  `cosh`, `tanh`, `asinh`, `acosh` and `atanh`. They have the same names as those in
  `kotlin.math` and need to be imported from `org.openrndr.extra.math.complex`.

## Matrices

`Matrix44` and friends in OPENRNDR have a fixed size and deal with transformations. The `Matrix` class
found here is a table of numbers with any number of rows and columns, meant for calculations with data:
solving [systems of linear equations](https://en.wikipedia.org/wiki/System_of_linear_equations), fitting lines and curves to
points, or taking a data set apart into its most important components.

```kotlin
val a = Matrix(3, 2)                               // 3 rows, 2 columns, filled with zeros
val b = Matrix(3, 2) { row, column -> row * 2.0 + column }
val i = Matrix.identity(3)

a[0, 1] = 5.0                                      // write one element
val x = b[2, 0]                                    // read one element
val firstColumn = b[b.allRows, 0]                  // read a part, as a new Matrix

val product = i * b                                // also +, - and multiplication by a Double
val flipped = b.transposed()

val wide = listOf(a, b).hstack()                   // side by side: 3 rows, 4 columns
val tall = listOf(a, b).vstack()                   // on top of each other: 6 rows, 2 columns
```

### Solving and fitting

| Function | Purpose |
| --- | --- |
| `solveLinearSystem(a, b)` | Solve `a * x = b` for `x`, for any square matrix `a` that has a solution |
| `invertMatrix(m)` | The inverse of a square matrix |
| `solveCholesky(a, b)` | A faster solver for matrices that are symmetric and [positive-definite](https://en.wikipedia.org/wiki/Definite_matrix) |
| `invertMatrixCholesky(m)` | The inverse of such a matrix |
| `choleskyDecomposition(m)` | The [Cholesky decomposition](https://en.wikipedia.org/wiki/Cholesky_decomposition) itself |
| `m.svd()` | The [singular value decomposition](https://en.wikipedia.org/wiki/Singular_value_decomposition) |
| `m.columnMean()` | The average of each column |

A common use is [least squares](https://en.wikipedia.org/wiki/Linear_least_squares) fitting: finding the line
(or curve) that passes as close as possible to a set of noisy points. For a line `y = c0 + c1 * x`:

```kotlin
val a = Matrix(points.size, 2) { row, column -> if (column == 0) 1.0 else points[row].x }
val b = Matrix(points.size, 1) { row, _ -> points[row].y }

val at = a.transposed()
val c = solveCholesky(at * a, at * b)

val c0 = c[0, 0]
val c1 = c[1, 0]
```

The singular value decomposition splits a matrix into components sorted by importance. Keeping only
the first few is a way to simplify data. `List<Vector2>.hankel()` and `Matrix.dehankelVector2()`
convert the points of a contour to a matrix and back, so the decomposition can be used to
smooth or simplify a contour. See the `DemoFilterContour` demos.

### Sparse matrices

Large problems often produce matrices in which nearly all elements are zero. `SparseMatrix`
stores only the non-zero ones, so a matrix with millions of elements fits in little memory and
is fast to multiply.

```kotlin
val s = SparseMatrix(1000, 1000, mapOf((0 to 0) to 2.0, (0 to 1) to -1.0, (999 to 999) to 2.0))
val fromDense = b.toSparseMatrix()
val dense = s.toDenseMatrix()
```

Sparse matrices can be added, subtracted and multiplied, with each other and with a `Matrix` or
a `DoubleArray`. To solve equations there is `qrDecomposition()` with `solveQR()`, and the
iterative `solveCG()` ([conjugate gradient method](https://en.wikipedia.org/wiki/Conjugate_gradient_method))
for symmetric positive-definite matrices.

## Eigenmodes

Sprinkle sand on a metal plate, make the plate vibrate at the right pitch, and the sand gathers along
lines that stay still: a [Chladni figure](https://en.wikipedia.org/wiki/Ernst_Chladni#Chladni_figures). Every shape has its own
family of such standing wave patterns, its eigenmodes or
[normal modes](https://en.wikipedia.org/wiki/Normal_mode), going from simple at low
frequencies to intricate at high ones. They are a source of organic patterns that follow the outline of a shape.

The shape is described as a grid of booleans, `true` for the cells inside it:

```kotlin
val w = 100
val h = 100
val shape = Circle(50.0, 50.0, 45.0)
val mask = BooleanArray(w * h) { Vector2(it % w + 0.5, it / w + 0.5) in shape }

val modes = extractEigenModes(mask, w, h, 12) // the 12 lowest modes, simplest first

val mode = modes[7]
val v = mode.value(30.5, 42.0) // sample anywhere, in grid coordinates
```

The values of a mode are positive in some regions and negative in others. The places where it
crosses zero are the lines the sand would gather on; `orx-marching-squares` can trace them
as contours. `mode.frequencyRatio` tells how high the pitch of the mode is compared to the
lowest one.

- `extractEigenModes` holds the edge of the shape still, like the skin of a drum.
- `extractNeumannEigenModes` leaves the edge free to move, like a plate held in the air. Its first mode is always
  flat (the same value everywhere) and can be skipped.
- `extractCycleEigenModes(n, count)` gives the modes of `n` points along a closed curve instead of an area: wave
  patterns that travel around an outline, to be sampled with `mode.value(t)`.

The calculation takes longer the more cells and modes are requested, so do it once at the start of the
program. The pieces it is made of are available as well: `buildDirichletLaplacian`,
`buildNeumannLaplacian`, `buildCycleLaplacian` and `SparseMatrix.smallestEigenpairs`.

<!-- __demos__ -->
## Demos
- **assignment**
  - [Assignment01](#assignmentassignment01)
- **linearrange**
  - DemoLinearRange [02](#linearrangedemolinearrange02), [03](#linearrangedemolinearrange03)
- **matrix**
  - DemoFilterContour [01](#matrixdemofiltercontour01), [02](#matrixdemofiltercontour02)
  - DemoLeastSquares [01](#matrixdemoleastsquares01), [02](#matrixdemoleastsquares02)
  - [DemoSeparableImages01](#matrixdemoseparableimages01)
- **rbf**
  - [RbfColorGrading01](#rbfrbfcolorgrading01)
  - [RbfGlitch01](#rbfrbfglitch01)
  - [RbfGrid01](#rbfrbfgrid01)
  - RbfGridJacobian [01](#rbfrbfgridjacobian01), [02](#rbfrbfgridjacobian02)
  - RbfInterpolation [01](#rbfrbfinterpolation01), [02](#rbfrbfinterpolation02)
- **simplexrange**
  - [DemoSimplexRange3D01](#simplexrangedemosimplexrange3d01)

### assignment/Assignment01

Demonstrates how to solve an [Assignment Problem](https://en.wikipedia.org/wiki/Assignment_problem)

The program
- Generates two random point sets: two separate collections of scattered points within the drawable area.
- Builds a cost matrix: calculates the distance between every point in the first set and every point in the second set.
- Solves the assignment problem: uses the linearSumAssignment() algorithm to find the optimal pairing that minimizes
the total distance between matched points.
- Visualizes the results: white circles for points in the first set, black for points in the second set and
lines connecting optimally matched pairs from one set to the other.

This is a classic optimization problem where you want to match elements from two groups
in a way that minimizes overall cost (in this case, spatial distance).

The same algorithm can be used to optimize any other pairing of elements, not necessarily
involving distances and 2D points.

![assignment-Assignment01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-math/images/assignment-Assignment01Kt.webp)

[source code](src/jvmDemo/kotlin/assignment/Assignment01.kt)

### linearrange/DemoLinearRange02

Demonstrate how to create a 1D linear range between two instances of a `LinearType`, in this case,
a horizontal `Rectangle` and a vertical one.

Notice how the `..` operator is used to construct the `LinearRange1D`.

The resulting `LinearRange1D` provides a `value()` method that takes a normalized
input and returns an interpolated value between the two input elements.

This example draws a grid of rectangles interpolated between the horizontal and the vertical
triangles. The x and y coordinates and the `seconds` variable are used to specify the
interpolation value for each grid cell.

One can use the `LinearRange` class to construct
- a `LinearRange2D` out of two `LinearRange1D`
- a `LinearRange3D` out of two `LinearRange2D`
- a `LinearRange4D` out of two `LinearRange3D`

(not demonstrated here)


![linearrange-DemoLinearRange02Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-math/images/linearrange-DemoLinearRange02Kt.webp)

[source code](src/jvmDemo/kotlin/linearrange/DemoLinearRange02.kt)

### linearrange/DemoLinearRange03

Demonstrates how to create a `LinearRange2D` out of two `LinearRange1D` instances.
The first range interpolates a horizontal rectangle into a vertical one.
The second range interpolates two smaller squares of equal size, one placed
higher along the y-axis and another one lower.

A grid of such rectangles is displayed, animating the `u` and `v` parameters based on
`seconds`, `x` and `y` indices. The second range results in a vertical wave effect.


![linearrange-DemoLinearRange03Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-math/images/linearrange-DemoLinearRange03Kt.webp)

[source code](src/jvmDemo/kotlin/linearrange/DemoLinearRange03.kt)

### matrix/DemoFilterContour01

An advanced demonstration of using a Henkel matrix to smooth a rectangular contour.

A Hankel matrix is a square or rectangular matrix where each ascending
skew-diagonal from left to right is constant. For a sequence [a, b, c, d, ...],
a Hankel matrix might look like:

a  b  c  d
b  c  d  e
c  d  e  f
d  e  f  g

In signal processing and filtering, Hankel matrices are used to embed a
1D time series (or point sequence) into a higher-dimensional trajectory space.
This embedding reveals the underlying structure and correlations in the data.

For filtering point sequences:
1. The Hankel matrix transforms the sequence into a trajectory matrix where
each row is a delayed copy of the signal.
2. Applying SVD (Singular Value Decomposition) decomposes this matrix into
orthogonal components ranked by their contribution to the signal's variance.
3. By keeping only the top-k singular values, we filter out noise and
high-frequency details while preserving the dominant low-frequency shape.
4. Converting back from Hankel form (dehankelVector2) reconstructs a smoothed
version of the original point sequence.

This approach is particularly powerful for contour smoothing because it's
data-driven: the SVD automatically identifies the most significant geometric
features without requiring explicit frequency cutoffs or kernel functions.

![matrix-DemoFilterContour01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-math/images/matrix-DemoFilterContour01Kt.webp)

[source code](src/jvmDemo/kotlin/matrix/DemoFilterContour01.kt)

### matrix/DemoFilterContour02

An advanced demonstration of using a Henkel matrix to smooth a star-shaped contour.

The animated shape is drawn multiple times with varying levels of smoothing.

![matrix-DemoFilterContour02Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-math/images/matrix-DemoFilterContour02Kt.webp)

[source code](src/jvmDemo/kotlin/matrix/DemoFilterContour02.kt)

### matrix/DemoLeastSquares01

Demonstrate least squares method to find a regression line through noisy points.
The line drawn in red is the estimated line. The green one is the ground-truth.

`Ax = b => x = A⁻¹b`
because `A` is likely inconsistent, we look for an approximate `x` based on `AᵀA`, which is consistent.
`x̂ = (AᵀA)⁻¹ Aᵀb`

![matrix-DemoLeastSquares01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-math/images/matrix-DemoLeastSquares01Kt.webp)

[source code](src/jvmDemo/kotlin/matrix/DemoLeastSquares01.kt)

### matrix/DemoLeastSquares02

Demonstrate how to use the `least squares` method to fit a cubic bezier to noisy points.

On every animation frame, 10 concentric circles are created centered on the window and converted to contours.
In OPENRNDR, circular contours are made ouf of 4 cubic-Bezier curves. Each of those curves is considered
one by one as the ground truth, then 5 points are sampled near those curves.
Finally, two matrices are constructed using those points and math operations are applied to
revert the randomization attempting to reconstruct the original curves.

The result is drawn on every animation frame, revealing concentric circles that are more or less similar
to the ground truth depending on the random values used.


![matrix-DemoLeastSquares02Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-math/images/matrix-DemoLeastSquares02Kt.webp)

[source code](src/jvmDemo/kotlin/matrix/DemoLeastSquares02.kt)

### matrix/DemoSeparableImages01

A demo visualizing Singular Value Decomposition (SVD) applied
to image/matrix decomposition and compression.

It shows:
- The original image: the [sinc](https://en.wikipedia.org/wiki/Sinc_function)
pattern matrix rendered as grayscale
- Individual rank-1 components (5 images)
- Progressive reconstruction (5 images) - the cumulative sum of
components showing how the original image emerges as more
singular values are added.

![matrix-DemoSeparableImages01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-math/images/matrix-DemoSeparableImages01Kt.webp)

[source code](src/jvmDemo/kotlin/matrix/DemoSeparableImages01.kt)

### rbf/RbfColorGrading01

Demonstrates using a three-dimensional Radial Basis Function (RBF) interpolator for color grading.

![rbf-RbfColorGrading01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-math/images/rbf-RbfColorGrading01Kt.webp)

[source code](src/jvmDemo/kotlin/rbf/RbfColorGrading01.kt)

### rbf/RbfGlitch01

Demonstrates using a two-dimensional Radial Basis Function (RBF) interpolator for glitching.

![rbf-RbfGlitch01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-math/images/rbf-RbfGlitch01Kt.webp)

[source code](src/jvmDemo/kotlin/rbf/RbfGlitch01.kt)

### rbf/RbfGrid01

Demonstrates drawing a grid and a rotating rectangle both distorted using a two-dimensional Radial Basis Function (RBF) interpolator.

The first part of the code creates the interpolator which is later used to map 2D vectors to distorted coordinates.

![rbf-RbfGrid01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-math/images/rbf-RbfGrid01Kt.webp)

[source code](src/jvmDemo/kotlin/rbf/RbfGrid01.kt)

### rbf/RbfGridJacobian01

Demonstrates visualizing the Jacobian of a two-dimensional Radial Basis Function (RBF) interpolator

See: [Jacobian_matrix_and_determinant](https://en.wikipedia.org/wiki/Jacobian_matrix_and_determinant)

> At each point where a function is differentiable, its Jacobian matrix can also be thought of as describing
> the amount of "stretching", "rotating" or "transforming" that the function imposes locally near that point.

This program generates a grid of 10x10 points flattened to a list, and a second list with the same points but
shifted randomly up to 34 pixels away.

Then an Rbf2DInterpolator is created using `rbfGaussianDerivative` to map
the points from the first list to the second.

Next, points in a grid of 40 columns and 40 rows are mapped using the interpolator.

The `jacobian()` method is called at each of those 1600 locations to get a Matrix representing the local
X and Y axis in the distorted space, and used to create short distorted horizontal and vertical line segments.

![rbf-RbfGridJacobian01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-math/images/rbf-RbfGridJacobian01Kt.webp)

[source code](src/jvmDemo/kotlin/rbf/RbfGridJacobian01.kt)

### rbf/RbfGridJacobian02

Demonstrates visualizing the Jacobian of a two-dimensional Radial Basis Function (RBF) interpolator

See: [Jacobian_matrix_and_determinant](https://en.wikipedia.org/wiki/Jacobian_matrix_and_determinant)

> At each point where a function is differentiable, its Jacobian matrix can also be thought of as describing
> the amount of "stretching", "rotating" or "transforming" that the function imposes locally near that point.

This program generates a grid of 4x4 points flattened to a list, and a second list with the same points but
sorted using Hilbert Order.

Then an Rbf2DInterpolator is created using `rbfInverseMultiQuadraticDerivative` to map
the points from the first list to the second.

Next, points in a grid of 50 columns and 50 rows are mapped using the interpolator, revealing the smooth resulting
transformation, even when the interpolator was constructed using 16 points only.

The `jacobian()` method is called at each of those 2500 locations to get a Matrix representing the local
X and Y axis in the distorted space.

![rbf-RbfGridJacobian02Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-math/images/rbf-RbfGridJacobian02Kt.webp)

[source code](src/jvmDemo/kotlin/rbf/RbfGridJacobian02.kt)

### rbf/RbfInterpolation01

Demonstrates using a two-dimensional Radial Basis Function (RBF) interpolator
with the user-provided 2D input points, their corresponding values (colors in this demo),
a smoothing factor, and a radial basis function kernel.

The program chooses 14 random points in the window area leaving a 100 pixels
margin around the borders and assigns a randomized color to each point.

Next it creates the interpolator using those points and colors, a smoothing factor
and the RBF function used for interpolation. This function takes a squared distance
as input and returns a scalar value representing the influence of points at that distance.

A ShadeStyle implementing the RBF interpolation is created next, used to render
the background gradient interpolating all points and their colors.

After rendering the background, the original points and their colors are
drawn as circles for reference.

Finally, the current mouse position is used for sampling a color
from the interpolator and displayed for comparison. Notice that even if
the fill color is flat, it may look like a gradient due to the changing
colors in the surrounding pixels.

![rbf-RbfInterpolation01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-math/images/rbf-RbfInterpolation01Kt.webp)

[source code](src/jvmDemo/kotlin/rbf/RbfInterpolation01.kt)

### rbf/RbfInterpolation02

Demonstrates using a two-dimensional Radial Basis Function (RBF) interpolator
with the user provided 2D input points, their corresponding values (colors in this demo),
a smoothing factor, and a radial basis function kernel.

The program chooses 20 random points in the window area leaving a 100 pixels
margin around the borders and assigns a randomized color to each point.

Next it creates the interpolator using those points and colors, a smoothing factor
and the RBF function used for interpolation. This function takes a squared distance
as input and returns a scalar value representing the influence of points at that distance.

A ShadeStyle implementing the same RBF interpolation is created next, used to render
the background gradient interpolating all points and their colors.

After rendering the background, the original points and their colors are
drawn as circles for reference.

Finally, the current mouse position is used for sampling a color
from the interpolator and displayed for comparison. Notice that even if
the fill color is flat, it may look like a gradient due to the changing
colors in the surrounding pixels.

![rbf-RbfInterpolation02Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-math/images/rbf-RbfInterpolation02Kt.webp)

[source code](src/jvmDemo/kotlin/rbf/RbfInterpolation02.kt)

### simplexrange/DemoSimplexRange3D01

Demonstrates the use of the `SimplexRange3D` class. Its constructor takes 4 instances of a `LinearType`
(something that can be interpolated linearly, like `ColorRGBa`). The `SimplexRange3D` instance provides
a `value()` method that returns a `LinearType` interpolated across the 4 constructor arguments using
a normalized 3D coordinate.

This demo program creates a 3D grid of 20x20x20 unit 3D cubes. Their color is set by interpolating
their XYZ index across the 4 input colors.

2D, 4D and ND varieties are also provided by `SimplexRange`.

Simplex Range* is not to be confused with *Simplex Noise*.

![simplexrange-DemoSimplexRange3D01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-math/images/simplexrange-DemoSimplexRange3D01Kt.webp)

[source code](src/jvmDemo/kotlin/simplexrange/DemoSimplexRange3D01.kt)
