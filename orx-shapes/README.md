# orx-shapes

2D and 3D shape generators and modifiers.

`orx-shapes` extends OPENRNDR's `Shape`, `ShapeContour`, `Rectangle` and `Path3D` with tools to
create shapes, to draw smooth curves through points, to edit and transform contours, and to
analyze them. Most of the functionality is provided as extension functions, grouped in packages
under `org.openrndr.extra.shapes`.

```kotlin
val star = regularStar(5, 100.0, 200.0, drawer.bounds.center)
val rounded = star.roundCorners(20.0)
val outline = rounded.offset(10.0)

drawer.contour(rounded)
drawer.shape(outline)
```

## Creating shapes

**Primitives** (`primitives`)

* `regularPolygon`, `regularStar` and their `Rounded` and `Beveled` variants.
* `RoundedRectangle` (also `Rectangle.toRounded()` and `drawer.roundedRectangle()`), `Arc` and
  `Sector`.
* `Net`, `Tear` and `Pulley`: shapes made of circles connected by tangent lines.
* `Circle.tangents()` for tangent lines between circles and from a point to a circle, and
  `Circle.invert()` for circle inversion.

**Layout with rectangles and boxes** (`primitives`)

* `Rectangle.grid()` and `irregularGrid()` split a rectangle into cells, with margins and
  gutters.
* `sub()`, `take()`, `splitAtX()` and `splitAtY()` cut out parts of a rectangle. `place()`,
  `placeIn()` and `adjacent()` position rectangles relative to each other.
* `alignToHorizontally()`, `distributeHorizontally()`, `fitHorizontally()` and their vertical
  versions arrange lists of rectangles.
* `intersection()` and `subtract()` for rectangles, and the same operations for 3D `Box`es.

**Text** (`text`)

* `shapesFromText()` turns text in a font face into shapes.

**Shapes from point sets**

* `convexHull()` (`hull`) and `alphaShape()` (`alphashape`).

## Curves through points

These functions turn a list of points into a smooth `ShapeContour`. They differ in how smooth the
result is and how it behaves between the points. [DemoCurveMethods01](#splinesdemocurvemethods01)
shows them side by side:

* `hobbyCurve()` (`hobbycurve`): John Hobby's curves, as used in METAFONT. Pleasing results with
  little tuning. Also works in 3D.
* `catmullRom()`, `interpolatingBSpline()`, `kochanekBartels()` and `circleSpline()` (`splines`).
* `arcer()` (`arcer`) and `biarcs()` (`biarc`): curves made of circular arcs, useful for CNC and
  plotters.
* `clothoids()` (`clothoid`), `elastica()` (`elastica`), `kCurve()` (`kcurve`),
  `minimumVariationCurve()` (`mvc`) and `phQuinticSpline()` (`ph`): fair curves with continuous
  curvature, based on clothoids, elastic rods, curvature maxima, curvature variation and
  Pythagorean-hodograph quintics.
* `filletCorners()` (`operators`) keeps the straight lines of a polyline and rounds its corners
  with circular arcs.
* `fitCubicBeziers()` (`fit`) approximates noisy input, such as hand-drawn strokes, with as few
  Béziers as possible. `simplify()` and `chaikinSmooth()` (`simplify`) reduce or smooth polylines.

Paths for vehicles that turn with a minimum radius are made with `dubinsPath()` (`dubins`), which
only drives forwards, and `reedsSheppPath()` (`reedsshepp`), which can also reverse.

## Modifying contours

* `adjustContour { }` (`adjust`): select vertices and edges of a contour and move, rotate, scale,
  insert or remove them. The Tunni point and line of a segment (`tunni`, see
  [tunni/README.md](src/commonMain/kotlin/tunni/README.md)) give another way to adjust curves.
* `roundCorners()`, `bevelCorners()`, `chamferCorners()`, `arcCorners()` and `bulgeSegments()`
  (`operators`).
* `offset()` (`offset`) for `Shape`, `ShapeContour` and `Segment2D`, and `expand()` (`expand`),
  which turns a stroke of a given width into a filled outline.
* `deform()` (`deform`) pulls a contour towards an attractor. `distort()` and `convolute()`
  (`distort`) move points along a contour with any function, adding detail where needed.
* `envelope()` and `warp()` (`distort`) map shapes into a `BezierPatch` or between contours.
* `blend()` and `mix()` (`blend`) interpolate between two contours.
* `shift()`, `splitAt()`, `insertPointAt()` and `ShapeContour.fromContours()` (`utilities`).

## Analysis

* `rectified()` (`rectify`): reparameterizes a contour by arc length, so that `t = 0.5` is
  halfway along its length. Many other functions in this module build on it.
* `medialAxis()` (`medialaxis`, see
  [medial-axis.md](src/commonMain/kotlin/medialaxis/medial-axis.md)): the skeleton of a shape.
* `Arrangement` (`arrangement`, see
  [arrangement.md](src/commonMain/kotlin/arrangement/arrangement.md)): cuts overlapping shapes at
  their crossings and gives access to the resulting faces, edges and vertices.
* `metro()` (`metro`, see [metro.md](src/commonMain/kotlin/metro/metro.md)): simplifies shapes
  into the style of a metro map, with lines in a few fixed directions.
* `findCusps()` (`cusps`), `findLocalMaxima()` (`extrema`), `segmentByCurvature()`
  (`segmentation`) and `smoothNormalAngular()`/`smoothNormalLinear()` (`smoothnormal`).
* `extractEigenModes()` (`eigenmodes`): the vibration patterns of a shape, like a drum.
* `hilbertOrder()` and `mortonOrder()` (`ordering`): sort 2D or 3D points along a space-filling
  curve, so that points close in the list are also close in space.

## 3D

* `ShapeContour.toPath3D()` and `Path3D.projectToContour()` (`path3d`) convert between 2D and 3D.
* `frames()` (`frames`) and `PosePath3D` (`pose`): rotation minimizing frames along a 3D path,
  to orient objects along it.
* `loft()` (`loft`): sweeps a 2D cross-section along a 3D path.
* `BezierPatch`, `BezierPatch3D` and `BezierVolume` (`bezierpatches`): bicubic patches, with
  colors and drawing support, and a tricubic volume that bends whatever is placed inside it.

<!-- __demos__ -->
## Demos
- **adjust**
  - DemoAdjustContour [01](#adjustdemoadjustcontour01), [02](#adjustdemoadjustcontour02), [03](#adjustdemoadjustcontour03), [04](#adjustdemoadjustcontour04), [05](#adjustdemoadjustcontour05), [06](#adjustdemoadjustcontour06), [07](#adjustdemoadjustcontour07), [08](#adjustdemoadjustcontour08), [09](#adjustdemoadjustcontour09)
  - [DemoAdjustContourContinue01](#adjustdemoadjustcontourcontinue01)
- **alphashape**
  - DemoAlphaShape [01](#alphashapedemoalphashape01), [02](#alphashapedemoalphashape02)
- **arrangement**
  - DemoArrangement [01](#arrangementdemoarrangement01), [02](#arrangementdemoarrangement02), [03](#arrangementdemoarrangement03), [04](#arrangementdemoarrangement04)
- **bezierpatch**
  - DemoBezierPatch [01](#bezierpatchdemobezierpatch01), [02](#bezierpatchdemobezierpatch02), [03](#bezierpatchdemobezierpatch03), [04](#bezierpatchdemobezierpatch04), [05](#bezierpatchdemobezierpatch05), [06](#bezierpatchdemobezierpatch06)
  - DemoBezierPatchDrawer [01](#bezierpatchdemobezierpatchdrawer01), [02](#bezierpatchdemobezierpatchdrawer02), [03](#bezierpatchdemobezierpatchdrawer03), [04](#bezierpatchdemobezierpatchdrawer04)
  - [DemoBezierPatches01](#bezierpatchdemobezierpatches01)
  - DemoBezierVolumeDeform [01](#bezierpatchdemobeziervolumedeform01), [02](#bezierpatchdemobeziervolumedeform02)
  - [DemoPatchClip01](#bezierpatchdemopatchclip01)
- **blend**
  - DemoContourBlend [01](#blenddemocontourblend01), [02](#blenddemocontourblend02)
- **deform**
  - DemoDeformContour [01](#deformdemodeformcontour01), [02](#deformdemodeformcontour02)
  - [DemoDeformSegment01](#deformdemodeformsegment01)
- **distort**
  - [DemoConvoluteContour](#distortdemoconvolutecontour)
  - DemoDistortContour [01](#distortdemodistortcontour01), [02](#distortdemodistortcontour02), [04](#distortdemodistortcontour04)
  - [DemoDistortUniformContour01](#distortdemodistortuniformcontour01)
  - DemoEnvelopePath3D [01](#distortdemoenvelopepath3d01), [02](#distortdemoenvelopepath3d02)
  - [DemoEnvelopeShape01](#distortdemoenvelopeshape01)
  - DemoWarpContour [01](#distortdemowarpcontour01), [02](#distortdemowarpcontour02)
  - [DemoWarpPath3D01](#distortdemowarppath3d01)
  - [DemoWarpShape01](#distortdemowarpshape01)
- **expand**
  - DemoExpand [01](#expanddemoexpand01), [02](#expanddemoexpand02)
- **fit**
  - DemoFitContour [01](#fitdemofitcontour01), [02](#fitdemofitcontour02), [03](#fitdemofitcontour03)
- **frames**
  - [DemoFrames01](#framesdemoframes01)
- **hobbycurve**
  - DemoHobbyCurve [01](#hobbycurvedemohobbycurve01), [02](#hobbycurvedemohobbycurve02), [03](#hobbycurvedemohobbycurve03), [04](#hobbycurvedemohobbycurve04), [05](#hobbycurvedemohobbycurve05)
  - [DemoHobbyCurve3D01](#hobbycurvedemohobbycurve3d01)
- **hull**
  - DemoConvexHull [01](#hulldemoconvexhull01), [02](#hulldemoconvexhull02), [03](#hulldemoconvexhull03)
- **loft**
  - DemoLoftNormals [01](#loftdemoloftnormals01), [02](#loftdemoloftnormals02)
- **medialaxis**
  - [DemoMedialAxis01](#medialaxisdemomedialaxis01)
- **metro**
  - DemoMetro [01](#metrodemometro01), [02](#metrodemometro02)
- **offset**
  - [DemoOffset01](#offsetdemooffset01)
- **operators**
  - DemoRoundCorners [01](#operatorsdemoroundcorners01), [02](#operatorsdemoroundcorners02)
- **ordering**
  - DemoHilbertOrder [01](#orderingdemohilbertorder01), [02](#orderingdemohilbertorder02)
- **path3d**
  - [DemoPath3DProjection](#path3ddemopath3dprojection)
- **primitives**
  - [DemoArc01](#primitivesdemoarc01)
  - DemoCircleInversion [01](#primitivesdemocircleinversion01), [02](#primitivesdemocircleinversion02), [03](#primitivesdemocircleinversion03)
  - [DemoNet01](#primitivesdemonet01)
  - [DemoPulley01](#primitivesdemopulley01)
  - [DemoRectangleDistribute01](#primitivesdemorectangledistribute01)
  - [DemoRectangleFitHorizontally](#primitivesdemorectanglefithorizontally)
  - DemoRectangleGrid [01](#primitivesdemorectanglegrid01), [02](#primitivesdemorectanglegrid02), [03](#primitivesdemorectanglegrid03)
  - [DemoRectangleIntersection01](#primitivesdemorectangleintersection01)
  - DemoRectangleIrregularGrid [01](#primitivesdemorectangleirregulargrid01), [02](#primitivesdemorectangleirregulargrid02)
  - [DemoRectanglePlace01](#primitivesdemorectangleplace01)
  - [DemoRegularPolygon](#primitivesdemoregularpolygon)
  - DemoRegularStar [01](#primitivesdemoregularstar01), [02](#primitivesdemoregularstar02)
  - DemoRoundedRectangle [01](#primitivesdemoroundedrectangle01), [02](#primitivesdemoroundedrectangle02)
  - [DemoSector01](#primitivesdemosector01)
  - [DemoSplit01](#primitivesdemosplit01)
  - DemoTear [01](#primitivesdemotear01), [02](#primitivesdemotear02)
- **rectify**
  - DemoRectifiedContour [01](#rectifydemorectifiedcontour01), [02](#rectifydemorectifiedcontour02), [03](#rectifydemorectifiedcontour03), [04](#rectifydemorectifiedcontour04)
  - [DemoRectifiedPath3D01](#rectifydemorectifiedpath3d01)
- **smoothnormal**
  - [DemoSmoothNormal01](#smoothnormaldemosmoothnormal01)
- **splines**
  - [DemoCurveMethods01](#splinesdemocurvemethods01)
- **text**
  - [DemoText01](#textdemotext01)
- **tunni**
  - [DemoTunniAdjuster01](#tunnidemotunniadjuster01)
  - [DemoTunniPoint01](#tunnidemotunnipoint01)
- **utilities**
  - [DemoShift01](#utilitiesdemoshift01)

### adjust/DemoAdjustContour01

Demonstrates how to use `adjustContour` to select and modify three vertices
in a circular contour. In OPENRNDR circles contain 4 cubic bézier
segments connecting 4 vertices.

On every animation frame the circular contour is created and transformed
using sines, cosines and the variable `seconds` for an animated effect.

![adjust-DemoAdjustContour01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/adjust-DemoAdjustContour01Kt.webp)

[source code](src/jvmDemo/kotlin/adjust/DemoAdjustContour01.kt)

### adjust/DemoAdjustContour02

Demonstrates how to use `adjustContour` to select and remove vertex 0
from a circular contour, then select and animate the position and scale the new vertex 0.

![adjust-DemoAdjustContour02Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/adjust-DemoAdjustContour02Kt.webp)

[source code](src/jvmDemo/kotlin/adjust/DemoAdjustContour02.kt)

### adjust/DemoAdjustContour03

Demonstrates how to select and alter the edges of a rectangle.

The rectangle is a scaled-down version window bounds.

By default, the edges of a rectangular contour are linear, so the `edge.toCubic()` method
is called to make it possible to bend them.

Then various edges are selected one by one and transformed over time using operations like
scale, rotate, splitAt and moveBy.


![adjust-DemoAdjustContour03Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/adjust-DemoAdjustContour03Kt.webp)

[source code](src/jvmDemo/kotlin/adjust/DemoAdjustContour03.kt)

### adjust/DemoAdjustContour04

Demonstrates an `adjustContour` animated effect where edge 0 of a contour
is replaced by a point sampled on that edge. The specific edge point oscillates between
0.0 (at the start of the segment) and 1.0 (at the end) using a cosine and the `seconds` variable.

The base contour used for the effect alternates every second
between a rectangular and a circular contour.


![adjust-DemoAdjustContour04Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/adjust-DemoAdjustContour04Kt.webp)

[source code](src/jvmDemo/kotlin/adjust/DemoAdjustContour04.kt)

### adjust/DemoAdjustContour05

Demonstrates animated modifications to a circular contour using `adjustContour`.

The application creates a circular contour and dynamically alters its edges
based on the current time in seconds. Each edge of the contour is selected
and transformed through a series of operations:

- The currently active edge (based on time modulo 4) is replaced with a point at 0.5.
- All other edges are reshaped by reducing their length dynamically, with the reduction
calculated using a cosine function involving the current time in seconds.

The resulting contour is then drawn with a red stroke color.

![adjust-DemoAdjustContour05Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/adjust-DemoAdjustContour05Kt.webp)

[source code](src/jvmDemo/kotlin/adjust/DemoAdjustContour05.kt)

### adjust/DemoAdjustContour06

Demonstrates the use of `adjustContour`
to create an animated effect where edges are split, vertices are selected,
and transformations such as scaling are applied.

The program creates a circular contour which is modified on each animation frame.

- Edges of the circular contour are split dynamically based on a time-based cosine function.
- Newly created vertices are selected and scaled around the center of the contour
using time-dependent transformations.

The selection of vertices happens automatically thanks to
`parameters.clearSelectedVertices` and `parameters.selectInsertedVertices`

The modified animated contour is finally drawn.

![adjust-DemoAdjustContour06Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/adjust-DemoAdjustContour06Kt.webp)

[source code](src/jvmDemo/kotlin/adjust/DemoAdjustContour06.kt)

### adjust/DemoAdjustContour07

Demonstrates how to create and manipulate a contour dynamically using the `adjustContour` function.

The program initializes a simple linear contour and applies transformations to it on each animation frame:
- The only edge of the contour is split into many equal parts.
- A value between 0 and 1 is calculated based on the cosine of the current time in seconds.
- That value is used to calculate an anchor point and to select all vertices to its right
- The selected vertices are rotated around an anchor, as if rolling a straight line into a spiral.

![adjust-DemoAdjustContour07Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/adjust-DemoAdjustContour07Kt.webp)

[source code](src/jvmDemo/kotlin/adjust/DemoAdjustContour07.kt)

### adjust/DemoAdjustContour08

Demonstrates how to adjust and manipulate the vertices and edges of a contour.

This method shows two approaches for transforming contours:

1. Adjusting vertices directly by selecting specific vertices in a contour and modifying their control points.
2. Adjusting edges of a contour by transforming their control points.

For each approach, a red line is drawn representing the transformed contour.

![adjust-DemoAdjustContour08Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/adjust-DemoAdjustContour08Kt.webp)

[source code](src/jvmDemo/kotlin/adjust/DemoAdjustContour08.kt)

### adjust/DemoAdjustContour09

Demonstrates how to manipulate a contour by adjusting and transforming its vertices
and edges, and subsequently visualizing the result using different drawing styles.

The program creates a rectangular contour derived by shrinking the bounds of the drawing area.
It then applies multiple transformations to selected vertices. These transformations include:

- Averaging tangents for selected vertices
- Scaling and rotating vertex positions based on the horizontal mouse position
- Switching tangents for specific vertices

The resulting contour is drawn in black. Additionally:

- Control line segments are visualized in red, connecting segment endpoints to control points.
- Vertices are numbered and highlighted with black-filled circles.
- Tunni lines, which represent optimized control line placements, are visualized in cyan.
- Tunni points, marking the Tunni line's control, are emphasized with yellow-filled circles.


![adjust-DemoAdjustContour09Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/adjust-DemoAdjustContour09Kt.webp)

[source code](src/jvmDemo/kotlin/adjust/DemoAdjustContour09.kt)

### adjust/DemoAdjustContourContinue01

Demonstrates how to adjust and animate contour segments and vertices.

The method initially creates a contour by offsetting the edges of the window's bounds. A process is
defined to sequence through various transformations on the contour, such as selecting edges, selecting
vertices, rotating points, or modifying segment attributes based on mathematical transformations.

The adjusted contour and its modified segments and vertices are iterated through a sequence
and updated in real time. Rendering involves visualizing the contour, its control points, the
Tunni lines, Tunni points, as well as the selected segments and points with distinct styles
for better visualization.

The complex animation sequence is implemented using coroutines. Two loops in the code alternate
between rotating vertices and adjusting Tunni lines while the `extend` function takes care of
rendering the composition in its current state.

The core elements to study to in this demo are `adjustContourSequence` and `launch`.

![adjust-DemoAdjustContourContinue01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/adjust-DemoAdjustContourContinue01Kt.webp)

[source code](src/jvmDemo/kotlin/adjust/DemoAdjustContourContinue01.kt)

### alphashape/DemoAlphaShape01

Demonstrates the use of [AlphaShape] to create a [org.openrndr.shape.ShapeContour] out
of a collection of random [Vector2] points. Unlike the convex hull, an Alpha shape can be concave.

More details in [WikiPedia](https://en.wikipedia.org/wiki/Alpha_shape)

![alphashape-DemoAlphaShape01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/alphashape-DemoAlphaShape01Kt.webp)

[source code](src/jvmDemo/kotlin/alphashape/DemoAlphaShape01.kt)

### alphashape/DemoAlphaShape02

Demonstrates the use of [AlphaShape] to create ten
[org.openrndr.shape.ShapeContour] instances out of a collection of random [Vector2] points.

The same points are used for each contour, but an increased alpha parameter
is passed to the AlphaShape algorithm. Higher values return more convex shapes
= shapes with a larger surface.

The list of shapes is reversed to draw the smaller contours on top, otherwise only
the last one would be visible.

An instance of [Random] with a fixed seed is used to ensure the resulting
random shape is always the same.

![alphashape-DemoAlphaShape02Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/alphashape-DemoAlphaShape02Kt.webp)

[source code](src/jvmDemo/kotlin/alphashape/DemoAlphaShape02.kt)

### arrangement/DemoArrangement01

Demonstrates the use of Arrangement to create a 2D arrangement of shapes.

The Arrangement constructor takes as arguments instances of [org.openrndr.shape.ShapeProvider]s.

Once constructed, we can request `originFaces`, `edges`, `vertices`, `boundaries` and `holes`,
to render or manipulate them further as needed.

![arrangement-DemoArrangement01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/arrangement-DemoArrangement01Kt.webp)

[source code](src/jvmDemo/kotlin/arrangement/DemoArrangement01.kt)

### arrangement/DemoArrangement02

Demonstrates the use of Arrangement to create a 2D arrangement of shapes using a self-intersecting curve.

For self-intersections we need to pass the same curve twice as arguments to Arrangement.
The specific curve used results in 4 intersection points.

This demo shows how we can query and visualize the neighborhoods of those 4 vertices.

![arrangement-DemoArrangement02Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/arrangement-DemoArrangement02Kt.webp)

[source code](src/jvmDemo/kotlin/arrangement/DemoArrangement02.kt)

### arrangement/DemoArrangement03

Demonstrates the creation of an arrangement out of ten
circles and ten squares. The algorithm creates shapes
by finding all intersections between the provided shapes.

Then, to give the resulting pieces color, it randomizes
the order and assigns them a hue based on the new index,
covering 360 degrees of hues.

Since the order of the pieces is randomized in every animation
frame, a fixed seed value is used to avoid flickering colors.
Another option would be to do the randomization outside
the animation loop.

![arrangement-DemoArrangement03Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/arrangement-DemoArrangement03Kt.webp)

[source code](src/jvmDemo/kotlin/arrangement/DemoArrangement03.kt)

### arrangement/DemoArrangement04

Demonstrates using the `boundedFaces` collection available in Arrangements.

`boundedFaces` elements have a `contour` property, while `unboundedFaces` do not.

In this example, `faces` contains 25 items: 24 `bounded` and 1 `unbounded` faces.

![arrangement-DemoArrangement04Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/arrangement-DemoArrangement04Kt.webp)

[source code](src/jvmDemo/kotlin/arrangement/DemoArrangement04.kt)

### bezierpatch/DemoBezierPatch01

Shows how to
- create a [bezierPatch] out of 4 [LineSegment]
- create a sub-patch out of a [bezierPatch]
- create horizontal and vertical [ShapeContour]s out of [bezierPatch]es

The created contours are horizontal and vertical in "bezier-patch space" but
are rendered deformed following the shape of the bezier patch.

![bezierpatch-DemoBezierPatch01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/bezierpatch-DemoBezierPatch01Kt.webp)

[source code](src/jvmDemo/kotlin/bezierpatch/DemoBezierPatch01.kt)

### bezierpatch/DemoBezierPatch02

Shows how to create a [bezierPatch] out of a
closed [ShapeContour] with 4 curved segments.

Calling [Circle.contour] is one way of producing
such a contour with vertices at the cardinal points
but one can manually create any other 4-segment closed contour
to use in bezier patches.

![bezierpatch-DemoBezierPatch02Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/bezierpatch-DemoBezierPatch02Kt.webp)

[source code](src/jvmDemo/kotlin/bezierpatch/DemoBezierPatch02.kt)

### bezierpatch/DemoBezierPatch03

Shows how to distort [ShapeContour]s using a [bezierPatch]

In this case the contours are regular stars and the bezier patch
is created using a circular contour with the required 4 segments.

![bezierpatch-DemoBezierPatch03Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/bezierpatch-DemoBezierPatch03Kt.webp)

[source code](src/jvmDemo/kotlin/bezierpatch/DemoBezierPatch03.kt)

### bezierpatch/DemoBezierPatch04

Shows how to get positions and the directions of the mixed derivatives (twist vectors) at those positions
from a [bezierPatch]

You can think of bezierPatch.position() as requesting points
in a wavy flag (the bezier patch) using normalized uv coordinates.

![bezierpatch-DemoBezierPatch04Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/bezierpatch-DemoBezierPatch04Kt.webp)

[source code](src/jvmDemo/kotlin/bezierpatch/DemoBezierPatch04.kt)

### bezierpatch/DemoBezierPatch05

Shows how to
- create a [bezierPatch] out of 4 [Segment3D]
- create a sub-patch out of a [bezierPatch]
- create horizontal and vertical [Path3D]s out of [bezierPatch]es
- add colors to a [bezierPatch]
- draw a [bezierPatch] surface

The created contours are horizontal and vertical in "bezier-patch space" but
are rendered deformed following the shape of the bezier patch.

![bezierpatch-DemoBezierPatch05Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/bezierpatch-DemoBezierPatch05Kt.webp)

[source code](src/jvmDemo/kotlin/bezierpatch/DemoBezierPatch05.kt)

### bezierpatch/DemoBezierPatch06

Shows how to
- create a [bezierPatch] out of 4 curved Segment2D instances
- apply an image texture to the patch using a shadeStyle


![bezierpatch-DemoBezierPatch06Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/bezierpatch-DemoBezierPatch06Kt.webp)

[source code](src/jvmDemo/kotlin/bezierpatch/DemoBezierPatch06.kt)

### bezierpatch/DemoBezierPatchDrawer01

Demonstrates how to draw a bezier patch and its corresponding contours.
The bezier patch is generated from a circular shape and is assigned colors
for each control point. The patch is subdivided into horizontal and vertical
contours, which are rendered to visualize the structure of the bezier patch.

The bezier patch constructor expects a contour with 4 segments, for example
a rectangular contour or a circle, which in OPENRNDR is made out of 4 segments.

![bezierpatch-DemoBezierPatchDrawer01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/bezierpatch-DemoBezierPatchDrawer01Kt.webp)

[source code](src/jvmDemo/kotlin/bezierpatch/DemoBezierPatchDrawer01.kt)

### bezierpatch/DemoBezierPatchDrawer02

Demonstrates how to use bezier patches with specified colors and displays text labels for
the color space used in each. This method:

- Creates two bezier patches with different color spaces (RGB and OKLab).
- Draws these bezier patches using the drawer.
- Renders text labels to differentiate the color spaces used.

The bezier patches are created from closed circular contours and colored by specifying
a grid of colors matching the patch's vertices.

![bezierpatch-DemoBezierPatchDrawer02Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/bezierpatch-DemoBezierPatchDrawer02Kt.webp)

[source code](src/jvmDemo/kotlin/bezierpatch/DemoBezierPatchDrawer02.kt)

### bezierpatch/DemoBezierPatchDrawer03

Demonstrates how to render a grid of bezier patches that morph between a rectangle and
a rotated circle contour.
These shapes are transformed into bezier patches, and their colors are interpolated through a blend
factor calculated for each cell in the grid.

The grid layout contains 4 columns and 4 rows with margins and gutters.
Each cell's center serves as the drawing position for a blended bezier patch.

![bezierpatch-DemoBezierPatchDrawer03Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/bezierpatch-DemoBezierPatchDrawer03Kt.webp)

[source code](src/jvmDemo/kotlin/bezierpatch/DemoBezierPatchDrawer03.kt)

### bezierpatch/DemoBezierPatchDrawer04

Demonstrates how to create and render a bezier patch with randomized control points
and colors. The bezier patch is derived from a scaled-down copy of the
drawer bounds, converted to a contour and deformed using `adjustContour`.

The bezier patch uses 16 randomly generated colors chunked into 4 lists with 4 colors each.


![bezierpatch-DemoBezierPatchDrawer04Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/bezierpatch-DemoBezierPatchDrawer04Kt.webp)

[source code](src/jvmDemo/kotlin/bezierpatch/DemoBezierPatchDrawer04.kt)

### bezierpatch/DemoBezierPatches01

Shows how to create a [bezierPatch] out of a
closed [ShapeContour] with 4 curved segments.

Calling [Circle.contour] is one way of producing
such a contour with vertices at the cardinal points
but one can manually create any other 4-segment closed contour
to use in bezier patches.

![bezierpatch-DemoBezierPatches01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/bezierpatch-DemoBezierPatches01Kt.webp)

[source code](src/jvmDemo/kotlin/bezierpatch/DemoBezierPatches01.kt)

### bezierpatch/DemoBezierVolumeDeform01

Demonstrates deforming meshes in a [BezierVolume], on the CPU and on the GPU.

A finely subdivided bar is twisted and bent by a Bezier volume whose control points move over time. At the top the
bar is deformed on the CPU, with `TriangleMeshBuilder.envelope`, and written into its vertex buffer every frame. At
the bottom the bar is the same undeformed mesh every frame, deformed on the GPU by [bezierVolumeShadeStyle], whose
volume is set with [setBezierVolume]. Both map normals along, so the light follows the deformed surface, and both
bars look the same. Drag with the mouse to orbit around.

![bezierpatch-DemoBezierVolumeDeform01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/bezierpatch-DemoBezierVolumeDeform01Kt.webp)

[source code](src/jvmDemo/kotlin/bezierpatch/DemoBezierVolumeDeform01.kt)

### bezierpatch/DemoBezierVolumeDeform02

Demonstrates deforming a mesh by two [BezierVolume]s in one shade style, with [bezierVolumeDeformFunctionGlsl], the
form of the deformation that takes its volume as arguments, and uniforms that [setBezierVolume] sets with a prefix
for each volume.

A bar is first twisted by one volume and then bent by a second one, whose box holds the twisted bar. At the top the
two deformations are done on the CPU one after the other, at the bottom on the GPU in one shade style; both bars look
the same. Drag with the mouse to orbit around.

![bezierpatch-DemoBezierVolumeDeform02Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/bezierpatch-DemoBezierVolumeDeform02Kt.webp)

[source code](src/jvmDemo/kotlin/bezierpatch/DemoBezierVolumeDeform02.kt)

### bezierpatch/DemoPatchClip01

Demonstrates [PatchClip]: the part of a Bezier patch inside a shape, tessellated, as a solid.

The letters of "CLIP" are cut out of a patch whose control points ripple over time, and given a thickness along the
normal of the patch, so they stand on the surface as solid letters that bend with it. The tessellation is made once,
in the u, v square of the patch, clipped to a grid so that the letters bend inside too; every frame only maps it onto
the patch as it is and writes it into the same vertex buffer. The patch itself is drawn as a grid of its curves.
Drag with the mouse to orbit around.

![bezierpatch-DemoPatchClip01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/bezierpatch-DemoPatchClip01Kt.webp)

[source code](src/jvmDemo/kotlin/bezierpatch/DemoPatchClip01.kt)

### blend/DemoContourBlend01

Animated demonstration of uniform contour blending. Once a `ContourBlend` between two
contours is created, it can be queried using the `.mix()` method to get a contour interpolated
between the first one (when the blend argument is 0.0) and the second one (when the argument
is 1.0)

![blend-DemoContourBlend01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/blend-DemoContourBlend01Kt.webp)

[source code](src/jvmDemo/kotlin/blend/DemoContourBlend01.kt)

### blend/DemoContourBlend02

Demonstration of non-uniform contour blending

The `mix` method of a `ContourBlend` does not only accept a Double, but also a function.
This function should take one Double argument, which specifies the normalized `t` value between
the start and the end of the contour, and should return a normalized value indicating the
morphing state between the first contour and the second contour, for that specific t value.

This allows us, for instance, to morph one part of the shape first, then have other parts follow.

This demo shows a grid of 9 contours which are part circle and part 5-point start.

![blend-DemoContourBlend02Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/blend-DemoContourBlend02Kt.webp)

[source code](src/jvmDemo/kotlin/blend/DemoContourBlend02.kt)

### deform/DemoDeformContour01

[ShapeContour.deform](https://orx.openrndr.org/orx-shapes/org.openrndr.extra.shapes.deform/deform.html)
deforms the current ShapeContour by applying an attraction force toward a given attractor point.
The deformation is influenced by various parameters including strength, falloff, and reference distance,
and adaptively refines the contour where necessary to meet an error tolerance.

In this interactive demo, a circular shape is deformed based on the current mouse position.

![deform-DemoDeformContour01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/deform-DemoDeformContour01Kt.webp)

[source code](src/jvmDemo/kotlin/deform/DemoDeformContour01.kt)

### deform/DemoDeformContour02

An interactive demo of
[ShapeContour.deform](https://orx.openrndr.org/orx-shapes/org.openrndr.extra.shapes.deform/deform.html)
that presents a circular contour and deforms it in real time based on the mouse position.

By clicking the mouse, the temporary deformation becomes permanent, letting you sculpt a 2D shape
by deforming it repeatedly.

![deform-DemoDeformContour02Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/deform-DemoDeformContour02Kt.webp)

[source code](src/jvmDemo/kotlin/deform/DemoDeformContour02.kt)

### deform/DemoDeformSegment01

This demo creates sets of horizontal and vertical line segments, then draws them all deformed
using the current mouse position as the attractor.

![deform-DemoDeformSegment01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/deform-DemoDeformSegment01Kt.webp)

[source code](src/jvmDemo/kotlin/deform/DemoDeformSegment01.kt)

### distort/DemoConvoluteContour

Creates a 1D convolution kernel that amplifies curvature-scale detail on a
discretely sampled closed contour, using a Difference-of-Gaussians (DoG)
band-pass filter.

kernel = identity + amplification * (gaussian(sigmaNarrow) - gaussian(sigmaWide))

Circularly convolving a contour's x/y coordinate sequence with this kernel
pushes each point along the DoG "detail" signal, amplifying curvature at the
spatial scale defined by sigmaNarrow/sigmaWide while leaving the low-frequency
shape and position unchanged (the kernel sums to 1).

@param size          Kernel length. Should be odd so it's centered on a sample;
bumped up by one if even.
@param sigmaNarrow   Std dev of the finer-scale Gaussian.
@param sigmaWide     Std dev of the coarser-scale Gaussian. Should be > sigmaNarrow
for a classic DoG band-pass shape.
@param amplification Strength of enhancement (alpha). 0 = identity (no change),
>0 amplifies curvature at the selected scale, <0 flattens it.
@return DoubleArray of length `size`, centered at index size / 2.

![distort-DemoConvoluteContourKt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/distort-DemoConvoluteContourKt.webp)

[source code](src/jvmDemo/kotlin/distort/DemoConvoluteContour.kt)

### distort/DemoDistortContour01

Animated demonstration on how
[`ShapeContour.distort`](https://orx.openrndr.org/orx-shapes/org.openrndr.extra.shapes.distort/distort.html)
can be used to distort a contour.

The program creates a contour with a 24-point regular star centered on the window.
On every animation frame, the program distorts that contour with sines and cosines of the time in seconds.

![distort-DemoDistortContour01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/distort-DemoDistortContour01Kt.webp)

[source code](src/jvmDemo/kotlin/distort/DemoDistortContour01.kt)

### distort/DemoDistortContour02

A demonstration of `ShapeContour.distort` similar to DemoDistortContour01.

Only the distortion function changes: the points of the star are rotated
around the center of the window. The amount of rotation oscillates
based on the cosine of the current time in seconds, alternating between
a clockwise and a counter-clockwise distortion.

![distort-DemoDistortContour02Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/distort-DemoDistortContour02Kt.webp)

[source code](src/jvmDemo/kotlin/distort/DemoDistortContour02.kt)

### distort/DemoDistortContour04

Demonstrates `RectifiedContour.distort`. The difference between
`RectifiedContour` and `ShapeContour` is that
in rectified contours, the `t` parameter is length-proportional.
With non-rectified contours, the `t` parameter does not always advance
at a constant speed along the contour, but depends on the lengths of the segments.

This demo first creates a circular rectified contour, then a distorted one
based on it by shifting the contour outwards and inwards along the normals
using the cosine of the `t` value, producing 8 "petals". The formula includes
the current time in `seconds`, giving the impression that the shape rotates
in real time, even if what actually happens is that vertices are being pushed
in and out based on time.

The distorted contour is distorted again in a loop, pushing the contours
along the normals. Notice that this time the normals no longer point away
from the center of the window, but away from the "petals", creating
offset copies.

![distort-DemoDistortContour04Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/distort-DemoDistortContour04Kt.webp)

[source code](src/jvmDemo/kotlin/distort/DemoDistortContour04.kt)

### distort/DemoDistortUniformContour01

Demonstrates how to use
[`RectifiedContour.distort`](https://orx.openrndr.org/orx-shapes/org.openrndr.extra.shapes.distort/distort.html)
to distort a contour by writing a function that takes
the normalized `t` value and the `position`, and returns a `Vector2`.

In this example, a circular rectified contour is transformed by adding to the current
position the normal (perpendicular vector) multiplied by an oscillating cosine.
Since the `t` value goes from 0.0 to 1.0, the `cos(t * PI * 14)` expression
increases and decreases 7 times, creating a 7-point rounded star as a result.

![distort-DemoDistortUniformContour01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/distort-DemoDistortUniformContour01Kt.webp)

[source code](src/jvmDemo/kotlin/distort/DemoDistortUniformContour01.kt)

### distort/DemoEnvelopePath3D01

Demonstrates how
[`Path3D.envelope`](https://orx.openrndr.org/orx-shapes/org.openrndr.extra.shapes.distort/envelope.html)
with a [BezierVolume] deforms 3D paths: free-form deformation.

A bundle of coils fills a box. A Bezier volume made with [BezierVolume.fromBox] would leave them as they are; here
every layer of its control points along the length of the box is turned around the axis of the box, further for the
layers further along, by an angle that swings back and forth over time. The coils twist with the volume. The lattice
of control points is drawn too. Drag with the mouse to orbit around.

![distort-DemoEnvelopePath3D01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/distort-DemoEnvelopePath3D01Kt.webp)

[source code](src/jvmDemo/kotlin/distort/DemoEnvelopePath3D01.kt)

### distort/DemoEnvelopePath3D02

Demonstrates how
[`Path3D.envelope`](https://orx.openrndr.org/orx-shapes/org.openrndr.extra.shapes.distort/envelope.html)
with a [BezierPatch3D] lays 3D paths onto a curved surface.

The outlines of the text "ENVELOPE" are turned into 3D paths in the plane of z = 0. Their x and y in the bounds of
the text give the u and v on a Bezier patch whose control points ripple over time, so the text lies on the surface.
A copy of the outlines is lifted off the surface along its normal by giving its points a z: the distance follows
the normal wherever the surface bends. The patch is drawn as a grid of its curves. Drag with the mouse to orbit
around.

![distort-DemoEnvelopePath3D02Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/distort-DemoEnvelopePath3D02Kt.webp)

[source code](src/jvmDemo/kotlin/distort/DemoEnvelopePath3D02.kt)

### distort/DemoEnvelopeShape01

Demonstrates how
[`Shape.envelope`](https://orx.openrndr.org/orx-shapes/org.openrndr.extra.shapes.distort/envelope.html)
transforms a shape by distorting its contours based on a mapping between
a reference rectangle and a target Bézier patch.

The program draws four horizontal and vertical lines from the Bézier patch, which inside the patch
are actually curved. It also draws the shapes contained in the text "WARP", translated to the mouse position,
and mapped from a source Rectangle to a target Bézier patch.

![distort-DemoEnvelopeShape01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/distort-DemoEnvelopeShape01Kt.webp)

[source code](src/jvmDemo/kotlin/distort/DemoEnvelopeShape01.kt)

### distort/DemoWarpContour01

Demonstrates how to [warp](https://orx.openrndr.org/orx-shapes/org.openrndr.extra.shapes.distort/warp.html)
a contour relative to a `base` and `warp` contours.

The warping operation works by finding the nearest position and normal on the `base` contour,
then applying that displacement relative to the `warp` contour.

This interactive program:
- Uses mouse position to create a rectified circle
- Uses a horizontal rectified contour as the warping `base`
- Uses a centered rectified circle as the `warp` contour

Think of the `base` and `warp` contours as source and destination: the circle follows your mouse
and transforms relative to both contours. Horizontal mouse movement moves the warped circle
along the `base` and `warp` contours, while vertical movement changes its distance to both contours.

![distort-DemoWarpContour01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/distort-DemoWarpContour01Kt.webp)

[source code](src/jvmDemo/kotlin/distort/DemoWarpContour01.kt)

### distort/DemoWarpContour02

Advanced demonstration of [warp](https://orx.openrndr.org/orx-shapes/org.openrndr.extra.shapes.distort/warp.html).

Here, a grid of irregularly sized rectangles is created and displayed in gray. The rectangles are
warped using:

- A horizontal rectified contour as the warping `base` (in yellow)
- A deformed pulley as the `warp` contour (in yellow). `adjustContour` is used to slightly rotate the vertices of the
pulley.

The resulting wobbly grid is shown in pink.

![distort-DemoWarpContour02Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/distort-DemoWarpContour02Kt.webp)

[source code](src/jvmDemo/kotlin/distort/DemoWarpContour02.kt)

### distort/DemoWarpPath3D01

Demonstrates how
[`RectifiedPath3D.warp`](https://orx.openrndr.org/orx-shapes/org.openrndr.extra.shapes.distort/warp.html)
moves 3D paths from following one path to following another.

Two coils wind around a straight basis line along x, one close and one wide. The warp path is a curve through
points that move over time. Every point of the coils is found by its nearest point on the basis, its offset there is
measured in the frame of the basis, and it is placed at the same offset in the frame of the warp path at the same
place along it: the coils wind around the moving curve as they wind around the line. Where the curve bends more
tightly than a coil is wide, the coil folds there. Drag with the mouse to orbit around.

![distort-DemoWarpPath3D01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/distort-DemoWarpPath3D01Kt.webp)

[source code](src/jvmDemo/kotlin/distort/DemoWarpPath3D01.kt)

### distort/DemoWarpShape01

A variation of DemoWarpContour01, where
- The base is the same horizontal, rectified contour.
- The warp contour is an ellipse instead of a circle.
- The warped shapes are the ones found in the word "WARP", translated using the mouse position
(instead of using a circular contour at the mouse position).

![distort-DemoWarpShape01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/distort-DemoWarpShape01Kt.webp)

[source code](src/jvmDemo/kotlin/distort/DemoWarpShape01.kt)

### expand/DemoExpand01

Demonstrates [expand](https://orx.openrndr.org/orx-shapes/org.openrndr.extra.shapes.expand/expand.html),
a method that takes a `ShapeContour` and returns an expanded version of it as a `Shape`.

It does this by offsetting the original contour to both sides and connecting both offsets to form a closed shape.

![expand-DemoExpand01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/expand-DemoExpand01Kt.webp)

[source code](src/jvmDemo/kotlin/expand/DemoExpand01.kt)

### expand/DemoExpand02

Demonstrates how `ShapeContour.expand()` behaves with a long complex contour
that results in an expanded `Shape` with sharp turns and overlapping sections.

![expand-DemoExpand02Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/expand-DemoExpand02Kt.webp)

[source code](src/jvmDemo/kotlin/expand/DemoExpand02.kt)

### fit/DemoFitContour01

An interactive demonstration of the
[fitCubicBeziers](https://orx.openrndr.org/orx-shapes/org.openrndr.extra.shapes.fit/fit-cubic-beziers.html) method.
Drag the mouse to add points to a growing contour. `fitCubicBeziers` will convert the
collection of points into a smooth ShapeContour using Bézier curves.

![fit-DemoFitContour01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/fit-DemoFitContour01Kt.webp)

[source code](src/jvmDemo/kotlin/fit/DemoFitContour01.kt)

### fit/DemoFitContour02

A program that lets the user draw animated looping contours. It uses the
[fitCubicBeziers](https://orx.openrndr.org/orx-shapes/org.openrndr.extra.shapes.fit/fit-cubic-beziers.html) method
to create smooth curves out of mouse-drawn gestures.

The line loops get drawn over and over. If their start and end point differ, they will drift out of the window
and appear at the opposite border, like in the 1998
[Yellowtail](https://www.flong.com/archive/projects/yellowtail/index.html) work by Golan Levin.

![fit-DemoFitContour02Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/fit-DemoFitContour02Kt.webp)

[source code](src/jvmDemo/kotlin/fit/DemoFitContour02.kt)

### fit/DemoFitContour03

Applies [fitCubicBeziers] to a collection of points generated via [scatter] and [hilbertOrder],
constructs a [ShapeContour] with the resulting segments, and draws it.

The program also introduces
[segmentByCurvature](https://orx.openrndr.org/orx-shapes/org.openrndr.extra.shapes.segmentation/segment-by-curvature.html)
which returns a list of contours with limited curvature. Those contours are offset inwards and outwards, and displayed.

One more method introduced is
[findLocalMaxima](https://orx.openrndr.org/orx-shapes/org.openrndr.extra.shapes.extrema/find-local-maxima.html),
used in this case to find the locations of maximum curvature, then rendered as small circles.

[rectified] is used to produce contours that can be sampled at regular intervals, regardless of how uneven the
lengths of the original contour were.

![fit-DemoFitContour03Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/fit-DemoFitContour03Kt.webp)

[source code](src/jvmDemo/kotlin/fit/DemoFitContour03.kt)

### frames/DemoFrames01

Demonstrates how to create a 3D path and attach cylinders to it at regular intervals with the correct orientation.

- The path is constructed using the `path3D` builder.
- A rectified copy is created to be able to sample it at equal-length intervals.
- We call the `frames` method on the rectified contour to generate a list with 100 transformation matrices which
make it possible to attach oriented 3D objects at specific locations in the curve.
- We finally use the transformation matrices to draw cylinders along the 3D path.

The orbital camera extension enables interactive 3D view manipulation.

A fixed random seed is used to make sure this demo outputs a specific output. We can delete the
`random` arguments to get a unique result each time the program runs.

![frames-DemoFrames01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/frames-DemoFrames01Kt.webp)

[source code](src/jvmDemo/kotlin/frames/DemoFrames01.kt)

### hobbycurve/DemoHobbyCurve01

Demonstrates how to use the hobbyCurve function to render a smooth closed contour
passing through a predefined set of points.

See Hobby, John. D., “Smooth, Easy to Compute Interpolating Splines”, Discrete and Computational Geometry, 1986, vol. 1

![hobbycurve-DemoHobbyCurve01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/hobbycurve-DemoHobbyCurve01Kt.webp)

[source code](src/jvmDemo/kotlin/hobbycurve/DemoHobbyCurve01.kt)

### hobbycurve/DemoHobbyCurve02

This demo creates a list of random 2D points, finds the alpha shape contour for those points,
and finally makes that contour smooth by calling `hobbyCurve()`.

![hobbycurve-DemoHobbyCurve02Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/hobbycurve-DemoHobbyCurve02Kt.webp)

[source code](src/jvmDemo/kotlin/hobbycurve/DemoHobbyCurve02.kt)

### hobbycurve/DemoHobbyCurve03

This demo shows how the [org.openrndr.shape.ShapeContour]'s method `hobbyCurve()` can be used
to round contours with linear segments.

![hobbycurve-DemoHobbyCurve03Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/hobbycurve-DemoHobbyCurve03Kt.webp)

[source code](src/jvmDemo/kotlin/hobbycurve/DemoHobbyCurve03.kt)

### hobbycurve/DemoHobbyCurve04

Demonstrates the use of the `tensions` argument when creating a Hobby curve.

The program starts by creating a random set of scattered points with enough separation between them.
The points are sorted using `hilbertOrder` to minimize the travel distance when visiting all the points.
Finally, we draw a set of 40 hobby translucent curves using those same points but with varying tensions.

![hobbycurve-DemoHobbyCurve04Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/hobbycurve-DemoHobbyCurve04Kt.webp)

[source code](src/jvmDemo/kotlin/hobbycurve/DemoHobbyCurve04.kt)

### hobbycurve/DemoHobbyCurve05

Demonstrates the creation of a 40 hobby curves with 10 points each.
The control points in all hobby curves are almost identical, varying only
due to a slight increase in one of the arguments of a simplex noise call.

The program shows that minor displacements in control points can have
a large impact in the resulting curve. Notice how in some parts,
all curves travel together, while in other parts the curves separate
in two or three groups.

The bounds of the rectangle containing all contours is used to
center them in the window.

![hobbycurve-DemoHobbyCurve05Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/hobbycurve-DemoHobbyCurve05Kt.webp)

[source code](src/jvmDemo/kotlin/hobbycurve/DemoHobbyCurve05.kt)

### hobbycurve/DemoHobbyCurve3D01

Demonstrates how to use the 3D implementation of the `hobbyCurve` method, to draw a smooth curve passing
through various 3D points in space.

The program first creates a random set of 2D points at least 200 pixels away from the window borders.

Then, on every animation frame, it recreates a 3D hobby curve by giving depth to each 2D point.
The same seed is used for randomness, so the same depths are assigned on every animation frame, although
varying tensions are applied to each segment, based on cosines of the current time in seconds.

Commenting out the camera rotation (`camera.rotate`) reveals how the segment tensions change over time.

The last few lines of the program enable a rotating 3D camera and draw the 3D path.

![hobbycurve-DemoHobbyCurve3D01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/hobbycurve-DemoHobbyCurve3D01Kt.webp)

[source code](src/jvmDemo/kotlin/hobbycurve/DemoHobbyCurve3D01.kt)

### hull/DemoConvexHull01

Demonstrates the use of the `convexHull` method to create convex hulls of a growing set of points.

![hull-DemoConvexHull01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/hull-DemoConvexHull01Kt.webp)

[source code](src/jvmDemo/kotlin/hull/DemoConvexHull01.kt)

### hull/DemoConvexHull02

Demonstrates the use of the `convexHullSet` method to create a convex hull peeling

![hull-DemoConvexHull02Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/hull-DemoConvexHull02Kt.webp)

[source code](src/jvmDemo/kotlin/hull/DemoConvexHull02.kt)

### hull/DemoConvexHull03

Demonstrates the use of the `convexHullSet` method to create a convex hull peeling. Each peel is triangulated using an ear clipping triangulator.

![hull-DemoConvexHull03Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/hull-DemoConvexHull03Kt.webp)

[source code](src/jvmDemo/kotlin/hull/DemoConvexHull03.kt)

### loft/DemoLoftNormals01

Demonstrates the use of the `RectifiedContour.loft()` method.

The program creates a list with random 3D points and uses `hobbyCurve` to
convert them to a `Path3D` and a `PosePath3D`, needed by the `loft()` method.

Next, the program creates a circular cross-section (a RectifiedContour).

The `loft()` method does not produce a mesh or anything drawable, but a
data structure that we can query at (u, v) coordinates to produce a mesh
or another drawable item.

In this case, a list containing `Segment3D` instances is produced.

Finally, the core path and the segments are rendered using an interactive
3D Orbital camera.

![loft-DemoLoftNormals01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/loft-DemoLoftNormals01Kt.webp)

[source code](src/jvmDemo/kotlin/loft/DemoLoftNormals01.kt)

### loft/DemoLoftNormals02

A more advanced `Loft()` demo, which produces unique
cross-sections by rotating an ellipse along the core.

The resulting `Segment3D` are rendered using `BlendMode.ADD`
to make the light of rendered segments accumulate.

![loft-DemoLoftNormals02Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/loft-DemoLoftNormals02Kt.webp)

[source code](src/jvmDemo/kotlin/loft/DemoLoftNormals02.kt)

### medialaxis/DemoMedialAxis01

Medial axes of a few shapes. Gray: the raw approximation given by the internal edges of the constrained
Voronoi diagram of the sampled boundary. Colored: the fitted medial axis branches, one color per branch.

![medialaxis-DemoMedialAxis01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/medialaxis-DemoMedialAxis01Kt.webp)

[source code](src/jvmDemo/kotlin/medialaxis/DemoMedialAxis01.kt)

### metro/DemoMetro01

Metro map style schematization of shapes and open paths. From left to right the number of allowed directions is
2 (rectilinear), 3 (hexilinear), 4 (octilinear) and 6. The top row shows a closed shape, the middle row a noisy
open path, the bottom row the same path simplified further using a segment penalty and the bounds cost.
Gray: the input, colored: the schematized contours.

![metro-DemoMetro01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/metro-DemoMetro01Kt.webp)

[source code](src/jvmDemo/kotlin/metro/DemoMetro01.kt)

### metro/DemoMetro02



![metro-DemoMetro02Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/metro-DemoMetro02Kt.webp)

[source code](src/jvmDemo/kotlin/metro/DemoMetro02.kt)

### offset/DemoOffset01

Demonstrates the use of ShapeContour.offset() with different `SegmentJoin` settings.
The offset distance is animated over time using the cosine of time.

![offset-DemoOffset01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/offset-DemoOffset01Kt.webp)

[source code](src/jvmDemo/kotlin/offset/DemoOffset01.kt)

### operators/DemoRoundCorners01

Demonstrates how to use the `roundCorners` method to round the sharp corners
of a [org.openrndr.shape.ShapeContour] made out of linear segments.

The program creates a regular start with 7 points, then draws 7 variations
of this star with various levels of rounding.

![operators-DemoRoundCorners01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/operators-DemoRoundCorners01Kt.webp)

[source code](src/jvmDemo/kotlin/operators/DemoRoundCorners01.kt)

### operators/DemoRoundCorners02

Demonstrates how, with the current implementation of `roundCorners`, only pairs of consecutive linear segments
are rounded. If one of the segments in the pair is a quadratic or cubic Bezier, no rounding is applied.

The program creates a list with two rectangular contours. In the second of them a vertex is rotated,
causing two segments to become curved.

Next, rounded versions of both contours are stored in a new list.

Finally, all 4 shapes are displayed for comparison.


![operators-DemoRoundCorners02Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/operators-DemoRoundCorners02Kt.webp)

[source code](src/jvmDemo/kotlin/operators/DemoRoundCorners02.kt)

### ordering/DemoHilbertOrder01

Demonstrates the use of the `hilbertOrder` method to sort 2D points in a list of random points.

When drawing the sorted points as a line strip, this line crosses itself fewer times than if the
points were drawn in a random order (sometimes zero crossings, depending on the number and layout of the points).

The Hilbert curve (also known as the Hilbert space-filling curve) is a continuous fractal
space-filling curve first described by the German mathematician David Hilbert in 1891
https://en.wikipedia.org/wiki/Hilbert_curve


![ordering-DemoHilbertOrder01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/ordering-DemoHilbertOrder01Kt.webp)

[source code](src/jvmDemo/kotlin/ordering/DemoHilbertOrder01.kt)

### ordering/DemoHilbertOrder02

Shows the difference between sorting the same random points in 2D (in red) and in 3D (in blue).

To be able to sort the points in 3D, the 2D points are temporarily converted to 3D with 0.0 as the `z` component,
sorted, then converted back to 2D discarding the `z` component.

Try out the alternative `mortonOrder` as well.

Note that the `bits` argument can be either 5 or 16 in 2D, and 5 or 10 in 3D, other values are not supported.

![ordering-DemoHilbertOrder02Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/ordering-DemoHilbertOrder02Kt.webp)

[source code](src/jvmDemo/kotlin/ordering/DemoHilbertOrder02.kt)

### path3d/DemoPath3DProjection

Demonstrates how to convert a 3D path as seen by an [Orbital] camera to a 2D [ShapeContour].

Among other uses, this can be useful when working with pen plotters,
to export a 3D path to an SVG file, or to apply 2D contour post-processing with
[org.openrndr.extra.shapes.adjust.adjustContour].


![path3d-DemoPath3DProjectionKt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/path3d-DemoPath3DProjectionKt.webp)

[source code](src/jvmDemo/kotlin/path3d/DemoPath3DProjection.kt)

### primitives/DemoArc01

Shows how to create an `Arc` centered on the window. The start and end angles of the arc increase 36 degrees
per second, resulting in an animated effect.

The `contour` property of the arc is used for rendering.

The start, mid, and end points of the arc are queried using it's `position()` method
to draw small circles at those locations.


![primitives-DemoArc01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/primitives-DemoArc01Kt.webp)

[source code](src/jvmDemo/kotlin/primitives/DemoArc01.kt)

### primitives/DemoCircleInversion01

Demonstrates how to use a Circle's `invert()` method, to map a point
(in this case, the mouse position) to another point along the same
ray from the center, but at a distance that is inversely proportional
to the original distance.

If the distance from the center of the circle to the point being inverted
is zero, an `IllegalArgumentException` is thrown. Since the mouse position
is rounded to whole numbers, we ensure that exception will not happen by slightly
offsetting the center of the circle.

![primitives-DemoCircleInversion01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/primitives-DemoCircleInversion01Kt.webp)

[source code](src/jvmDemo/kotlin/primitives/DemoCircleInversion01.kt)

### primitives/DemoCircleInversion02

Demonstrates the use of the `Circle`'s `.invertConformal()` method:
a special type of circle inversion that preserves tangency
between circles. If two circles are tangent, their images
under conformal inversion will also be tangent.

The program calculates a moving circle (`mc`) traveling around the
center of the screen.

It then calculates a grid of 10x10 circles covering the window
area. Those circles are inverted using `.invertConformal()`
against `mc`.

This calculation is performed twice: the first pass draws those
grid circles that contain the moving circle's center in black.

The second pass draws grid circles that do not contain the moving
circle's center in white.

![primitives-DemoCircleInversion02Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/primitives-DemoCircleInversion02Kt.webp)

[source code](src/jvmDemo/kotlin/primitives/DemoCircleInversion02.kt)

### primitives/DemoCircleInversion03

Demonstrates one of the implementations of `Circle.invert()`
which takes a `LineSegment` and returns a `Circle`, an `Arc`
or a `LineSegment`.

The program generates 10 evenly spaced vertical line segments
and 10 horizontal line segments. An animated `sub` segment
is calculated using the sine of the current time in seconds.
These `sub` segments are then inverted using
an animated circle moving around the center of the screen.

![primitives-DemoCircleInversion03Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/primitives-DemoCircleInversion03Kt.webp)

[source code](src/jvmDemo/kotlin/primitives/DemoCircleInversion03.kt)

### primitives/DemoNet01

Shows how to create and render a [Net]: a structure
that connects two points with a circle in between,
forming a string-like shape.

The main circle moves following an invisible infinite sign,
formed by a pair of sine functions. The moving circle is connected to
two smaller static circles via a [Net], rendered as a white
contour with a stroke weight 2 pixels wide.

![primitives-DemoNet01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/primitives-DemoNet01Kt.webp)

[source code](src/jvmDemo/kotlin/primitives/DemoNet01.kt)

### primitives/DemoPulley01

Demonstrates how to create and render a [Pulley]: a system defined by two circles
connected by their outer tangents.

![primitives-DemoPulley01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/primitives-DemoPulley01Kt.webp)

[source code](src/jvmDemo/kotlin/primitives/DemoPulley01.kt)

### primitives/DemoRectangleDistribute01

This program demonstrates three Rectangle-related methods:
`uniformSub()`, `distributeHorizontally()` and `alignToVertically()`.

`uniformSub` is used to create a sub Rectangle of the window bounds. By default, its arguments
allow any width and height between 0.0 and 1.0 (full width). In this program we override
the minimum and maximum random widths. `uniformSub` takes a `random` parameter, which
we change only once per second by rounding `seconds` to an integer. This randomizes
the widths every second.

At this point in the program we have a List with 7 random sub rectangles, potentially
overlapping each other. By calling `.distributeHorizontally()` we displace the
rectangles so the horizontal space between them is equal.

Finally, we call `alignToVertically()` with a sine wave of time as an argument, to interpolate
their vertical position between being top-aligned and bottom-aligned.

Try commenting out one or both of the last two function calls to observe the resulting changes.

![primitives-DemoRectangleDistribute01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/primitives-DemoRectangleDistribute01Kt.webp)

[source code](src/jvmDemo/kotlin/primitives/DemoRectangleDistribute01.kt)

### primitives/DemoRectangleFitHorizontally

This program animates two sets of 7 rectangles.

The first set contains vertical rectangles with random widths.
The call to `fitHorizontally()` adjusts the widths of the rectangles
so they cover the available horizontal space, leaving a gutter space
between the shapes. In this demo the gutter space is adjusted based
on the vertical mouse position.
The vertical position of the rectangles is animated between
top-aligned and bottom-aligned using `seconds` and the sine function.

The second set contains horizontal rectangles, their heights are
adjusted using `fitVertically()` to cover the available vertical space,
and are animated horizontally between left-aligned and right-aligned.

![primitives-DemoRectangleFitHorizontallyKt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/primitives-DemoRectangleFitHorizontallyKt.webp)

[source code](src/jvmDemo/kotlin/primitives/DemoRectangleFitHorizontally.kt)

### primitives/DemoRectangleGrid01

Demonstrates the use of `Rectangle.grid()` to produce a list of lists of Rectangles.
When calling `grid()` this demo specifies the number of columns and rows, the horizontal
and vertical margin around the grid, and the horizontal and vertical gutter space
between the grid cells.

The rectangles are rendered with reduced opacity to reveal the overlaps produced
by the negative gutter spaces. A diagonal line is rendered between the top-left
and bottom-right corners of each cell.

![primitives-DemoRectangleGrid01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/primitives-DemoRectangleGrid01Kt.webp)

[source code](src/jvmDemo/kotlin/primitives/DemoRectangleGrid01.kt)

### primitives/DemoRectangleGrid02

Demonstrates the use of the `Rectangle.grid()` method to create Rectangle grids
both with `Double` values to specify cell dimensions, and with `Int` values
to specify cell counts.

The program creates a grid of squares of side 50.0, then maps each resulting
cell to a grid between 1 and 3 columns and rows, then discards half of
the resulting cells by using the `List.filter { }` method.

![primitives-DemoRectangleGrid02Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/primitives-DemoRectangleGrid02Kt.webp)

[source code](src/jvmDemo/kotlin/primitives/DemoRectangleGrid02.kt)

### primitives/DemoRectangleGrid03

Demonstrates the use of the `Rectangle`'s `get()` method,
which can be accessed using the square bracket notation.

`get()` takes two `IntRange` arguments and returns a `Rectangle`
that covers those cell ranges.

This program first creates a grid of rectangles covering the whole
window and renders it with white borders.

Next, it renders five cell ranges in different colors.

![primitives-DemoRectangleGrid03Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/primitives-DemoRectangleGrid03Kt.webp)

[source code](src/jvmDemo/kotlin/primitives/DemoRectangleGrid03.kt)

### primitives/DemoRectangleIntersection01

Demonstrates how to calculate a rectangle-rectangle intersection.


![primitives-DemoRectangleIntersection01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/primitives-DemoRectangleIntersection01Kt.webp)

[source code](src/jvmDemo/kotlin/primitives/DemoRectangleIntersection01.kt)

### primitives/DemoRectangleIrregularGrid01

Demonstrates how to use `Rectangle.irregularGrid()` to create a grid with varying column widths
and row heights. The widths and heights are specified as a list of `Double` each.

The program also demonstrates how to query a `row()` and a `column()` from a `RectangleGrid` instance,
both of which return a `List<Rectangle>`. Both `Rectangle` lists are rendered with translucent
colors, which makes the intersection of the column and the row slightly brighter.


![primitives-DemoRectangleIrregularGrid01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/primitives-DemoRectangleIrregularGrid01Kt.webp)

[source code](src/jvmDemo/kotlin/primitives/DemoRectangleIrregularGrid01.kt)

### primitives/DemoRectangleIrregularGrid02

Demonstrates how to use `Rectangle.irregularGrid()` to create a grid with varying column widths
and row heights. The widths and heights are specified as a list of 13 `Double` values, each
picked randomly between the values 1.0 and 4.0. This produces two types of columns and two
types of rows only: wide ones and narrow ones.

The program also demonstrates how to query a `row()` and a `column()` from a `RectangleGrid` instance,
both of which return a `List<Rectangle>`. Both `Rectangle` lists are rendered with translucent
colors, which makes the intersection of the column and the row slightly brighter.


![primitives-DemoRectangleIrregularGrid02Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/primitives-DemoRectangleIrregularGrid02Kt.webp)

[source code](src/jvmDemo/kotlin/primitives/DemoRectangleIrregularGrid02.kt)

### primitives/DemoRectanglePlace01

Demonstrates the use of the `Rectangle.place()` method which can be used to place rectangles
relative to another rectangle (the drawer bounds in this case).

The program renders a 10x10 grid of rectangles within the bounds of the canvas.
Each rectangle's position is calculated relative to its anchors, filling the entire
canvas with evenly placed items.

The rectangles are drawn using the default white color. The `Rectangle.place()` function is applied to each
rectangle to position them dynamically based on their relative anchor points within the bounding area.

This serves as a demonstration of positioning and rendering shapes in a structured grid layout.

Note that `place()` has `anchor` and `itemAnchor` arguments.
By default `itemAnchor` equals `anchor`.

![primitives-DemoRectanglePlace01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/primitives-DemoRectanglePlace01Kt.webp)

[source code](src/jvmDemo/kotlin/primitives/DemoRectanglePlace01.kt)

### primitives/DemoRegularPolygon

Demonstrates how to use `regularPolygon()` to create regular `ShapeContour`s.
By specifying the number of side the program creates a triangle, a square,
a pentagon, a hexagon, a heptagon and an octagon.

The radius is animated with the cosine of time.

The position is calculated by converting the shape index into columns and rows
(using modulo and the integer division), then mapped to window coordinates.

A continuous rotation is applied to all polygons for an animated effect.


![primitives-DemoRegularPolygonKt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/primitives-DemoRegularPolygonKt.webp)

[source code](src/jvmDemo/kotlin/primitives/DemoRegularPolygon.kt)

### primitives/DemoRegularStar01

Demonstrates the use of `regularStar()` to produce a `ShapeContour`.
The two required radii are calculated using the cosine and the sine of the time in seconds.

In one brief instant, when both radii are equal, the 5-point star is rendered as a Decagon.


![primitives-DemoRegularStar01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/primitives-DemoRegularStar01Kt.webp)

[source code](src/jvmDemo/kotlin/primitives/DemoRegularStar01.kt)

### primitives/DemoRegularStar02

Demonstrates how to create a 12-point regular star, and one approach to filling
the star with a grid of circles: testing whether various Vector2 coordinates are `in` the
`ShapeContour` or not.

![primitives-DemoRegularStar02Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/primitives-DemoRegularStar02Kt.webp)

[source code](src/jvmDemo/kotlin/primitives/DemoRegularStar02.kt)

### primitives/DemoRoundedRectangle01

Demonstrates the use of `RoundedRectangle()` to create a rectangle in which the corners
are rounded by the provided `radius`

The radius is animated between 0.0 and 40.0 using the cosine of the current time in seconds.

![primitives-DemoRoundedRectangle01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/primitives-DemoRoundedRectangle01Kt.webp)

[source code](src/jvmDemo/kotlin/primitives/DemoRoundedRectangle01.kt)

### primitives/DemoRoundedRectangle02

Demonstrates the use of `RoundedRectangle()` to create a rectangle in which the corners
are rounded by four changing `radii`

The radii are animated between 0.0 and 100.0 using the cosine of the current time in seconds
and the corner index, demonstrating that corners can have differing radii.

![primitives-DemoRoundedRectangle02Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/primitives-DemoRoundedRectangle02Kt.webp)

[source code](src/jvmDemo/kotlin/primitives/DemoRoundedRectangle02.kt)

### primitives/DemoSector01

Demonstrates creating and animating `Sector` shapes (pie/pizza slices) that form
a complete circle.

Uses simplex noise to generate smoothly varying random values that control each sector's size.
The sector sizes continuously change while always adding up to 360 degrees (a full circle).
The entire composition slowly rotates over time.

![primitives-DemoSector01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/primitives-DemoSector01Kt.webp)

[source code](src/jvmDemo/kotlin/primitives/DemoSector01.kt)

### primitives/DemoSplit01

Demonstrates how to split a `ShapeContour` into parts using the
`ShapeContour.splitAt` method. The method takes a list of ascending normalized
values that specify where to split the contour.

In addition to the specified T values, closed shapes are also split between
the 0.0 and 1.0 boundary, therefore specifying two T values returns 3 `ShapeContour` instances

![primitives-DemoSplit01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/primitives-DemoSplit01Kt.webp)

[source code](src/jvmDemo/kotlin/primitives/DemoSplit01.kt)

### primitives/DemoTear01

Demonstrates the use of `Tear()` to create drop-like shapes out of a Vector2 point and a Circle.

![primitives-DemoTear01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/primitives-DemoTear01Kt.webp)

[source code](src/jvmDemo/kotlin/primitives/DemoTear01.kt)

### primitives/DemoTear02

Demonstrates the use of `Tear()` to create drop-like shapes out of a Vector2 point and a Circle.

The tear locations are calculated using the `Rectangle.scatter()` function. Locations near the
center of the window are filtered out.

The radii of each tear is randomly chosen between three values. The orientation of each tear
is calculated by getting the normalized difference between the tear and the center of the window,
making them look as being emitted at the center of the window.

![primitives-DemoTear02Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/primitives-DemoTear02Kt.webp)

[source code](src/jvmDemo/kotlin/primitives/DemoTear02.kt)

### rectify/DemoRectifiedContour01

Demonstrates how calling `ShapeContour.position(t)` and `RectifiedContour.position(t)`
return different values.

The program creates a random hobbyCurve `ShapeContour` and a `RectifiedContour` based on it.
Then animates a point traveling on each of them, by querying `.position(t)` and increasing
`t` at a constant speed.

Observing the animation reveals that with `ShapeContour` the moving point moves faster or slower
depending on the length of the contour's segments, but with `RectifiedContour` the speed is constant.

Use `RectifiedContour` when you need to evenly distribute points along a contour, or for smooth
animations along the contour, and `ShapeContour` by default or when performance is essential.

![rectify-DemoRectifiedContour01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/rectify-DemoRectifiedContour01Kt.webp)

[source code](src/jvmDemo/kotlin/rectify/DemoRectifiedContour01.kt)

### rectify/DemoRectifiedContour02

Demonstrates how calling `ShapeContour.position(t)` and `RectifiedContour.position(t)`
returns different values for the same `t`, and how a sub-contour with a fixed `t`-length
(0.01 in this case), returns longer and shorter contours depending on the position
along a `ShapeContour`, but constant length contours for `RectifiedContour`.

![rectify-DemoRectifiedContour02Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/rectify-DemoRectifiedContour02Kt.webp)

[source code](src/jvmDemo/kotlin/rectify/DemoRectifiedContour02.kt)

### rectify/DemoRectifiedContour03

Demonstrates how to query a hobby contour at regular intervals and draw
100 evenly spaced circles on it.


![rectify-DemoRectifiedContour03Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/rectify-DemoRectifiedContour03Kt.webp)

[source code](src/jvmDemo/kotlin/rectify/DemoRectifiedContour03.kt)

### rectify/DemoRectifiedContour04

Demonstrates the use of `RectifiedContour.position()` and
`RectifiedContour.normal()`.

The program creates a circle out of 5 Polar points with a fixed radius
but a slightly randomized theta value. This results in a circle with
varying segment lengths.

If we use `Circle` to create a circular contour, the contour contains
4 segments of equal length and 4 points evenly spaced. The
difference between `ShapeContour` and `RectifiedContour` is not
obvious in this case.

When the points are not evenly distributed like with the hobby curve
below, commenting out `.rectified()` will reveal how the two
approaches result in different arrangements.


![rectify-DemoRectifiedContour04Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/rectify-DemoRectifiedContour04Kt.webp)

[source code](src/jvmDemo/kotlin/rectify/DemoRectifiedContour04.kt)

### rectify/DemoRectifiedPath3D01

Demonstrates the 3D equivalents of `ShapeContour` and `RectifiedContour`:
`Path3D` and `RectifiedPath3D`.

The program creates a `Path3D` starting at the 3D origin and then adds ten 3D segments
with a position and two control points each. The random points are picked from
a 3D space, in the space between a sphere of radius 1.0 and a sphere of radius 10.0.
The segments in this 3D path are not of equal length.

The 3D path is then rectified, and sampled at 500 equally spaced locations, and a
small sphere drawn at those locations.

Try commenting out `.rectified(0.01, 100.0)` to observe the difference it makes.

![rectify-DemoRectifiedPath3D01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/rectify-DemoRectifiedPath3D01Kt.webp)

[source code](src/jvmDemo/kotlin/rectify/DemoRectifiedPath3D01.kt)

### smoothnormal/DemoSmoothNormal01

Interactive demonstration of
[RectifiedContour.smoothNormalLinear(t, radius)](https://orx.openrndr.org/orx-shapes/org.openrndr.extra.shapes.smoothnormal/smooth-normal-linear.html),
an alternative to `RectifiedContour.normal(t)`.

The vertical mouse position controls the applied `radius`: 0.0 at the top and 50.0 at the bottom.
We choose a maximum radius of 50.0 because that's half the side of the base rectangle. To see what the result
would look like when using just `.normal(t)`, move the mouse pointer all the way to the top to make the `radius` 0.0.

The program creates 64 segments pointing out from the base rectangle and
10 contours offset outwards.

The position of the segments and the curvature of the contours varies depending on the applied radius.

See [distortUniform](https://orx.openrndr.org/orx-shapes/org.openrndr.extra.shapes.distort/distort-uniform.html).
See [RectifiedContour.smoothNormalAngular](https://orx.openrndr.org/orx-shapes/org.openrndr.extra.shapes.smoothnormal/smooth-normal-angular.html)

![smoothnormal-DemoSmoothNormal01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/smoothnormal-DemoSmoothNormal01Kt.webp)

[source code](src/jvmDemo/kotlin/smoothnormal/DemoSmoothNormal01.kt)

### splines/DemoCurveMethods01

Compares the methods in orx-shapes that create a smooth closed curve from a list of points.

Random points are generated in the first tile, at least 25 pixels apart, and sorted
by angle around the center of the tile, to avoid self-intersections. The same points, moved
to each of the other tiles, are then turned into curves using a different method per tile.

Notice how some curves stay close to the polygon, while others swing
wider to keep their curvature smooth. Curves that leave their tile are clipped.
Curves through the points: Hobby, Catmull-Rom, B-spline, Kochanek-Bartels,
circle spline, clothoids, elastica, minimum variation, κ-curve, PH quintics.
Curves made of circular arcs: arcer and biarcs.
Note that when the number of points is even, the `arcer` curve sometimes has a kink at the
first point: each of its arcs mirrors its entry direction in its chord, and with an even
number of arcs no start direction makes the curve arrive back in that same direction,
unless the points happen to allow it.
Curves that do not pass through the points: Chaikin smoothing.
Curves that keep the straight lines and round the corners: fillet corners.

Click the mouse to generate a new set of points.

![splines-DemoCurveMethods01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/splines-DemoCurveMethods01Kt.webp)

[source code](src/jvmDemo/kotlin/splines/DemoCurveMethods01.kt)

### text/DemoText01

Demonstrates how to create vector-based shapes based on a font face file, a text and a size.

Try to zoom and pan with the 2D camera to verify that the text is actually rendered as vectors.

[shapesFromText] returns a `List<Shape>`, where each letter is an element in that list,
making it possible to style or manipulate each letter independently.


![text-DemoText01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/text-DemoText01Kt.webp)

[source code](src/jvmDemo/kotlin/text/DemoText01.kt)

### tunni/DemoTunniAdjuster01

Demonstrates how to use `adjustContour` in combination of
`ContourAdjusterEdge.withTunniLine()`.

Tunni lines are a concept devised by Eduardo Tunni and Fontlab Ltd.,
described at https://github.com/OliverLeenders/Tunni-Lines

This program creates a circular contour `c` and renders it in pink for reference.

Then uses `adjustContour` to alter the 4 edges of that contour, shifting their
control points outwards and inwards along the normal using `withTunniLine()`
and the cosine of the current time in seconds, then renders the resulting deformed contour.

![tunni-DemoTunniAdjuster01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/tunni-DemoTunniAdjuster01Kt.webp)

[source code](src/jvmDemo/kotlin/tunni/DemoTunniAdjuster01.kt)

### tunni/DemoTunniPoint01

Demonstrates how to use `Segment2D.withTunniLine()` and how to visualize
Tunni points.

Tunni lines are a concept devised by Eduardo Tunni and Fontlab Ltd.,
described at https://github.com/OliverLeenders/Tunni-Lines

This program creates a circular contour `c`, then processes each of
its four segments one by one: it visualizes their Tunni point,
draws the segment's control points as a line and
finally draws a copy of the segment with its control points
altered with `withTunniLine()` along the segment's normal.

![tunni-DemoTunniPoint01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/tunni-DemoTunniPoint01Kt.webp)

[source code](src/jvmDemo/kotlin/tunni/DemoTunniPoint01.kt)

### utilities/DemoShift01



![utilities-DemoShift01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shapes/images/utilities-DemoShift01Kt.webp)

[source code](src/jvmDemo/kotlin/utilities/DemoShift01.kt)
