# orx-fft

Simple forward and inverse Fast Fourier transform routine.

A Kotlin port of Minim's FFT routine.

A Fourier transform turns a signal, a list of samples, into frequency bands: how much of each
frequency the signal contains, and at which phase. Changing the bands and transforming them back
filters the signal. The samples need not be sound: the demo below filters the x and y
coordinates of points along a closed contour, which smooths the shape or adds detail to it.

`orx-fft` is a Kotlin Multiplatform module with no dependencies, so it runs on the JVM and in the browser.

## Usage

Create an `FFT` for a number of samples. The size must be a power of two, such as 256, 512 or 1024,
otherwise the constructor throws an `IllegalArgumentException`:

```kotlin
val fft = FFT(512)
```

`forward` transforms a `FloatArray` of exactly `size` samples:

```kotlin
val samples = FloatArray(512) { sin(it * 0.1).toFloat() }
fft.forward(samples)
```

`forward(buffer, startAt)` reads `size` samples from a longer buffer, starting at `startAt`, and
`forward(real, imag)` transforms a complex signal.

### Frequency bands

After a forward transform, bands `0` to `size / 2` hold the spectrum. Band `0` is the constant
part of the signal (DC), and band `i` is the frequency that completes `i` cycles in `size`
samples. For sound with sample rate `sampleRate`, band `i` is `i * sampleRate / size` Hz.

```kotlin
fft.magnitude(i)    // the strength of band i
fft.phase(i)        // its phase in radians
fft.magnitudeSum()  // the sum of the magnitudes, without band 0 unless includeDC = true
```

The forward transform is not normalized: a cosine with amplitude `a` that fits a whole number of
cycles in the buffer has a magnitude of `a * size / 2`. The complex values themselves are in the
`real` and `imag` arrays.

### Filtering and transforming back

Bands are changed in place, which keeps the spectrum symmetric so the inverse transform gives
real values:

```kotlin
fft.scaleBand(i, 0.5f)      // halve band i; the factor can't be negative
fft.scaleAll(2.0f)          // scale all bands, without band 0 unless includeDC = true
fft.shiftPhase(i, PI / 2)   // rotate the phase of band i
```

`inverse` writes the signal back into a buffer, scaled so that a `forward` followed by an
`inverse` returns the original samples:

```kotlin
val filtered = FloatArray(512)
fft.inverse(filtered)
```

A low-pass filter, keeping the lowest 20 bands and their constant part:

```kotlin
fft.forward(samples)
for (i in 20..fft.size / 2) {
    fft.scaleBand(i, 0.0f)
}
fft.inverse(samples)
```

Filtering removes energy. The demo compares `magnitudeSum()` before and after filtering and
multiplies with `scaleAll` to keep the overall strength of the signal.

### Window functions

A transform of a buffer that does not hold a whole number of cycles spreads energy over
neighbouring bands (spectral leakage). A window function fades the buffer in and out to reduce it.
Pass one to the constructor:

```kotlin
val fft = FFT(1024, HannWindow())
```

The default is `IdentityWindow`, which leaves the samples unchanged. Custom windows extend
`WindowFunction` and implement `value(length, index)`, the factor for each sample.

### Things to keep in mind

* `forward(buffer)` and `forward(buffer, startAt)` apply the window function to the passed buffer
  in place. With a window other than `IdentityWindow`, pass a copy if the samples are still needed.
* `inverse` overwrites `real` and `imag`, so read or change the bands before calling it, and call
  `forward` again before a next `inverse`.
* Reuse one `FFT` per size: it keeps its arrays and lookup tables between transforms.

<!-- __demos__ -->
## Demos
### DemoFFTShape01

Demonstration of using FFT to filter a two-dimensional shape. Mouse xy-position is mapped
to lowpass and highpass settings of the filter.

![DemoFFTShape01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-fft/images/DemoFFTShape01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoFFTShape01.kt)
