# orx-poisson-fill

GPU-based effects that fill the transparent parts of an image with colors that spread smoothly from its edges, or paste one image onto another without a visible seam.

Draw a few shapes on a transparent background, apply `PoissonFill`, and the empty space fills with
color that flows smoothly between them. Picture a rubber sheet pinned to the edges of everything
you drew, each pin at the color of its pixel. The sheet settles into the smoothest surface that
touches every pin, and that surface fills the gaps. In math terms it solves Laplace's
equation over the transparent pixels, a technique known as membrane interpolation.

An exact solution takes many iterations. This module uses the method from *Convolution Pyramids*
by Farbman, Fattal and Lischinski (2011) instead. It gets close in one trip down and back up a stack
of downscaled copies of the image, which is quick enough to run every frame. The shaders are adapted
from [Rendu](https://github.com/kosua20/Rendu).

## Filling

The quickest way to fill the whole window is the `Post` extension from [orx-fx](../../orx-fx/):

```kotlin
fun main() = application {
    program {
        extend(Post()) {
            val fill = PoissonFill()
            post { input, output ->
                fill.apply(input, output)
            }
        }

        extend {
            drawer.clear(ColorRGBa.TRANSPARENT)
            drawer.stroke = null
            drawer.fill = ColorRGBa.RED
            drawer.circle(Polar(60.0 * seconds, 200.0).cartesian + drawer.bounds.center, 20.0)
            drawer.fill = ColorRGBa.BLUE
            drawer.circle(Polar(-60.0 * seconds, 200.0).cartesian + drawer.bounds.center, 20.0)
        }
    }
}
```

Two circles go around and the rest of the window turns into a gradient between red and blue that
follows them. This is [DemoPoissonFill02](#demopoissonfill02). To draw something on top that
shouldn't be filled, like a frame or some text, put it in an `extend(stage = ExtensionStage.AFTER_DRAW)`
block before the `Post` extension, as in [DemoPoissonFill03](#demopoissonfill03).

To fill a buffer of your own, draw into a render target and apply the filter to its color buffer:

```kotlin
val canvas = renderTarget(width, height) {
    colorBuffer(type = ColorType.FLOAT32)
}
val filled = colorBuffer(width, height, type = ColorType.FLOAT32)
val fill = PoissonFill()

extend {
    drawer.isolatedWithTarget(canvas) {
        clear(ColorRGBa.TRANSPARENT)
        // draw here
    }
    fill.apply(canvas.colorBuffer(0), filled)
    drawer.image(filled)
}
```

[DemoPoissonFill01](#demopoissonfill01) works like this. Move the mouse to the right half of its
window to see the buffer before filling.

Dots of color make soft backgrounds. Draw a few thin colored lines, fill around them, and you get
something close to diffusion curves. A hole punched in a photo closes up too, but only with smooth
color. Texture doesn't carry over.

### Things to keep in mind

* Don't paint a background. Every opaque pixel counts as drawn, so after `clear(ColorRGBa.BLACK)`
  there's nothing left to fill. Clear to `ColorRGBa.TRANSPARENT` instead, as the examples here do.
* Only the edges of what you draw feed the fill. A large shape passes on the colors along its
  outline, and whatever is inside it makes no difference.
* Partly transparent pixels are only partly filled, so antialiased edges and low-opacity strokes
  blend in without leaving a rim. The result is fully opaque.
* The filter sets up its buffers to match the size of the image on first use, and again every time
  the size changes. Keep it the same from frame to frame.

`PoissonFill` is a regular OPENRNDR filter built on `PoissonFiller(width, height)`, which you can
use directly if you'd rather handle the size yourself. Its `process(input)` returns a buffer that
belongs to the filler and gets overwritten by the next call. `process(input, target)` writes to a
buffer of yours instead, which has to be the same size.

## Blending

Paste a piece of one photo into another and the edge usually gives it away, because the light and
color on either side don't match. `PoissonBlend` fixes that. It keeps the details of the pasted
image and lets its colors drift toward those of the background, so the two agree along the edge of
the paste. The technique is known as Poisson image editing, after the 2003 paper by Pérez, Gangnet
and Blake.

Under the hood it's the fill again. The filter measures how much the two images differ along the
edge of the paste, spreads that difference over the inside the way `PoissonFill` spreads colors, and
adds it to the pasted pixels.

It takes two images of the same size. The first is the background. The second holds what you want
to paste, drawn where it should go on a transparent background, and its alpha decides which pixels
get pasted.

```kotlin
val copy = renderTarget(width, height) {
    colorBuffer()
}
val blended = colorBuffer(width, height)
val blend = PoissonBlend()

extend {
    drawer.isolatedWithTarget(copy) {
        clear(ColorRGBa.TRANSPARENT)
        // draw what to paste, where it should go
    }
    blend.apply(arrayOf(background, copy.colorBuffer(0)), blended)
    drawer.image(blended)
}
```

[DemoPoissonBlend01](#demopoissonblend01) copies the cheetah's head to the grass at the top right of
the same photo. Move the mouse to the right half of its window to see the copy pasted as-is.

### Choosing what to paste

* Everything inside the paste shifts toward the colors along its edge. Where the edge runs over
  background that looks alike in both places, the paste disappears. Where it cuts through
  something, that part takes on the color of whatever is under it. In the demo the cheetah's neck
  turns green. Leave some background around what you paste, and keep the outline in it.
* Color adapts, texture doesn't. A blurry patch stays blurry on sharp grass, which is why the demo
  keeps the copy over the out-of-focus part of the photo.
* A pixel counts as pasted when its alpha is at least 0.5, so antialiased edges are either in or
  out. Pixels with less alpha hold too little color to rely on. You can change the threshold with
  `blend.alphaToBitmap.threshold`, and after a call `blend.mask` holds the mask that was used, which
  is worth a look when a paste comes out wrong.
* Use an opaque background. The result is always opaque, and outside the paste it's the background
  as it was.

`PoissonBlend` is built on `PoissonBlender(width, height)`. Its `process(target, source, mask)`
takes the mask as a separate buffer, white where to paste and black elsewhere, so the image you
paste from can be a whole opaque photo. Gray counts as black. To fade the paste out toward its
edges, also pass a grayscale `softMask`. Where it's white you get the blend, and where it's black
the background shows through. `softMaskGain` multiplies it. Like the filler, the blender returns a
buffer of its own that the next call overwrites.

## Rebuilding an image from its Laplacian

`Laplacian` is a filter that adds up, for every pixel, how much it differs from each of its four
neighbors. In flat areas that comes to zero, so what's left are the edges and texture of the image.
`LaplacianIntegrator` goes the other way. Give it that field and it rebuilds the image, using the
same convolution pyramid as the fill. [DemoLaplacian01](#demolaplacian01) shows the field of a photo
next to the photo rebuilt from it.

The field has negative values, so keep it in a floating point buffer. Make that buffer 2 pixels
wider and taller than the image. `Laplacian` then also covers the 1-pixel black border around the
image, which carries the colors along its edges, and the integrator needs those to get the image
back. Only an image that is black along its edges can do without the border.

```kotlin
val field = colorBuffer(width + 2, height + 2, type = ColorType.FLOAT32)
val laplacian = Laplacian()
val integrator = LaplacianIntegrator(width, height)

extend {
    laplacian.apply(image, field)
    drawer.image(integrator.process(field))
}
```

The image doesn't come back exactly. On a photo the colors were off by about 2% on average, in slow,
smooth shifts rather than lost detail. `LaplacianIntegrator(width, height, downscaling = 2)` works at
half the resolution and scales the result up, which is faster and softer. Its field then has to come
from the image scaled down by the same factor, so it's `width / 2 + 2` by `height / 2 + 2` pixels.

`process()` returns a buffer that belongs to the integrator and that the next call overwrites. Its
color type is the integrator's, `ColorType.FLOAT32` unless you pass another one.

### Editing in the gradient domain

The fun starts when you change something before rebuilding the image, but don't change the field
itself. The integration only works on a field that adds up to zero, as the Laplacian of an image
does, and it spreads any imbalance over the whole image as large, smooth swings. Scaling the field
or adding another image's field keeps the balance. Clear its small values to flatten texture,
though, and the result swings far out of range, even if you subtract the average to bring the total
back to zero.

Change the gradients instead. `Gradient` writes how much each pixel changes toward its neighbor on
the right into one buffer, and toward the one below into another. `Divergence` turns the two into a
field that adds up to zero, whatever you did to them. Left alone, they give exactly the field that
`Laplacian` computes. Like the field, they need floating point buffers 2 pixels larger than the
image.

```kotlin
val x = colorBuffer(width + 2, height + 2, type = ColorType.FLOAT32)
val y = colorBuffer(width + 2, height + 2, type = ColorType.FLOAT32)
val field = colorBuffer(width + 2, height + 2, type = ColorType.FLOAT32)
val gradient = Gradient()
val divergence = Divergence()
val integrator = LaplacianIntegrator(width, height)

extend {
    gradient.apply(image, x, y)
    // change the gradients here
    divergence.apply(x, y, field)
    drawer.image(integrator.process(field))
}
```

A filter can't read and write the same buffer in one go, so write the changed gradients to a second
pair of buffers. [DemoFlattening01](#demoflattening01) does that with a small filter that clears the
gradients where the brightness changes by less than 0.05 from one pixel to the next. The
out-of-focus grass flattens out and the cheetah's spots stay. Raise the threshold and more of the
grass goes, but halos start to show around the strongest edges. This texture flattening comes from
the Poisson image editing paper, which also mixes the details of two images by keeping, at every
pixel, the stronger of their gradients.

Everything is in the `org.openrndr.poissonfill` package, and it runs on the JVM only.

<!-- __demos__ -->
## Demos
### DemoFlattening01

Demonstrates texture flattening in the gradient domain. `Gradient` turns the photo into gradients,
`KeepEdges` clears the weak ones, and `Divergence` and `LaplacianIntegrator` turn what is left
back into an image. Fine texture, like the out-of-focus grass, flattens out, while strong edges,
like the cheetah's spots, stay.

The gradients are computed into buffers 2 pixels wider and taller than the photo, so that they
include the 1-pixel black border around the photo, which the integrator needs.

If the mouse pointer is on the right half of the window, the photo is shown as it is.

![DemoFlattening01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-jvm/orx-poisson-fill/images/DemoFlattening01Kt.webp)

[source code](src/demo/kotlin/DemoFlattening01.kt)

### DemoLaplacian01

Demonstrates how `Laplacian` turns an image into a field that is zero where the image is flat,
and how `LaplacianIntegrator` rebuilds the image from that field.

The left half of the window shows the field of the photo, magnified, the right half the photo
rebuilt from it. The field is computed into a buffer 2 pixels wider and taller than the photo,
so that it includes the 1-pixel black border around the photo, which the integrator needs.

The faint grid in the field is in the photo too. It comes from the edges of the 8 by 8 pixel
blocks of the JPEG compression the photo once went through.

![DemoLaplacian01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-jvm/orx-poisson-fill/images/DemoLaplacian01Kt.webp)

[source code](src/demo/kotlin/DemoLaplacian01.kt)

### DemoPoissonBlend01

Demonstrates how `PoissonBlend` pastes part of one image onto another without a visible seam.

A circle around the cheetah's head is copied into a transparent `RenderTarget`, at a spot that
slides back and forth over the out-of-focus grass at the top right. The copy is the square of the
photo around the head, drawn with the `clip` shade style from orx-shade-styles to keep only the
circle inside it. `PoissonBlend` then pastes that copy onto the photo and shifts its colors to
match the grass around it.

If the mouse pointer is on the right half of the window, the copy is drawn on top of the photo
as-is, which shows where the seam would be.

![DemoPoissonBlend01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-jvm/orx-poisson-fill/images/DemoPoissonBlend01Kt.webp)

[source code](src/demo/kotlin/DemoPoissonBlend01.kt)

### DemoPoissonFill01

Demonstrates how the `PoissonFill()` effect fills the transparent pixels of a
`ColorBuffer` using the surrounding opaque pixels.

The program creates a collection of `ColoredMovingPoint`s, then updates and
renders them into a `RenderTarget` on every animation frame.

If the mouse pointer is on the right half of the window, the render target
is displayed as-is. Otherwise, the `PoissonFill` effect is applied, the
result stored into the `wet` `ColorBuffer`, then displayed.

A sharp white rectangle is drawn on top just for contrast against the blurry background.

![DemoPoissonFill01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-jvm/orx-poisson-fill/images/DemoPoissonFill01Kt.webp)

[source code](src/demo/kotlin/DemoPoissonFill01.kt)

### DemoPoissonFill02

Demonstrates how to apply a `PoissonFill` effect to the whole window by using the `Post` extension.
This simplifies the program by not having to manually create and update a `RenderTarget`.

Clearing the window to transparent is expected when using `PoissonFill`.

![DemoPoissonFill02Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-jvm/orx-poisson-fill/images/DemoPoissonFill02Kt.webp)

[source code](src/demo/kotlin/DemoPoissonFill02.kt)

### DemoPoissonFill03

Demonstrates how to draw graphics not affected by a `Post` extension
by including them in an `extend(stage = ExtensionStage.AFTER_DRAW) { ... }` block
placed **before** the `Post` effect.

![DemoPoissonFill03Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-jvm/orx-poisson-fill/images/DemoPoissonFill03Kt.webp)

[source code](src/demo/kotlin/DemoPoissonFill03.kt)
