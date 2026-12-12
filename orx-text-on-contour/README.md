# orx-text-on-contour

Write texts on contours.

Places text along a `ShapeContour`, such as a circle, a curve or the outline of a shape, with every
glyph rotated to follow the contour. Text can follow a single contour or flow across several,
and it can also be placed along a 3D path and extruded into solid letters.

## Usage

### Styled text on a contour

`slugTextOnContour` shapes the text and draws its glyphs from their outlines, so it supports
every font feature and every `TextStyle` setting of
[orx-text-writer](../orx-text-writer/). It needs the boundary drawer of the drawer and a glyph map
that caches the outlines of the glyphs. Create the glyph map once:

```kotlin
program {
    val face = loadFace("data/fonts/default.otf").withSize(32.0)
    val glyphMap = BoundaryGlyphMap(drawer.boundaryDrawer.createMap())
    val circle = Circle(drawer.bounds.center, 200.0).contour.rectified()

    extend {
        slugTextOnContour(
            drawer, drawer.boundaryDrawer, glyphMap,
            TextStyle.Defaults.copy(face = face),
            listOf(TextSpan("The wheels of the bus go round and round.", null)),
            circle,
            startT = seconds * 0.05
        )
    }
}
```

`startT` is where the text starts, as a fraction of the contour's length. On a closed contour,
text that is longer than the contour continues at its start. `baselineOffset` moves the
text away from the contour, towards its ascenders for positive values. The spacing of the glyphs is
measured on that offset line, so text keeps its natural spacing on both the inside and the outside
of a bend.

The ascenders of the text point to the left of the contour's direction, so text stands upright on
a contour that runs from left to right. Use `contour.reversed` to put the text on the other side
of a contour.

### Text flowing across contours

`slugTextOnContours` treats every contour as a line of a paragraph. Lines are broken with the
Knuth-Plass algorithm, and text that does not fit on one contour continues on the next. With
`justify = true`, every line except the last fills its contour:

```kotlin
val rings = (0 until 6).map { Circle(drawer.bounds.center, 330.0 - it * 40.0).contour.rectified() }

slugTextOnContours(
    drawer, drawer.boundaryDrawer, glyphMap,
    TextStyle.Defaults.copy(face = face, justify = true),
    spans, rings
)
```

When the text does not need every contour, `verticalAlign` in the style chooses which contours it
uses: 0.0 starts at the first contour, 1.0 ends at the last.

### Laying out text without drawing it

Both functions are built on `layoutTextOnContour` from orx-text-writer, which only computes where
every glyph goes. Use it to keep the glyphs in a `SlugTextDrawer`, or to get more control over the
placement:

```kotlin
val layout = layoutTextOnContour(
    spans,
    ContourBaseline(contour, offset = 10.0),
    TextStyle.Defaults.copy(face = face),
    startDistance = contour.length / 2.0,
    anchor = 0.5,                    // center the text on startDistance
    overflow = ContourOverflow.HIDE, // leave out glyphs that run off the contour
    pivot = GlyphPivot.MIDDLE        // rotate glyphs around the middle of their advance, as in SVG
)

val text = SlugTextDrawer()
text.addGlyphs(layout)
```

Here positions are distances along the contour instead of fractions of its length.
`ContourOverflow.WRAP` (the default) continues on a closed contour, `CLAMP` piles glyphs up at the
ends, and `HIDE` leaves them out. The optional `shifts` argument moves the text of every span
along and across the contour, like the `dx` and `dy` attributes of SVG text. `layout.end` is the
distance where the text ends, where text that continues it can start.

### Text along a 3D path

`layoutTextOnPath3D` places text along a `Path3D`. Glyphs follow the frames of the path, which start
with their y-axis along `up` and turn as little as possible, so the text runs along the path without
twisting. Draw the glyphs with a `SlugTextDrawer`:

```kotlin
val helix = List(49) { i -> Vector3(cos(-i * PI / 8) * 6.0, i * 0.25 - 6.0, sin(-i * PI / 8) * 6.0) }
    .catmullRom(0.5, false).toPath3D()

// the face at 16 points, scaled to one unit
val style = TextStyle.Defaults.copy(face = face, sizeInEm = 1.0 / 16.0)
val layout = layoutTextOnPath3D(listOf(TextSpan("Text along a helix", null)), helix, style = style)

val text = SlugTextDrawer()
text.addGlyphs(layout)
```

Text is measured in the units of the path, so scale it down with `sizeInEm` to fit a 3D scene.

### Solid letters

`extrudeText` turns a layout into a 3D mesh, with the holes of letters like o and e cut out. Each
glyph is extruded along the z-axis of its own placement. It works inside `buildTriangleMesh` from
orx-mesh-generators, on a layout from `layoutTextOnContour` or `layoutTextOnPath3D`, or on the lines
returned by `typesetText`:

```kotlin
val mesh = buildTriangleMesh { extrudeText(layout, depth = 0.3) }

extend {
    drawer.vertexBuffer(mesh, DrawPrimitive.TRIANGLES)
}
```

### Bitmap text

`drawer.textOnContour(text, contour)` is the simplest way to place text on a contour. It draws
with the drawer's `fontMap`, set with `loadFont`, without text shaping or styles. Glyphs that run
past the end of the contour are left out. The optional `offsetX` is the distance along the contour
where the text starts:

```kotlin
drawer.fontMap = loadFont("data/fonts/default.otf", 32.0)
drawer.textOnContour("The wheels of the bus go round and round.", circle)
```

<!-- __demos__ -->
## Demos
### DemoExtrudedText01

Demonstrates [extrudeText]: solid letters from a text layout, here text along a helix laid out by
[layoutTextOnPath3D]. Every glyph is filled, with the holes of letters cut out, and extruded along the z-axis of its
placement, 0.3 units deep and centered on the path. Drag with the mouse to orbit around.

![DemoExtrudedText01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-text-on-contour/images/DemoExtrudedText01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoExtrudedText01.kt)

### DemoSlugTextOnContour01

Demo Functionality includes:
- Loading and applying a specific font (`IBMPlexMono-Regular`) with a size of 32.0.
- Creating a circular contour at the center of the screen with a radius of 200.0.
- Rendering text along the rectified circle's contour.
- Offsetting text positions, enabling repeated text rendering along the same contour.

![DemoSlugTextOnContour01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-text-on-contour/images/DemoSlugTextOnContour01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoSlugTextOnContour01.kt)

### DemoSlugTextOnContour02

Demo Functionality includes:
- Placing text on a circular contour with different baseline offsets.
- A positive offset moves the text away from the contour towards its ascenders, a negative offset moves it the
other way. Glyph spacing is measured on the offset baseline, so the text keeps its natural spacing.
- A superscript placed with [TextStyle.baselineShiftInEm].

![DemoSlugTextOnContour02Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-text-on-contour/images/DemoSlugTextOnContour02Kt.webp)

[source code](src/jvmDemo/kotlin/DemoSlugTextOnContour02.kt)

### DemoSlugTextOnContours01

Demo Functionality includes:
- Loading and applying a specific font (`IBMPlexMono-Regular`).
- Creating a series of concentric circular contours.
- Typesetting a text such that it overflows from one contour to the next.

![DemoSlugTextOnContours01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-text-on-contour/images/DemoSlugTextOnContours01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoSlugTextOnContours01.kt)

### DemoSlugTextOnContours02

Demo Functionality includes:
- Typesetting right-to-left Arabic text (Article 1 of the Universal Declaration of Human Rights)
such that it overflows from one wavy contour to the next.
- Using [Direction.RIGHT_TO_LEFT] to lay out the words of every line from right to left.

![DemoSlugTextOnContours02Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-text-on-contour/images/DemoSlugTextOnContours02Kt.webp)

[source code](src/jvmDemo/kotlin/DemoSlugTextOnContours02.kt)

### DemoTextOnContour01

Demo Functionality includes:
- Loading and applying a specific font (`IBMPlexMono-Regular`) with a size of 32.0.
- Creating a circular contour at the center of the screen with a radius of 200.0.
- Rendering text along the rectified circle's contour.
- Offsetting text positions, enabling repeated text rendering along the same contour.

![DemoTextOnContour01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-text-on-contour/images/DemoTextOnContour01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoTextOnContour01.kt)

### DemoTextOnPath3D01

Demonstrates [layoutTextOnPath3D]: text along a 3D path, here a helix, the 3D counterpart of text on a contour.

Every glyph gets a transform that places its outline in the frame of the path where it stands, the frames of
PosePath3D, which start with their y-axis up and turn as little as possible, so the text runs along the helix
without twisting. The text is drawn with a [SlugTextDrawer] from the glyphs of the layout, and slides along the
path over time. Drag with the mouse to orbit around.

![DemoTextOnPath3D01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-text-on-contour/images/DemoTextOnPath3D01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoTextOnPath3D01.kt)
