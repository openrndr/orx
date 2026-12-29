# orx-processing

Convert vectors and shapes between [Processing](https://processing.org) and OPENRNDR.

Use it to call a Processing library from an OPENRNDR program, or an ORX from Processing. It comes with Processing's core library.

## Vectors

```kotlin
import org.openrndr.extra.processing.toPVector
import org.openrndr.extra.processing.toVector2
import org.openrndr.extra.processing.toVector3

val pv2 = Vector2(10.0, 20.0).toPVector()
val pv3 = Vector3.ONE.toPVector()
val v2 = pv2.toVector2()
val v3 = pv2.toVector3()
```

You can also write `PVector(Vector3.UNIT_X)`.

A `PVector` holds floats and OPENRNDR uses doubles, so expect a value to come back slightly different
after a round trip.

## Shapes

You can create a PShape from a `ShapeContour`, a `Shape` or a list of shapes. Lines and curves
stay what they are, and so do holes. A list becomes a `PShape` group with a child for each shape.

```kotlin
import org.openrndr.extra.processing.PShape
import org.openrndr.extra.processing.toShape

val ps = PShape(Circle(200.0, 200.0, 100.0).shape)
```

In the other direction there's `toShape()`, or `toShapeContours()` if you'd rather have the separate
contours. A group ends up as one `Shape` with the contours of all its children.

```kotlin
val shape = ps.toShape()
extend {
    drawer.shape(shape)
}
```

This also works for shapes you build in the Processing way. `vertex`, `quadraticVertex` and `bezierVertex` accept
`Vector2` arguments, and `fill` and `stroke` a `ColorRGBa`:

```kotlin
val ps = PShape(PShape.PATH)
ps.beginShape()
ps.fill(ColorRGBa.PINK)
ps.vertex(Vector2(100.0, 100.0))
ps.vertex(Vector2(300.0, 100.0))
ps.bezierVertex(Vector2(400.0, 200.0), Vector2(400.0, 300.0), Vector2(300.0, 400.0))
ps.endShape(PConstants.CLOSE)
```

## What doesn't convert

Only the geometry is converted. Set the fill and stroke on the OPENRNDR side.

Transformations are ignored. If you called `translate`, `rotate` or `scale` on a `PShape`, the result is where the
shape was before. Transform the OPENRNDR shape instead.

Of the shapes made with `createShape(kind, ...)`, `LINE`, `TRIANGLE` and `QUAD` work but `RECT`, `ELLIPSE` and `ARC` are not supported, and that includes rectangles and circles in an SVG file loaded with Processing.

Shapes made of triangles, like `beginShape(TRIANGLES)`, don't fail but turn into one long polygon.

## Processing Geometry Suite

[PGS](https://github.com/micycle1/PGS) is a large collection of 2D geometry algorithms for Processing, all based
on `PShape`, which makes it a good match for this module. It needs a few extra repositories and
dependencies. You'll find those in a comment in [build.gradle.kts](build.gradle.kts), and there's an
example in [DemoPGS01.kt](src/demo/kotlin/DemoPGS01.kt), which is commented out as well.

<!-- __demos__ -->
## Demos
### DemoPShape01

Demonstrates how to construct a Processing `PShape` out of an OPENRNDR
`Shape` instance, and how to convert a `PShape` back into a `Shape.

The program renders a rectangular `Shape` after converting to PShape and back.


![DemoPShape01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-jvm/orx-processing/images/DemoPShape01Kt.webp)

[source code](src/demo/kotlin/DemoPShape01.kt)

### DemoPShape02

Demonstrates how to convert a `ShapeContour` into a Processing
`PShape`, then converts the `PShape` to a `Shape`.

The program renders both the original `ShapeContour` and
the resulting `Shape` after being a `PShape`.

Both elements are rendered with translucency and a slight offset
so they can be visually compared.

![DemoPShape02Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-jvm/orx-processing/images/DemoPShape02Kt.webp)

[source code](src/demo/kotlin/DemoPShape02.kt)

### DemoPShape03

Demonstrates how to convert a `Shape` with multiple `ShapeContour`s
(an outer contour and two holes) into a Processing `PShape`,
then converts it back to a `Shape`.

The program renders both the original `Shape` and
the resulting `Shape` with translucency and a slight offset
so they can be visually compared.

![DemoPShape03Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-jvm/orx-processing/images/DemoPShape03Kt.webp)

[source code](src/demo/kotlin/DemoPShape03.kt)

### DemoPShape04

Demonstrates how to convert a `ShapeContour` into a Processing
`PShape`, then converts the `PShape` to a `Shape`.

The program creates a `ShapeContour` with quadratic, cubic, and straight segments.

Both elements are rendered with translucency and a slight offset
so they can be visually compared.

![DemoPShape04Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-jvm/orx-processing/images/DemoPShape04Kt.webp)

[source code](src/demo/kotlin/DemoPShape04.kt)

### DemoPShape06

Demonstrates that a `Shape` can be converted to a
`PShape` and back to a `Shape` while maintaining
its looks.

![DemoPShape06Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-jvm/orx-processing/images/DemoPShape06Kt.webp)

[source code](src/demo/kotlin/DemoPShape06.kt)
