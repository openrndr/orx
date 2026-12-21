# orx-envelopes

ADSR (attack, decay, sustain, release) envelopes that make values rise and fade like a note on a synthesizer.

When a note starts, the value climbs from 0 to 1 in `attack` seconds, then drops to the `sustain`
level in `decay` seconds and stays there for as long as the note is held. When the note ends, it
falls back to 0 in `release` seconds. A synthesizer uses that curve for volume. In a sketch you can
use it for anything that should swell and fade, like a radius, an opacity or the strength of a force.

## Usage

Most of the time you want an `ADSRTracker`. Start an envelope with `triggerOn()`, end it with
`triggerOff()` and read `value()` when you draw.

```kotlin
fun main() = application {
    program {
        val tracker = ADSRTracker(this)
        tracker.attack = 1.0
        tracker.decay = 0.2
        tracker.sustain = 0.8
        tracker.release = 2.0

        keyboard.keyDown.listen { if (it.name == "t") tracker.triggerOn() }
        keyboard.keyUp.listen { if (it.name == "t") tracker.triggerOff() }

        extend {
            drawer.circle(drawer.bounds.center, 100.0 * tracker.value())
        }
    }
}
```

Hold `t` and the circle grows, shrinks a little and waits. Let go and it shrinks away over two
seconds. [DemoADSRTracker01](#demoadsrtracker01) is the same program with a row of small circles
added. The default durations are short (0.1 s attack and decay, 0.9 s release, sustain at 0.9), so
you'll usually set your own.

The tracker needs a `Clock` to tell the time, and inside `program` you pass the program itself.
`ScreenRecorder` swaps the program's clock for a frame-based one while it records, so envelopes stay
in step with the exported video even when rendering runs slower than real time.

### Overlapping notes

Each `triggerOn()` starts a new envelope, and the ones already running carry on. Tap a key a few
times quickly and you have several envelopes at different stages. `value()` adds them up, so it can
go above 1. `values()` gives you each of them on its own, as a list of `TrackerValue`s with a
`value` and a `position`. Finished envelopes drop out of the list.

Both functions take an optional `triggerId`. `triggerOff(id)` releases the most recent envelope
started with that id, which keeps two keys held at the same time apart. For MIDI input from
[orx-midi](../orx-jvm/orx-midi/), the note number makes a good id:

```kotlin
midi.noteOn.listen { tracker.triggerOn(it.note) }
midi.noteOff.listen { tracker.triggerOff(it.note) }
```

On the JVM the tracker locks its list of envelopes, so it's safe to trigger from a MIDI or OSC
callback thread.

### A drawing function per envelope

Don't count on the order of `values()`. When an older envelope finishes, the ones after it move up
a place. If each envelope needs its own look or position, pass a function to `triggerOn`. It gets
the current time, value and position, and runs when you call the `TrackerValue`.

```kotlin
keyboard.keyDown.listen {
    val center = mouse.position
    tracker.triggerOn { _, value, _ ->
        drawer.circle(center, value * 100.0)
    }
}

extend {
    tracker.values().forEach { it() }
}
```

Every circle stays where the mouse was when its key went down.
[DemoADSRTracker02](#demoadsrtracker02) draws circles with `t` and squares with `r`, using a
different id for each key.

### Settings

`attack`, `decay`, `sustain` and `release` are copied into each envelope when it starts. Changing
them affects the next notes, not the ones already playing. They have `@DoubleParameter`
annotations, so `gui.add(tracker, "Envelope")` puts them on an [orx-gui](../orx-jvm/orx-gui/)
panel where you can tune them while the program runs.

### Things to keep in mind

* Letting go during the attack doesn't cut it short. Attack and decay carry on underneath while the
  release fades them out, so with a long attack a quick tap keeps swelling for a moment after the
  key is up.
* `position` tells you roughly how far along an envelope is, from 0 to 1. Attack, decay and release
  count for a third each, so it rests at 2/3 while the note is held.

## Without a tracker

The curve itself is a plain function. If you keep time yourself, for instance one envelope per
particle, call `adsr` directly:

```kotlin
val age = seconds - particle.born
val brightness = adsr(0.5, 0.2, 0.6, 1.0, t = age, tOff = 2.0)
```

The first four arguments are attack, decay, sustain and release. `t` is the time since the note
started, and `tOff` is when it was released, counted from the same start. Here every particle is
held for two seconds and then fades out over one. Leave `tOff` out for a note that's still held.
`adsrPosition` gives the matching position. It takes the same arguments without the sustain level,
and `tOff` isn't optional there.

The `ADSR` data class wraps the same function and adds `isActive(t, tOff)`, which turns false once
the release is over. For envelopes of a different shape, extend `Envelope` and write a `Tracker`
whose `createEnvelope` returns them.

<!-- __demos__ -->
## Demos
### DemoADSRTracker01

Demonstrates how to use an `ADSRTracker`.

The `ADSRTracker` keeps a collection of active ADSR envelopes.

An ADSR envelope is commonly used in musical synthesizers to track the
volume of a sound produced in response to pressing, holding and releasing
a key on its keyboard.

The ADSR envelope in OPENRNDR, when `triggerOn` is called, tracks the change of a
Double value increasing from 0.0 to 1.0 in `attack` seconds,
then decays to the `sustain` level in `decay` seconds, and finally when
`triggerOff` is called, decreases back to 0.0 in `release` seconds.

The time in seconds is tracked by a `Clock` passed in the constructor.
This allows using other clocks, for instance a frame-based one.

In this interactive program the `t` key can be pressed, held, and released to
go through the ADSR cycle. Try also pressing the `t` key repeatedly and observe
how multiple instances are tracked.

The current ADSR instances are visualized as growing and shrinking circles at the
top of the window.

In the center of the window one can see the added value of all current ADSR instances
represented as the radius of a white circle.


![DemoADSRTracker01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-envelopes/images/DemoADSRTracker01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoADSRTracker01.kt)

### DemoADSRTracker02

Demonstrates using `ADSRTracker`. The core difference
with `DemoADSRTracker01` is how shapes are rendered.

Both programs listen to key presses, but the first
program renders tracked shapes inside the `extend` block,
while this program attaches a unique rendering block
to each tracked shape.

The `ADSRTracker` maintains a mutable list of trackers,
but they do not have a stable ID. The element with index 3
will have index 2 when elements with lower indices expire.
This is the reason why visualized elements jump left when
an older tracker runs through its complete cycle.

Attaching a function to each `triggerOn` event allows
rendered shapes to have a stable position on the window.

Notice how the program works with two different `triggerId`s:
one used when pressing the `t` key, and the other for the `r`
key.

This is needed on the `triggerOff` calls: to tell the tracker
which type of element should wind down. If several items
with that same `triggerId` exist (when we repeatedly pressed
the same keyboard key), the most recent of them will receive
the event.

![DemoADSRTracker02Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-envelopes/images/DemoADSRTracker02Kt.webp)

[source code](src/jvmDemo/kotlin/DemoADSRTracker02.kt)
