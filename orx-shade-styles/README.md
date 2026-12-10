# orx-shade-styles

Shader based fills and strokes, including various types of gradient fills.

This module provides ready-made shade styles that change how shapes, text, images and meshes are
filled: gradients, clipping masks, patterns, noise and image fills. Each one is created with a
small builder DSL and assigned to `drawer.shadeStyle`. Shade styles can be combined with `+`.

It also provides presets: small, configurable GLSL building blocks (warps, color adjustments,
masks, gradient paints) that are combined into paint styles for fills and strokes, and into
effect chains that post-process images.

## Fill styles

```kotlin
extend {
    drawer.shadeStyle = gradient<ColorRGBa> {
        stops[0.0] = ColorRGBa.PINK
        stops[1.0] = ColorRGBa.BLUE
        linear {
            start = Vector2(0.0, 0.0)
            end = Vector2(1.0, 1.0)
        }
    }
    drawer.circle(drawer.bounds.center, 200.0)
}
```

The fill styles share a few settings that control how their coordinates are mapped to the
shape being drawn:

* **`FillUnits`**: what coordinates are measured in. `BOUNDS` (the default) uses normalized
  coordinates over the shape's bounding box, from `(0, 0)` to `(1, 1)` with `(0.5, 0.5)` at the
  center. `WORLD`, `VIEW` and `SCREEN` use pixel coordinates in that space instead, so a single
  fill can span several shapes.
* **`FillFit`**: how a `BOUNDS` fill adapts to shapes that are not square. `STRETCH` distorts the
  fill to match the bounds, `COVER` keeps the aspect ratio and covers the bounds, and `CONTAIN`
  keeps the aspect ratio and fits inside the bounds.
* **`SpreadMethod`**: what happens beyond the range of the fill. `PAD` extends the edge color,
  `REFLECT` mirrors back and forth, and `REPEAT` loops.

Most fill styles also accept GLSL functions as strings (`domainWarpFunction`, and for gradients
`levelWarpFunction`) to distort the fill.

### Gradients

`gradient<C> { ... }` creates a gradient from color `stops`, positions from `0.0` to `1.0` mapped
to colors. The shape of the gradient is chosen with one of:

* `linear { start; end }`
* `radial { center; radius; focalCenter; focalRadius }`
* `elliptic { center; radiusX; radiusY; rotation }`
* `conic { center; angle; startAngle; rotation }`
* `stellar { center; radius; sides; sharpness; rotation }`, a star-shaped gradient
* `luma { minLevel; maxLevel }`, which maps the brightness of what is drawn (for example an
  image) to the gradient colors

The type parameter sets the color space the gradient is interpolated in: `ColorRGBa` (linear
RGB) or `ColorOKLABa` (OKLab). Other useful settings are `quantization`, to split the gradient into
a number of flat color bands, and `fillUnits`, `fillFit` and `spreadMethod` as described above.

### Clipping

`clip { ... }` masks out part of whatever is drawn, using a `circle`, `rectangle`, `ellipse`,
`star` or `line` shape. `feather` softens the edge, `invert` keeps the outside instead of the
inside, and `clipTransform` moves, rotates or scales the mask. A custom mask can be written as a
signed distance function in `clipMaskFunction`.

```kotlin
drawer.shadeStyle = clip {
    clipFit = FillFit.CONTAIN
    feather = 0.1
    star {
        sides = 5
        radius = 0.5
        sharpness = 0.5
    }
}
drawer.image(image)
```

### Patterns

`pattern { ... }` draws a two-color pattern using `foregroundColor` and `backgroundColor`:
`checkers`, `dots`, `boxes`, `crosses`, `xorMod` or `xorMod2`. `scale` and `patternTransform`
size and orient the pattern. Like the other fill styles, it can be warped with a
`domainWarpFunction`.

### Noise

`noise { ... }` fills with `whiteNoise`, `blueNoise` or `simplex` noise. It can be layered with
`fbm` or `anisotropicFbm` for fractal detail, and animated with `phase`. By default the noise value
multiplies the fill color. Combine it with a `luma` gradient to map noise values to colors.

### Image fills

`imageFill { image = ... }` fills shapes with an image, controlled by `fillUnits`, `fillFit`,
`spreadMethodX`, `spreadMethodY` and `fillTransform`. For example, to draw a circle with an image
inside, or to tile an image across several shapes.

### Combining fill styles

Shade styles can be added together. The result applies both, in order:

```kotlin
val style = clip {
    star { sides = 5; radius = 0.4; sharpness = 0.74 }
} + gradient<ColorRGBa> {
    stops[0.0] = ColorRGBa.BLACK
    stops[1.0] = ColorRGBa.WHITE
    conic { }
}
```

## Presets

The `presets` package contains small, configurable GLSL functions: warps (`Ripple`, `Swirl`,
`Kaleidoscope`, `Fisheye`, `NoiseWarp`, ...), color adjustments (`Grade`, `Levels`, `Tint`,
`Vignette`, `Duotone`, `Dither`, `FilmGrain`, `LumaHalftone`, ...), masks, samplers, sources and
gradient paints. Their properties are annotated with
[orx-parameters](../orx-parameters/README.md), so they can be shown in a GUI.

### Paint styles

`paintStyle { ... }` paints fills and strokes with sources such as gradients, in the style of SVG.
Fills and strokes can have different paints, and each paint can use its own units and transform:

```kotlin
drawer.shadeStyle = paintStyle {
    fill(LinearGradientPaint(stops = listOf(ColorStop(0.0, ColorRGBa.PINK), ColorStop(1.0, ColorRGBa.BLUE))))
    stroke(NoiseSource(), PaintUnits.OBJECT, transform = Matrix44.scale(100.0, 100.0, 1.0))
}
```

`LinearGradientPaint` and `RadialGradientPaint` work like their SVG counterparts and interpolate
in sRGB, linear RGB or OKLab.

### Effect chains

`effectChain { ... }` builds a filter from a list of stages. Consecutive warp, color, source and
blend stages are fused into a single shader pass:

```kotlin
val chain = effectChain {
    warp(Ripple())
    color(Grade())
    sample(ChromaticAberration())
    color(Vignette())
}
val result = image.createEquivalent()

extend {
    chain.time = seconds
    chain.apply(image, result)
    drawer.image(result)
}
```

Any `Filter1to1`, such as a blur, can also be added as a stage with `filter(...)`.

## 3D helpers

The `spatial` package has two shade styles for meshes: `HemisphereLight`, a simple light that
blends between an `upColor` and a `downColor` based on the surface normal, and
`visualizeNormals`, which shows normals as colors for debugging.

## Deprecated gradients

The older `linearGradient`, `radialGradient`, `angularGradient`, `halfAngularGradient` and the
`NPoint*Gradient` classes are deprecated. Use `gradient { ... }` instead.

<!-- __demos__ -->
## Demos
- **clip**
  - DemoClip [01](#clipdemoclip01), [02](#clipdemoclip02), [03](#clipdemoclip03)
- **composed**
  - [DemoComposed01](#composeddemocomposed01)
- **gradients**
  - DemoGradient [01](#gradientsdemogradient01), [02](#gradientsdemogradient02), [03](#gradientsdemogradient03), [04](#gradientsdemogradient04), [05](#gradientsdemogradient05), [06](#gradientsdemogradient06), [07](#gradientsdemogradient07), [08](#gradientsdemogradient08), [09](#gradientsdemogradient09), [10](#gradientsdemogradient10)
- **image**
  - DemoImageFill [01](#imagedemoimagefill01), [02](#imagedemoimagefill02), [03](#imagedemoimagefill03)
- **noise**
  - [DemoBlueNoise01](#noisedemobluenoise01)
  - [DemoSimplex01](#noisedemosimplex01)
  - [DemoWhiteNoise01](#noisedemowhitenoise01)
- **patterns**
  - DemoPatterns [01](#patternsdemopatterns01), [02](#patternsdemopatterns02), [03](#patternsdemopatterns03)
- **presets**
  - [DemoEffectChain01](#presetsdemoeffectchain01)
  - [DemoPaintStyle01](#presetsdemopaintstyle01)
- **spatial**
  - [DemoHemisphere01](#spatialdemohemisphere01)
  - [DemoVisualizeNormals01](#spatialdemovisualizenormals01)

### clip/DemoClip01

Animated demonstration on how to use the `clip` shade style to mask-out
part of an image (or anything else drawn while the shade style is active).
The clipping uses the `CONTAIN` fit mode.

This example uses a rotating `star`-shaped clipping with 24 sides.
Other available clipping shapes are `circle`, `rectangle`, `line` and `ellipse`.

Press a mouse button to toggle the `feather` property between 0.0 and 0.5.

![clip-DemoClip01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shade-styles/images/clip-DemoClip01Kt.webp)

[source code](src/jvmDemo/kotlin/clip/DemoClip01.kt)

### clip/DemoClip02

Animated demonstration on how to use the `clip` shade style to mask-out
part of an image (or anything else drawn while the shade style is active).
The clipping uses different fit modes on each row, and different aspect
ratios in each column.

This example uses a rotating `star`-shaped clipping with 24 sides.
Other available clipping shapes are `circle`, `rectangle`, `line` and `ellipse`.

Press a mouse button to toggle the `feather` property between 0.0 and 0.5.

![clip-DemoClip02Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shade-styles/images/clip-DemoClip02Kt.webp)

[source code](src/jvmDemo/kotlin/clip/DemoClip02.kt)

### clip/DemoClip03

Animated demonstration on how to use the `clip` shade style to mask-out
part of an image (or anything else drawn while the shade style is active).
The clipping uses different fit modes on each row, and different aspect
ratios in each column.

This example uses a rotating `ellipse`-shaped clipping.
Other available clipping shapes are `circle`, `rectangle`, `line` and `star`.

Press a mouse button to toggle the `feather` property between 0.0 and 0.5.

![clip-DemoClip03Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shade-styles/images/clip-DemoClip03Kt.webp)

[source code](src/jvmDemo/kotlin/clip/DemoClip03.kt)

### composed/DemoComposed01

Demonstrates how to combine two shade styles
(a conic gradient and a rounded star clipping)
by using the `+` operator.

The design is animated by applying a rotation transformation matrix
based in the `seconds` variable.

![composed-DemoComposed01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shade-styles/images/composed-DemoComposed01Kt.webp)

[source code](src/jvmDemo/kotlin/composed/DemoComposed01.kt)

### gradients/DemoGradient01

Demonstrates how to create 4 animated gradient shade-styles with 5 colors:
- a linear gradient
- a stellar gradient
- a radial gradient
- a linear gradient with `SpreadMethod.REPEAT`
Each gradient style has different adjustable attributes.

![gradients-DemoGradient01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shade-styles/images/gradients-DemoGradient01Kt.webp)

[source code](src/jvmDemo/kotlin/gradients/DemoGradient01.kt)

### gradients/DemoGradient02

An application with two animated layers of slightly different stellar shade styles.

The bottom layer features a rectangle, while the top layer includes a large text
repeated 5 times.

The only different between the two shade styles is a minor change in the `levelWarp`
function, which is used to alter the gradient's level (its normalized `t` value)
based on the current coordinates being processed, and the original level at this location.

Without this difference, the shader would look identical, and the text would be invisible.

![gradients-DemoGradient02Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shade-styles/images/gradients-DemoGradient02Kt.webp)

[source code](src/jvmDemo/kotlin/gradients/DemoGradient02.kt)

### gradients/DemoGradient03

Demonstrates how to create a rainbow-like rotating `conic` gradient in `OKHSV` color space.
The gradient consists of ten evenly spaced colors, achieved by shifting the hue of a base color.
Since the conic gradient covers 360 degrees, changing the `spreadMethod` does not affect the result.

![gradients-DemoGradient03Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shade-styles/images/gradients-DemoGradient03Kt.webp)

[source code](src/jvmDemo/kotlin/gradients/DemoGradient03.kt)

### gradients/DemoGradient04

Creates a 3x3 grid of gradients demonstrating how the same gradient can look different depending on
the aspect ratio of the target shape and the fit method used.

The first column features a vertical rectangle.
The second one, a square, and the third one a horizontal rectangle.

The rows feature the different fit methods: `FillFit.STRETCH`, `FillFit.COVER` and `FillFit.CONTAIN`.

![gradients-DemoGradient04Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shade-styles/images/gradients-DemoGradient04Kt.webp)

[source code](src/jvmDemo/kotlin/gradients/DemoGradient04.kt)

### gradients/DemoGradient05

Reveals the effect of using quantization on a `conic` gradient.
By using a `quantization` of 10 we get 9 color bands.

Notice how the center of the `conic` gradient is specified in
screen coordinates. To make this possible, we need to set the
`fillUnits` to `FillUnits.WORLD`. By default, the center of
the gradient coordinates is `Vector2(0.5, 0.5)`.


![gradients-DemoGradient05Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shade-styles/images/gradients-DemoGradient05Kt.webp)

[source code](src/jvmDemo/kotlin/gradients/DemoGradient05.kt)

### gradients/DemoGradient06

Demonstrates how to animate the `radiusX` and `radiusY` elliptic gradient arguments separately.
They are animated in a circular fashion, making the ellipse transition between a thin vertical shape,
a round shape, and a thin horizontal shape.

The `SpreadMethod.REPEAT` setting makes the gradient cover the available space repeating the gradient
as many times as needed.


![gradients-DemoGradient06Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shade-styles/images/gradients-DemoGradient06Kt.webp)

[source code](src/jvmDemo/kotlin/gradients/DemoGradient06.kt)

### gradients/DemoGradient07

A design with 48 vertical bands with gradients. Each one has a unique `quantization`
value based on the index of the band. All bands have 2 color `stops`:
`WHITE` at the top (position 0.0), and `BLACK` near the bottom (near position 1.0),
with the exact value depending on the `quantization` value.

Demonstrates how to produce a quantized gradient with a specific number of equal color bands.

![gradients-DemoGradient07Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shade-styles/images/gradients-DemoGradient07Kt.webp)

[source code](src/jvmDemo/kotlin/gradients/DemoGradient07.kt)

### gradients/DemoGradient08

Demonstrates the creation of a grid-based design with 13x13 cells, each with an elliptic gradient
pointing towards the center of the window. The center cell features a circular gradient (by having
`radiusX` equal to `radiusY`). The farther a cell is from the center, the higher the aspect ratio
of the ellipse is, becoming closer to a line than to a circle near the corners.

![gradients-DemoGradient08Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shade-styles/images/gradients-DemoGradient08Kt.webp)

[source code](src/jvmDemo/kotlin/gradients/DemoGradient08.kt)

### gradients/DemoGradient09

Demonstrates two types of shade styles: `pattern` and `luma`.

The `pattern` shade style is used to generate a checkers-pattern.

This example also loads and draws an image using the `luma` shade style
to map pixel brightnesses to gradient colors. Dark colors are
mapped to transparent, revealing the checkers-pattern behind it
in parts of the image.


![gradients-DemoGradient09Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shade-styles/images/gradients-DemoGradient09Kt.webp)

[source code](src/jvmDemo/kotlin/gradients/DemoGradient09.kt)

### gradients/DemoGradient10

Demonstrates how to query the `parameterTypes` and the `parameterValues` exposed
by a `ShadeStyle`. Both are `Map`s indexed by the names of the parameters.

Useful when using `ShadeStyle`s made by others to discover what parameters
are available for us to adjust.

![gradients-DemoGradient10Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shade-styles/images/gradients-DemoGradient10Kt.webp)

[source code](src/jvmDemo/kotlin/gradients/DemoGradient10.kt)

### image/DemoImageFill01

A minimal demonstration of the `imageFill` shade style, used to texture
shapes using a loaded image (or generated color buffer).


![image-DemoImageFill01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shade-styles/images/image-DemoImageFill01Kt.webp)

[source code](src/jvmDemo/kotlin/image/DemoImageFill01.kt)

### image/DemoImageFill02

Demonstrates the use of the `imageFill` shade style, applied to 10 concentric
circles. The rotation of each circle depends on the cosine of time, with
a varying time offset applied per circle, for a fun wavy effect.

![image-DemoImageFill02Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shade-styles/images/image-DemoImageFill02Kt.webp)

[source code](src/jvmDemo/kotlin/image/DemoImageFill02.kt)

### image/DemoImageFill03

Demonstrates the use of the `domainWarpFunction` in an `imageFill` shade style, used to deform
the coordinate system of the shader. A `time` parameter is passed to the shader and used
to alter the deformation in real time.

![image-DemoImageFill03Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shade-styles/images/image-DemoImageFill03Kt.webp)

[source code](src/jvmDemo/kotlin/image/DemoImageFill03.kt)

### noise/DemoBlueNoise01

Demonstrates the use of the `blueNois` variant of the `noise` shade style
to render an image as black and white with a pointillist luma-based effect.

More computationally heavy than other shade styles.

![noise-DemoBlueNoise01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shade-styles/images/noise-DemoBlueNoise01Kt.webp)

[source code](src/jvmDemo/kotlin/noise/DemoBlueNoise01.kt)

### noise/DemoSimplex01

Demonstrates the use of the `simplex` variant of the `noise` shade style.
It generates a gray-scale pattern, which is then colorized by using a `luma`
`gradient` shade style.

![noise-DemoSimplex01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shade-styles/images/noise-DemoSimplex01Kt.webp)

[source code](src/jvmDemo/kotlin/noise/DemoSimplex01.kt)

### noise/DemoWhiteNoise01

Demonstrates how to render a color image as black and white
using the `whiteNoise` variant of the `noise` shade style.

A custom `blendFunction` is used to control how pixel colors are
transformed.

![noise-DemoWhiteNoise01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shade-styles/images/noise-DemoWhiteNoise01Kt.webp)

[source code](src/jvmDemo/kotlin/noise/DemoWhiteNoise01.kt)

### patterns/DemoPatterns01

Demonstrates the use of the `checkers` variant of the `pattern` shade style.

The style is used twice with different parameters: once for a background image
and then for a text displayed on top of it.

The text shade style features a `domainWarpFunction`, which is used to deform
the coordinate system of the shade style.

Try reducing the `scale` parameter to make the checkers more obvious.

![patterns-DemoPatterns01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shade-styles/images/patterns-DemoPatterns01Kt.webp)

[source code](src/jvmDemo/kotlin/patterns/DemoPatterns01.kt)

### patterns/DemoPatterns02

Demonstrates the use of the `xorMod2` variant of the `pattern` shade style;
an algorithmic and intricate pattern.

![patterns-DemoPatterns02Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shade-styles/images/patterns-DemoPatterns02Kt.webp)

[source code](src/jvmDemo/kotlin/patterns/DemoPatterns02.kt)

### patterns/DemoPatterns03

Demonstrates the use of a complex shade style made by combining an
animated `pattern`, a `gradient` and a `clip`.

![patterns-DemoPatterns03Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shade-styles/images/patterns-DemoPatterns03Kt.webp)

[source code](src/jvmDemo/kotlin/patterns/DemoPatterns03.kt)

### presets/DemoEffectChain01

Demonstrates how to post-process an image with an `effectChain`.

The chain warps the image with an animated `Ripple`, boosts its saturation
with `Grade`, blends a checkerboard over it in `OVERLAY` mode,
splits the color channels with `ChromaticAberration` and darkens the edges
with a `Vignette`.

The warp, color and blend stages before the sample stage are fused into
a single shader pass. The sample stage starts a second pass.

The presets are regular objects: changing their properties every frame
animates the effect without compiling new shaders.

![presets-DemoEffectChain01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shade-styles/images/presets-DemoEffectChain01Kt.webp)

[source code](src/jvmDemo/kotlin/presets/DemoEffectChain01.kt)

### presets/DemoPaintStyle01

Demonstrates how to paint fills and strokes with `paintStyle`.

Both rows of circles use the same gradient for their fills, but in different units:
- in the top row the gradient is in `PaintUnits.BOUNDS` units,
so every circle gets its own copy of the gradient.
- in the bottom row it is in `PaintUnits.WORLD` units, so one gradient
spans all circles. Its `fillTransform` is animated to rotate the gradient
around the center of the window.

The strokes are painted with a `NoiseSource` in world units, so the noise
continues from one circle to the next.

![presets-DemoPaintStyle01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shade-styles/images/presets-DemoPaintStyle01Kt.webp)

[source code](src/jvmDemo/kotlin/presets/DemoPaintStyle01.kt)

### spatial/DemoHemisphere01

Demonstrates the [HemisphereLight] shade style, a simple shader
that can be used for simple illumination of 3D meshes.


![spatial-DemoHemisphere01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shade-styles/images/spatial-DemoHemisphere01Kt.webp)

[source code](src/jvmDemo/kotlin/spatial/DemoHemisphere01.kt)

### spatial/DemoVisualizeNormals01

Demonstrates the use of the [visualizeNormals] shade style, which can help
debug the normals of a 3D mesh.


![spatial-DemoVisualizeNormals01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-shade-styles/images/spatial-DemoVisualizeNormals01Kt.webp)

[source code](src/jvmDemo/kotlin/spatial/DemoVisualizeNormals01.kt)
