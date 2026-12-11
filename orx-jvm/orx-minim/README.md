# orx-minim

Sound synthesis and analysis via the [Minim](https://code.compartmental.net/tools/minim/) sound library.

Minim plays sound files, synthesizes sound from unit generators (UGens) patched together, records,
and analyzes sound with an FFT and beat detection. `orx-minim` provides `Program.minim()` to create a `Minim` instance.
The rest is Minim's own API.

## Usage

Enable `orx-minim` in `build.gradle.kts` with `implementation(orx.minim)`, then instantiate it like this:

```kotlin
fun main() = application {
    program {
        val minim = minim()
    }
}
```

Minim is stopped automatically when the program ends, releasing the sound devices.

`minim.lineOut` is the default sound output. It is `null` when no output device is available, so
check it before playing or synthesizing anything:

```kotlin
val out = minim.lineOut ?: error("no sound output available")
```

### Playing sound files

`loadFile` returns an `AudioPlayer`, which streams a file from disk. It suits longer sounds and music.
Minim reads WAV, AIFF, AU and MP3 files.

```kotlin
val player = minim.loadFile("demo-data/sounds/26777__junggle__btn402.mp3")
player.play()        // play once
player.loop()        // or loop forever
player.rewind()      // go back to the start
player.pause()
```

Positions and lengths are in milliseconds: `player.position()`, `player.length()`, `player.cue(ms)`
and `player.skip(ms)`. The gain is in decibels and can fade over time:

```kotlin
// fade from the current gain to -40 dB in 15 seconds
player.shiftGain(player.gain, -40f, 15_000)
```

Relative file names are resolved against the working directory of the program.

For short sounds that play often, such as clicks or drum hits, `loadSample` loads the whole file
into memory and returns an `AudioSample`. Each `trigger()` starts it again, even while it is
still playing:

```kotlin
val click = minim.loadSample("data/click.wav")
mouse.buttonDown.listen { click.trigger() }
```

### Synthesis

Sound is synthesized by patching UGens into each other and finally into `lineOut`. An `Oscil` is
an oscillator with a frequency in Hz and an amplitude between 0 and 1:

```kotlin
import ddf.minim.ugens.Oscil
import ddf.minim.ugens.Waves

val wave = Oscil(440f, 0.3f, Waves.SAW)
wave.patch(out)

extend {
    // follow the mouse: 100 Hz on the left, 1000 Hz on the right
    wave.setFrequency(100f + mouse.position.x.toFloat() / width * 900f)
}
```

A UGen can also be patched into an input of another UGen, which makes it control that input.
Here a slow oscillator, a low frequency oscillator (LFO), moves the amplitude of an audible one
between 0.0 and 0.1, and a `Pan` places it in the stereo field:

```kotlin
val lfo = Oscil(0.05f, 0.05f)
lfo.offset.lastValue = 0.05f   // oscillate around 0.05

val wave = Oscil(220f, 0f)
lfo.patch(wave.amplitude)

val pan = Pan(-0.5f)           // -1 is left, 1 is right
wave.patch(pan).patch(out)
```

`unpatch` disconnects a UGen again. Minim has many more UGens, such as envelopes (`ADSR`, `Line`),
filters, delays, noise, sample players and granular synthesis: see
[Minim's UGens](https://code.compartmental.net/minim/index_ugens.html).

### Analysis

Every source, whether `lineOut`, a player or a line input, exposes its most recent buffer of
samples as `left`, `right` and `mix`. The values are between -1 and 1, and `level()` gives the
RMS level of a buffer:

```kotlin
extend {
    val r = player.mix.level() * 500.0
    drawer.circle(drawer.bounds.center, r)
}
```

An `FFT` splits a buffer into frequency bands:

```kotlin
import ddf.minim.analysis.FFT

val fft = FFT(player.bufferSize(), player.sampleRate())

extend {
    fft.forward(player.mix)
    for (i in 0 until fft.specSize()) {
        drawer.lineSegment(i * 2.0, height * 1.0, i * 2.0, height - fft.getBand(i) * 4.0)
    }
}
```

A window function such as `HammingWindow` or `LanczosWindow` (`fft.window(...)`) reduces spectral
leakage. `fft.linAverages(n)` and `fft.logAverages(...)` group the bands into fewer averages, read
with `fft.getAvg(i)`.

`BeatDetect` finds onsets, in either the sound energy (`isOnset()`) or in frequency bands
(`isKick()`, `isSnare()`, `isHat()`):

```kotlin
import ddf.minim.analysis.BeatDetect

val beat = BeatDetect(player.bufferSize(), player.sampleRate())

extend {
    beat.detect(player.mix)
    if (beat.isKick()) {
        // flash, jump, change color...
    }
}
```

Use `BeatDetect()` without arguments for sound energy mode, which only supports `isOnset()`.

### Live input

`getLineIn` opens the default input, such as a microphone, and returns `null` when it is not available.
Its buffers can be analyzed like those of any other source:

```kotlin
import ddf.minim.Minim

val lineIn = minim.getLineIn(Minim.MONO, 2048, 48000f) ?: error("no sound input available")
val fft = FFT(lineIn.bufferSize(), lineIn.sampleRate())

extend {
    fft.forward(lineIn.mix)
    // draw fft.getBand(i)
}
```

### Things to keep in mind

* Minim processes sound on a thread of its own. Reading values and calling setters such as
  `setFrequency` from `extend` is fine, but expect the buffers to change between two reads.
* The buffer size, 1024 samples by default, sets the latency and the size of the FFT. Smaller
  buffers react faster but may crackle.

## Demos

These demos play or record sound. They are in [src/demo/kotlin](src/demo/kotlin):

* [DemoPlaySound01](src/demo/kotlin/DemoPlaySound01.kt): plays a sound file every 30 frames while
  fading out its gain.
* [DemoAdditive01](src/demo/kotlin/DemoAdditive01.kt): a drone of 20 stereo voices, each a sine wave
  with an amplitude moved by an LFO, drawn as circles that grow with the volume. Hold a mouse button to
  randomize the frequencies, press `a` or `b` for less random ones.
* [DemoFFT01](src/demo/kotlin/DemoFFT01.kt): draws the spectrum of the live input in decibels.

## Further reading

 * [Minim website](https://code.compartmental.net/tools/minim/)
 * [Minim's UGens](https://code.compartmental.net/minim/index_ugens.html)
 * [Minim GitHub](https://github.com/ddf/Minim)
 * [Minim Processing examples](https://github.com/ddf/Minim/tree/master/examples)
