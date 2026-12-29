# orx-midi

MIDI support for keyboards and controllers. Send and receive note and control change events.
Bind inputs to variables.

Orx-midi is a wrapper around Java's own `javax.sound.midi`.

## Usage

First find out what your device is called:

```kotlin
import org.openrndr.extra.midi.listMidiDevices

fun main() {
    listMidiDevices().forEach {
        println("${it.name}, ${it.vendor} r:${it.receive} t:${it.transmit}")
    }
}
```

Then open it by name in your program, and listen for events:

```kotlin
import org.openrndr.application
import org.openrndr.extra.midi.openMidiDevice

fun main() = application {
    program {
        val midi = openMidiDevice("BCR2000")
        midi.controlChanged.listen {
            println("${it.channel} ${it.control} ${it.value}")
        }
        midi.noteOn.listen {
            println("${it.channel} ${it.note} ${it.velocity}")
        }
    }
}
```

The first part of the name is enough. On Linux the full name ends in something like `[hw:2,0,0]`, and
those numbers can change when you plug the device in again, so leave them out.

orx-midi only opens devices that both send and receive MIDI. In the device list, a device that only sends shows `r:false` and won't open. 

The device closes when the program ends.

### Without the device at hand

`openMidiDevice` throws an exception when it can't find the device. To keep working on a program while the
controller is somewhere else, fall back to a dummy that does nothing:

```kotlin
val midi = openMidiDeviceOrNull("BCR2000") ?: dummyMidiDevice()
```

## Events

| Event | Sent when | Properties |
|---|---|---|
| `controlChanged` | a knob, fader or pedal moves | `control`, `value` |
| `noteOn` | a key or pad is pressed | `note`, `velocity` |
| `noteOff` | it's released | `note`, `velocity` |
| `programChanged` | a different preset is chosen | `program` |
| `channelPressure` | you press harder on keys you're already holding | `pressure` |
| `pitchBend` | the pitch wheel moves | `pitchBend` |

All events have a `channel`. Channels are counted from 0 to 15 here, while most devices and manuals
count from 1 to 16. Other values go from 0 to 127, apart from the pitch bend, which has a finer scale.

Listeners run on a MIDI thread and not on the one that draws. Setting a variable in the event listener is fine, but drawing or loading
an image is not. For that, relay the event through a postponed one and deliver it from `extend`:

```kotlin
val hits = Event<MidiEvent>("hits", postpone = true)
midi.noteOn.listen(hits)
hits.listen {
    // draw something
}
extend {
    hits.deliver()
}
```

## Binding controls to variables

`bindMidiControl` connects a knob to a property, so you don't have to write a listener for each one. Here channel 0 is used, with controls 1 and 4:

```kotlin
val settings = object {
    @DoubleParameter("radius", 0.0, 100.0)
    var radius = 50.0

    var color = ColorRGBa.WHITE
}
bindMidiControl(settings::radius, midi, 0, 1)
bindMidiControl(settings::color, midi, 0, 4)

extend {
    drawer.fill = settings.color
    drawer.circle(drawer.bounds.center, settings.radius)
}
```

The knob covers the range in the annotation, or 0.0 to 1.0 by default. The annotations come from
[orx-parameters](../../orx-parameters/), and [orx-gui](../orx-gui/) uses the same ones, so a property can
have a slider on screen and a knob on your MIDI device at once.

You can bind a `Double`, `Boolean`, `Vector2`, `Vector3`, `Vector4` or `ColorRGBa`. A `Boolean` is true from
64 up. Vectors and colors take one control per component. If you only give the first one, the rest follow
from there, so `color` above uses controls 4 to 7 for red, green, blue and alpha. `Vector2` and `Vector3`
read their range from `@Vector2Parameter` and `@Vector3Parameter`. `Vector4` and colors always go from 0.0 to 1.0.

It works the other way too. When your program changes the property, the new value is sent to the device, which
can move motorized faders or update LEDs or display in devices that have them. 
This only happens on a change, so the device doesn't show the initial values unless
your program transmits the initial values when it starts.

For notes there's `bindMidiNote`, which runs a function when a key goes down and another when it's
released. Use -1 to listen on every channel:

```kotlin
bindMidiNote(on = { visible = true }, off = { visible = false }, midi, channel = -1, note = 60)
```

## Sending

```kotlin
midi.controlChange(channel = 0, control = 1, value = 127)
midi.noteOn(channel = 0, key = 60, velocity = 100)
midi.noteOff(channel = 0, key = 60, velocity = 0)
```

A note keeps sounding until you send its `noteOff`. Many controllers with pads also use these messages to turn their
lights on and off, with the velocity picking the color. Look at the MIDI sheet of your device.

## Seeing what comes in

`MidiConsole` writes incoming notes and control changes on top of your program, on the right side of the
window. It's the easiest way to find out which number belongs to which knob.

```kotlin
extend(MidiConsole()) {
    historySize = 10
    register(midi)
}
```

## Further reading

The OPENRNDR guide has a [section on orx-midi](https://guide.openrndr.org/ORX/midiControllers/) that provides
step-by-step documentation. This module has two small demos,
[DemoMidiConsole01](src/demo/kotlin/DemoMidiConsole01.kt) and
[DemoMidiBinding01](src/demo/kotlin/DemoMidiBinding01.kt). Change the device name in them to yours before you
run them.
