# orx-integral-image

CPU and GPU-based implementation for integral images (summed area tables)

In an integral image, each pixel holds the sum of all pixels of the source image between the
corner of the image and that pixel. The sum of any rectangle of the source then takes four
reads, whatever the size of the rectangle: the integral at its far corner, minus the integrals
next to its two other corners, plus the integral at its near corner. This makes box blurs with
large or varying windows, local averages and other area-based effects as fast as small ones.

## Usage

### On the GPU

`FastIntegralImage` is a filter that computes the integral image of a color buffer. Every
channel, red, green, blue and alpha, is summed separately.

```kotlin
val fii = FastIntegralImage()
val integralImage = colorBuffer(width, height, 1.0, ColorFormat.RGBa, ColorType.FLOAT32)

extend {
    fii.apply(source, integralImage)
}
```

The target must have the same size as the source. Use a `FLOAT32` target: the sums quickly grow
far beyond 1.0, and 8-bit or 16-bit float buffers would clip them or lose too much precision.
The source can have any size; the filter pads it to a power of two internally.

The filter runs in a few passes per axis, each summing 16 pixels, and keeps its intermediate
buffers between calls. Applying it every frame, as the demos do, is fine.

### Reading the integral image

In texture coordinates, the integral image at `uv` holds the sum of the source pixels at
coordinates up to and including `uv`. The sum of the box of `(2w + 1) × (2w + 1)` pixels
centered on a pixel takes four reads, and dividing it by the number of pixels gives a box blur.
In a shade style, with the integral image drawn as `image`:

```kotlin
drawer.shadeStyle = shadeStyle {
    fragmentTransform = """
        float w = 64.0;
        vec2 step = 1.0 / vec2(textureSize(image, 0));
        vec4 t11 = texture(image, va_texCoord0 + step * vec2(w + 1.0, w + 1.0));
        vec4 t01 = texture(image, va_texCoord0 + step * vec2(-w, w + 1.0));
        vec4 t00 = texture(image, va_texCoord0 + step * vec2(-w, -w));
        vec4 t10 = texture(image, va_texCoord0 + step * vec2(w + 1.0, -w));
        x_fill = (t11 - t01 - t10 + t00) / ((2.0 * w + 1.0) * (2.0 * w + 1.0));
    """.trimIndent()
}
drawer.image(integralImage)
```

`w` can differ per pixel, for example read from another texture, to blur some areas more than others.

Precision decreases for large images: the sums get large far from the corner, and a 32-bit float
keeps about seven significant digits. Small boxes far from the corner are the first to show it.

### On the CPU

`IntegralImage` computes an integral image on the CPU from a `ColorBufferShadow`, as `Long`
values. By default it sums the red channel scaled to 0–255; pass a `sampler` to sum another value.

```kotlin
import org.openrndr.extra.integralimage.IntegralImage

val shadow = image.shadow
shadow.download()
val integral = IntegralImage.fromColorBufferShadow(shadow) { (it.luminance * 255.0).toLong() }

val sum = integral.sum(IntRectangle(10, 10, 50, 50))
```

`sum(area)` adds up the values of the pixels in `area`, here 50 × 50 pixels starting at (10, 10).
The parts of `area` outside the image add nothing. The table itself is in `integral`, row by row,
with the sum up to and including pixel (x, y) at index `x + y * width`.

<!-- __demos__ -->
## Demos
### DemoFII01

Apply box blurs with large windows

![DemoFII01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-integral-image/images/DemoFII01Kt.webp)

[source code](src/demo/kotlin/DemoFII01.kt)

### DemoFII02

Implement an FM like video synthesizer using [FastIntegralImage]

![DemoFII02Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-integral-image/images/DemoFII02Kt.webp)

[source code](src/demo/kotlin/DemoFII02.kt)
