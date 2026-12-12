# orx-text-writer

Write texts with layouts.

The module offers two ways to set text:

- **Text drawers** (`SlugTextDrawer`, `VectorTextDrawer`) typeset styled text into boxes or
  arbitrary shapes. Text is shaped by the text shaping driver, so ligatures, kerning and complex
  scripts such as Arabic come out right. Lines are broken with the Knuth-Plass algorithm, as in
  TeX, and can be justified and hyphenated automatically. Mixed left-to-right and right-to-left text
  is ordered correctly. `SlugTextDrawer` draws glyphs from their outlines, so text stays sharp at
  any scale.
- **`TextWriter`** is the older, simpler API. It writes text with the drawer's `fontMap` into a box,
  wrapping words and truncating with an ellipsis. Find more examples
  [in the guide](https://guide.openrndr.org/drawing/text.html#advanced-text-rendering).

### Bitmap or vector

The two approaches differ in how glyphs are stored. `loadFont("font.ttf", 24.0)`, used by
`TextWriter`, rasterizes every glyph once at that size into a texture, a `FontImageMap`, and then
draws text as small images. It is cheap and fast, and it suits text drawn at its loaded size, like
labels and debug output. But the glyphs are only pixels: scaled up or zoomed into they turn blurry,
and a different size means loading the font again.

`loadFace("font.ttf")`, used by the text drawers, keeps the outlines of the glyphs as curves:

- `SlugTextDrawer` renders those outlines directly on the GPU, so text stays sharp at any size,
  zoom or 3D transformation, and one face serves every size.
- `VectorTextDrawer` hands the outlines over as `Shape`s. They can be exported to SVG for pen
  plotters and laser cutters, and queried like any contour: positions, normals, lengths,
  intersections or offsets.

Outlines take more work to set up and draw than a texture of glyphs, so for a lot of small text
that never changes size, the bitmap approach can still be the faster choice.

## Text drawers

Load a face, create a `SlugTextDrawer`, add text into a box, and draw it every frame:

```kotlin
program {
    val face = loadFace("data/fonts/default.otf").withSize(24.0)
    val box = Rectangle(40.0, 40.0, 300.0, 400.0)

    val text = SlugTextDrawer()
    text.style = TextStyle.Defaults.copy(face = face)
    text.addText("Lorem ipsum dolor sit amet, consectetur adipiscing elit.", box)

    extend {
        text.draw(drawer)
    }
}
```

Text that does not fit in the box is left out. A text drawer keeps everything that is added to it
until `clear()` is called. Add static text once, outside `extend`. For text that changes, call
`clear()` and add it again every frame.

### Styles

A `TextStyle` holds the font face and every setting of the text. All its properties are optional:
a property that is `null` is taken from the style underneath. `textDrawer.style` is the bottom of
that cascade, and the `style` argument of `addText` is applied on top of it. Start from
`TextStyle.Defaults`, which sets everything except the face:

```kotlin
text.style = TextStyle.Defaults.copy(face = face, lineHeightInEm = 1.2)

// centered in the box, in pink
text.addText(message, box, TextStyle(horizontalAlign = 0.5, verticalAlign = 0.5, fill = ColorRGBa.PINK))
```

Sizes and spacings are given in em, relative to the size the face was loaded with:

| property                                    | effect                                                                           |
|---------------------------------------------|----------------------------------------------------------------------------------|
| `face`                                      | the font face, loaded with `loadFace(...).withSize(size)`                        |
| `sizeInEm`                                  | the size, as a factor of the size of the face                                    |
| `lineHeightInEm`                            | the line height, as a factor of the face's line height                           |
| `horizontalAlign`, `verticalAlign`          | 0.0 aligns to the left or top of the box, 0.5 to the center, 1.0 to the right or bottom |
| `justify`                                   | stretches the spaces so that every line except the last fills the box            |
| `characterSpacingInEm`, `wordSpacingInEm`   | extra space after every character or every space, like CSS `letter-spacing` and `word-spacing` |
| `textWidthFactor`                           | stretches glyphs horizontally                                                    |
| `baselineShiftInEm`                         | moves text up (positive) or down (negative), for superscripts and subscripts     |
| `fill`, `stroke`, `strokeWeight`, `strokeMode` | the colors of the glyphs and their outlines; `StrokeMode` strokes centered on the outline, inside it, outside it, or erodes the glyph |
| `features`                                  | OpenType features passed to the shaper, such as `ShapeFeature("smcp", 1)`        |
| `direction`, `language`, `hyphenate`        | see [Right-to-left text](#right-to-left-text) and [Justification and hyphenation](#justification-and-hyphenation) |

### Mixing styles

Text is passed as a list of `TextSpan`s, each a piece of text with its own style. The spans are
shaped and broken into lines as one paragraph. `composeText` builds that list with a small DSL:

```kotlin
val spans = composeText(TextStyle(face = face)) {
    text("The formula for water is H")
    span("2") {
        sizeInEm = 0.5
        baselineShiftInEm = -0.25
    }
    text("O. ")
    styled {
        fill = ColorRGBa.PINK
        line("This sentence is pink.")
    }
}
text.addText(spans, listOf(box))
```

The style passed to `composeText` is the starting style. Inside the block, setting a property like
`fill` or `sizeInEm` changes the style of the text that follows. `span` and
`styled` change it only inside their block. `line` adds a line break after its text.

### Flowing text into boxes and shapes

`addText` accepts a list of boxes: text that does not fit in one box continues in the next, like
columns in a newspaper. It also accepts a list of `Shape`s. Each shape is filled from top to bottom.
Where a shape has a hole or a concave part, a line is split in two and continues on the other side:

```kotlin
val ring = difference(Circle(250.0, 250.0, 220.0).shape, Circle(250.0, 250.0, 90.0).shape)
text.addText(spans, listOf(ring, Rectangle(400.0, 400.0, 300.0, 300.0).shape))
```

### Justification and hyphenation

Lines are broken by considering the whole paragraph at once, which avoids loose lines followed by
tight ones. Justified text looks best when long words can be hyphenated. Set the `language` of the
text to hyphenate it automatically:

```kotlin
text.style = TextStyle.Defaults.copy(face = face, justify = true, language = "en")
```

The hyphenation patterns are those of TeX (from hyph-utf8), and 73 pattern sets are included.
Language tags like `en`, `en-GB`, `de`, `de-CH` or `nl` are recognized; `en` uses American English
patterns and `de` the reformed German orthography. Set `hyphenate = false` to keep
a language without hyphenating. Words that already contain soft hyphens (`­`) are not
hyphenated automatically.

The hyphenator can also be used on its own. `hyphenate(text, "en")` returns the text with soft
hyphens inserted, and `Hyphenator.forLanguage("nl")?.hyphenationPoints(word)` returns the positions
where a word can be broken. Patterns for Czech, Hungarian, Armenian, Indonesian, Latvian,
Macedonian, Romanian and Cyrillic Serbian are not included because of their licences.

### Right-to-left text

Set `direction = Direction.RIGHT_TO_LEFT` for Arabic or Hebrew text. Words and numbers in the other
direction keep their own reading order within a line. Alignment doesn't follow the direction:
0.0 is always the left edge, so set `horizontalAlign = 1.0` to align right-to-left text to the right. `TextStyle.Defaults` sets every paragraph left-to-right. To take the direction of
every paragraph from its first strong character instead, use `TextStyle.Defaults.copy(direction = null)`.
A span can't reset `direction` to `null`, since `null` means "inherit".

### Glyph outlines as shapes

`VectorTextDrawer` typesets text the same way, but produces the outline of every glyph as a
`Shape`. The outlines can be exported to SVG, offset, used as clip masks, or sampled for
generative work:

```kotlin
val vector = VectorTextDrawer()
vector.style = TextStyle.Defaults.copy(face = face)
vector.addText("Outlines", drawer.bounds)

val shapes = vector.shapes // one Shape per glyph, in drawer coordinates
```

`vector.draw(drawer)` draws the shapes with the fill and stroke of their style. It does not support
`strokeMode`: strokes are always centered.

### Typesetting without drawing

`typesetText(spans, boxes, style)` only computes where every glyph goes. It returns a
`TypesetLine` for every line, each holding a list of `TypesetGlyph`s with a face, a glyph index
and a position. `typesetLine(face, text, position)` sets a single line without line breaking. Use
the glyphs to measure text or to animate glyphs individually, then pass them to
`SlugTextDrawer.addGlyphs`. One overload takes a function that returns the transform of every
glyph:

```kotlin
val glyphs = typesetText(spans, listOf(box)).flatMap { it.glyphs }
text.addGlyphs(glyphs) { glyph ->
    glyph.transform() * transform { rotate(Vector3.UNIT_Z, sin(seconds + glyph.position.x * 0.01) * 10.0) }
}
```

`layoutTextOnContour` places text along a contour. See
[orx-text-on-contour](../orx-text-on-contour/) for text on contours and 3D paths.

### Math

`parseMathML` reads a formula written in presentation MathML, and `layoutMath` lays it out with
the OpenType MATH table of a math font, such as STIX Two Math. Fractions, radicals, scripts and
limits are supported, and fences stretch to fit their content. The result holds glyphs, drawn with
a `SlugTextDrawer`, and rules (the bars of fractions and radicals), drawn as rectangles:

```kotlin
val formula = parseMathML("<math><mfrac><mi>a</mi><mn>2</mn></mfrac></math>")
val layout = layoutMath(formula, mathFace, origin = Vector2(40.0, 100.0))
text.addGlyphs(layout.glyphs)

extend {
    drawer.rectangles(layout.rules)
    text.draw(drawer)
}
```

### Fonts

`Fonts` is a registry that maps font family names to font files, matched by weight and style as in
CSS. Compositions and user interfaces use it to find fonts by name. `FontFaces` loads every font
file once per size, so that everything drawing text with the same font shares its glyphs.

## TextWriter

`TextWriter` writes text with the `fontMap` of the drawer. Call `writer { }` inside `extend`, set
a `box` and write text. Words wrap at the edge of the box, and text that does not fit in it ends
with an ellipsis:

```kotlin
extend {
    drawer.fontMap = loadFont("data/fonts/default.otf", 24.0)
    writer {
        box = Rectangle(40.0, 40.0, 300.0, 200.0)
        style.horizontalAlign = 0.5 // centered
        style.verticalAlign = 0.5
        text("Text wraps at the edges of the box.")
    }
}
```

`newLine()` and `move(x, y)` move the cursor. `style.leading` adds space between lines,
`style.tracking` adds space between characters, and `style.ellipsis` sets the string that marks
truncated text (`null` to disable it). `newLine()` can't be used while `verticalAlign` is set.
`text(..., visible = false)` lays out text without drawing it. The positions are then available in
`glyphOutput`, for drawing the glyphs with effects of your own, and `textWidth(text)` measures a
string.

The `TextWriter` class was previously called `Writer`.

_The code in `orx-text-writer` was previously found under `openrndr-draw` in the `openrndr` repository._
<!-- __demos__ -->
## Demos
- [DemoGlyphOutput01](#demoglyphoutput01)
- [DemoTextBreaker01](#demotextbreaker01)
- DemoTextWriter [01](#demotextwriter01), [02](#demotextwriter02), [03](#demotextwriter03)
- **math**
  - [DemoMath01](#mathdemomath01)
- **slug**
  - DemoSlugTextDrawer [01](#slugdemoslugtextdrawer01), [02](#slugdemoslugtextdrawer02), [03](#slugdemoslugtextdrawer03), [04](#slugdemoslugtextdrawer04), [05](#slugdemoslugtextdrawer05), [06](#slugdemoslugtextdrawer06), [07](#slugdemoslugtextdrawer07), [08](#slugdemoslugtextdrawer08), [09](#slugdemoslugtextdrawer09)
  - [DemoVectorTextDrawer01](#slugdemovectortextdrawer01)

### DemoGlyphOutput01

This demo implements a drawing program utilizing custom text rendering with a wave-like animation effect.
It allows for manipulating text position and scaling over time.

Key elements of the program:
- A centered rectangle on the drawing canvas.
- Text rendering with properties such as horizontal alignment, vertical alignment, and tracking,
dynamically changing over time.
- Custom text animation implementing wave-like movement and scaling.

![DemoGlyphOutput01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-text-writer/images/DemoGlyphOutput01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoGlyphOutput01.kt)

### DemoTextBreaker01

This demo features the drawing of a centered rectangle and the addition of styled text inside
the rectangle. The application manages the drawing of shapes and implementation of text rendering
with specific font and settings.

The following operations are performed:
- A rectangle is created from the center of the drawing bounds.
- The rectangle is drawn without a fill and with a white stroke.
- A custom font is loaded and applied to the drawer.
- A `TextWriter` is utilized to display the text "hello world" inside the rectangle, adhering to
specific styling and formatting rules.

Key Components:
- `application` establishes the visual environment.
- `Rectangle` provides a way to define the rectangular area.
- `drawer` enables isolated operations for drawing elements.
- `writer` facilitates text rendering with alignment and spacing adjustments.

![DemoTextBreaker01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-text-writer/images/DemoTextBreaker01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoTextBreaker01.kt)

### DemoTextWriter01

This demo features the drawing of a centered rectangle and the addition of styled text inside
the rectangle. The application manages the drawing of shapes and implementation of text rendering
with specific font and settings.

The following operations are performed:
- A rectangle is created from the center of the drawing bounds.
- The rectangle is drawn without a fill and with a white stroke.
- A custom font is loaded and applied to the drawer.
- A `TextWriter` is utilized to display the text "hello world" inside the rectangle, adhering to
specific styling and formatting rules.

Key Components:
- `application` establishes the visual environment.
- `Rectangle` provides a way to define the rectangular area.
- `drawer` enables isolated operations for drawing elements.
- `writer` facilitates text rendering with alignment and spacing adjustments.

![DemoTextWriter01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-text-writer/images/DemoTextWriter01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoTextWriter01.kt)

### DemoTextWriter02

Demonstrates the `writer`s `style.horizontalAlign` property,
which enables left (0.0), center (0.5), right (1.0) text alignment
and any values in between.

The program creates a 3x3 grid of texts and interpolates their alignments
between left and right using the cosine of the current time in seconds.

A time offset is included in each cell to distribute them over the
cosine wave, so the text lines move at different speeds and directions.

![DemoTextWriter02Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-text-writer/images/DemoTextWriter02Kt.webp)

[source code](src/jvmDemo/kotlin/DemoTextWriter02.kt)

### DemoTextWriter03

This demo shows how to align texts to the left, center, right, top, center and bottom of a container box.

It creates a grid of 3x3 cells to demonstrate all alignment combinations by setting the
`style.verticalAlign` and the `style.horizontalAlign` to 0.0, 0.5 and 1.0.

![DemoTextWriter03Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-text-writer/images/DemoTextWriter03Kt.webp)

[source code](src/jvmDemo/kotlin/DemoTextWriter03.kt)

### math/DemoMath01

Demonstrates math layout: formulas in MathML laid out by the OpenType MATH table of a math font, with fractions,
radicals, scripts, limits and fences that stretch. The glyphs are drawn with a [SlugTextDrawer], the bars of the
fractions and radicals as rectangles.

![math-DemoMath01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-text-writer/images/math-DemoMath01Kt.webp)

[source code](src/jvmDemo/kotlin/math/DemoMath01.kt)

### slug/DemoSlugTextDrawer01



![slug-DemoSlugTextDrawer01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-text-writer/images/slug-DemoSlugTextDrawer01Kt.webp)

[source code](src/jvmDemo/kotlin/slug/DemoSlugTextDrawer01.kt)

### slug/DemoSlugTextDrawer02



![slug-DemoSlugTextDrawer02Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-text-writer/images/slug-DemoSlugTextDrawer02Kt.webp)

[source code](src/jvmDemo/kotlin/slug/DemoSlugTextDrawer02.kt)

### slug/DemoSlugTextDrawer03



![slug-DemoSlugTextDrawer03Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-text-writer/images/slug-DemoSlugTextDrawer03Kt.webp)

[source code](src/jvmDemo/kotlin/slug/DemoSlugTextDrawer03.kt)

### slug/DemoSlugTextDrawer04



![slug-DemoSlugTextDrawer04Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-text-writer/images/slug-DemoSlugTextDrawer04Kt.webp)

[source code](src/jvmDemo/kotlin/slug/DemoSlugTextDrawer04.kt)

### slug/DemoSlugTextDrawer05

Demonstrates typesetting Arabic script: contextual letter forms, ligatures and right-to-left lines.
The text is Article 1 of the Universal Declaration of Human Rights.

![slug-DemoSlugTextDrawer05Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-text-writer/images/slug-DemoSlugTextDrawer05Kt.webp)

[source code](src/jvmDemo/kotlin/slug/DemoSlugTextDrawer05.kt)

### slug/DemoSlugTextDrawer06

Demonstrates bidirectional text: a left-to-right paragraph with embedded Arabic words and a
right-to-left paragraph with embedded English words and numbers.

Every embedded run keeps its own reading order, multi-word runs are not reversed word by word.

![slug-DemoSlugTextDrawer06Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-text-writer/images/slug-DemoSlugTextDrawer06Kt.webp)

[source code](src/jvmDemo/kotlin/slug/DemoSlugTextDrawer06.kt)

### slug/DemoSlugTextDrawer07

Demonstrates hyphenation: the same text in two justified columns, on the left without hyphenation and on the right
hyphenated automatically by setting [TextStyle.language].

![slug-DemoSlugTextDrawer07Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-text-writer/images/slug-DemoSlugTextDrawer07Kt.webp)

[source code](src/jvmDemo/kotlin/slug/DemoSlugTextDrawer07.kt)

### slug/DemoSlugTextDrawer08

Demonstrates text flowing into shapes: justified and hyphenated text fills a ring, lines next to the hole are split
in two, and the text continues in a rectangle with a circular cut-out.

![slug-DemoSlugTextDrawer08Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-text-writer/images/slug-DemoSlugTextDrawer08Kt.webp)

[source code](src/jvmDemo/kotlin/slug/DemoSlugTextDrawer08.kt)

### slug/DemoSlugTextDrawer09

Demonstrates vertical alignment of text in shapes: the same text in three circles, aligned to the top, the center
and the bottom.

![slug-DemoSlugTextDrawer09Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-text-writer/images/slug-DemoSlugTextDrawer09Kt.webp)

[source code](src/jvmDemo/kotlin/slug/DemoSlugTextDrawer09.kt)

### slug/DemoVectorTextDrawer01



![slug-DemoVectorTextDrawer01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-text-writer/images/slug-DemoVectorTextDrawer01Kt.webp)

[source code](src/jvmDemo/kotlin/slug/DemoVectorTextDrawer01.kt)
