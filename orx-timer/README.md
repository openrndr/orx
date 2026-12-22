# orx-timer

Run code at a fixed interval with `repeat`, or once after a delay with `timeOut`, timed by the program's clock.

Both are extension functions on `Program`, so you call them inside `program { }`. The action runs on
the program's own thread, just before a frame is drawn, so it can change anything your `extend` block
reads without any locking.

## Usage

```kotlin
import org.openrndr.application
import org.openrndr.extra.timer.repeat
import org.openrndr.extra.timer.timeOut

fun main() = application {
    program {
        var radius = 0.0
        repeat(2.0) {
            radius = 200.0
        }
        timeOut(10.0) {
            println("ten seconds in")
        }
        extend {
            drawer.circle(drawer.bounds.center, radius)
            radius *= 0.95
        }
    }
}
```

Every two seconds the circle jumps back to full size, then shrinks until the next tick.

Pass the interval as a `Double`. `repeat(2) { }` compiles as well, but it calls
Kotlin's own `repeat`, to run the block twice on the spot.

Avoid putting a `repeat` directly into`extend { }`, otherwise
a new timer will be started on every frame, while earlier ones will 
keep running.

`count` limits the number of runs and `initialDelayInSeconds` sets the time of the first one. Without
a delay the first run comes right away, not one interval in. This waits three seconds, then prints
ten times, half a second apart:

```kotlin
repeat(0.5, count = 10, initialDelayInSeconds = 3.0) {
    println("tick")
}
```

`timeOut(delay) { }` is the same as a `repeat` with that delay and a count of 1. The interval has to
be greater than zero, so `repeat(0.0)` throws an `IllegalArgumentException`.

### Stopping a timer

Both functions return a coroutine `Job`. Cancel it to stop a `repeat`, or to cancel a `timeOut`
before it fires.

```kotlin
var visible = true
val blink = repeat(0.5) { visible = !visible }
keyboard.keyDown.listen {
    if (it.name == "s") blink.cancel()
}
```

## Timing

The timer reads the program's `seconds`, not the system clock. Most of the time the two agree, but
`ScreenRecorder` swaps in a frame clock while it records, and then `repeat(2.0)` ticks every two
seconds of video, however long those frames take to render. A loop you write yourself with `launch`
and `delay()` keeps system time and drifts out of step with the recording.

The time is checked once per frame, so a timer can't be more precise than the frame rate. Runs are
counted from the moment you call `repeat`, in fixed steps of the interval, so the timer doesn't drift
either. When it falls behind, after a slow frame or because the interval is shorter than a frame, the
missed runs happen back to back at the start of the next frame. At 60 fps `repeat(0.005)` runs three
or four times per frame.

## Drawing from a timer

Don't draw inside the action. It runs before the frame is drawn, and the background clear at the
start of the frame wipes out whatever it drew. Change a value that `extend` uses instead, like
`radius` above. When a tick should run drawing code, relay it through a postponed `Event` and call
`deliver()` from `extend`, the way [DemoRepeat02](#demorepeat02) does.

<!-- __demos__ -->
## Demos
### DemoRepeat01

A simple demonstration on using the `repeat` method to execute a function
at regular intervals.

Note that drawing inside the repeat action has no effect.
See DemoRepeat02.kt to learn how to trigger drawing.


![DemoRepeat01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-timer/images/DemoRepeat01Kt.webp)

[source code](src/commonDemo/kotlin/DemoRepeat01.kt)

### DemoRepeat02

This demonstrates how to combine `repeat {}` with a postponed event to trigger drawing.

![DemoRepeat02Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-timer/images/DemoRepeat02Kt.webp)

[source code](src/commonDemo/kotlin/DemoRepeat02.kt)

### DemoRepeat03

Shows how a `repeat` block can update a variable used
for rendering. The `opacity` is calculated on every frame
from the time since `lastTick`, fading from 1.0 to 0.0 over
one second. Every 2 seconds, `lastTick` is updated to restart
the fade, creating a looping effect.

![DemoRepeat03Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-timer/images/DemoRepeat03Kt.webp)

[source code](src/commonDemo/kotlin/DemoRepeat03.kt)

### DemoTimeOut01

Demonstrates the `timeOut` function.

It is similar to the `repeat` function,
but it runs only once after the specified delay in seconds.


![DemoTimeOut01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-timer/images/DemoTimeOut01Kt.webp)

[source code](src/commonDemo/kotlin/DemoTimeOut01.kt)
