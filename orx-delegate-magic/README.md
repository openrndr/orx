# orx-delegate-magic

Property delegates that make one value smoothly follow another, or keep a history of its recent values.

Declare a property `by` one of these functions, point it at another property, and it follows that
property by itself. Your draw loop doesn't have to update anything.

```kotlin
fun main() = application {
    program {
        val state = object {
            var radius = 10.0
        }
        val smoothRadius by smoothing(state::radius)

        mouse.buttonDown.listen {
            state.radius = Random.nextDouble(10.0, 200.0)
        }

        extend {
            drawer.circle(drawer.bounds.center, smoothRadius)
        }
    }
}
```

Each click sets `state.radius` to a new value, and `smoothRadius` glides there over the next few
seconds. If the `by` keyword is new to you, the
[Kotlin documentation](https://kotlinlang.org/docs/delegated-properties.html) explains delegated
properties.

## How they update

All the delegates work the same way.

They're extension functions on `Clock`, and a program is a clock, so inside `program { }` you call
them directly. They run on the program's time. While `ScreenRecorder` records, that's a frame
clock, which keeps the motion in step with the video.

They take a reference to a property, like `state::radius`. Kotlin can't make references to local
variables, which is why the examples keep their state in an `object`.

A delegate updates when you read it, at most once per frame, because it only moves on when the
clock has. Reading it twice in the same frame is fine. If you don't read it, it doesn't update, so
read it every frame. The first read starts out at the current value of the property.

## Smoothing

`smoothing(property, factor = 0.99)` moves part of the way to the target every frame. It goes
quickly at first and slows down as it gets close. The closer `factor` is to 1, the slower. At the
default 0.99 it takes a few seconds to settle, and at 0.9 about half a second. The rate depends on
time rather than frames, so it looks the same at any frame rate. You can smooth a `Double`, a
`Vector2`, `Vector3` or `Vector4`, or a `ColorRGBa`. [DemoSmoothing01](#demosmoothing01) smooths
the position and size of a circle.

To change the factor while the program runs, pass a property reference instead of a number. With
an annotation it can go on an [orx-gui](../orx-jvm/orx-gui/) slider:

```kotlin
val settings = object {
    @DoubleParameter("smoothing", 0.8, 0.999)
    var factor = 0.95
}
val sx by smoothing(state::x, settings::factor)
gui.add(settings, "Settings")
```

## Following

`following(property)` steers toward the target like a vehicle. It speeds up, cruises at
`maxSpeed`, and brakes once it's within `dampDist`. Its acceleration is limited to `maxAccel`.
When the target jumps, `smoothing` sets off at full speed right away, but `following` has to
build up speed first, so its path has no sharp corners. [DemoFollowing01](#demofollowing01) runs
the two side by side.

It works with `Double` and vectors, not colors. The defaults (`maxAccel = 0.1`, `maxSpeed = 10.0`,
`dampDist = 400.0`) suit positions in pixels. Unlike `smoothing`, these count per frame, so at
120 fps it moves twice as fast as at 60.

Each setting has a twin that takes a property reference (`maxAccelProperty`, `maxSpeedProperty`
and `dampDistProperty`) and overrides the plain value when given.

## Springs

`springForcing(property, k = 1.0, decay = 0.9)` hangs the value on a spring attached to the target,
so it overshoots and wobbles before it settles. A higher `k` makes the spring stiffer, faster and
more wobbly. `decay` is how much of the velocity is left after each frame. Lower values settle
sooner, and at 1 or above it never settles. Don't go much past 100 for `k` at 60 fps, a little
beyond that the spring blows up. [DemoSpring01](#demospring01) uses `k = 10.0` for the horizontal
position.

Like `smoothing`, it works for numbers, vectors and colors. `kProperty` and `decayProperty` let you
change the settings while it runs.

## History

`tracking(property, length = 30)` gives you a list of the property's last `length` values, oldest
first, one per frame. [DemoTracking01](#demotracking01) plots one as a line. You get the same list
every time, updated in place, so copy it with `toList()` if you want to keep a snapshot.

`differencing(property)` tells you how much a `Double` changed since the previous frame. Divide by
`deltaTime` for the change per second. On the first frame it's 0.

`aggregating(listProperty) { ... }` reduces a list property to a single value, once per frame.
Combined with `tracking`, it makes moving averages and peak meters:

```kotlin
val state = object {
    var level = 0.0
    val history by tracking(::level, 20)
    val average by aggregating(::history) { it.average() }
    val peak by aggregating(::history) { it.maxMag() }
}
```

`maxMag()` picks the value furthest from zero and `minMag()` the one closest to it, both keeping
their sign. [DemoDifferencing01](#demodifferencing01) chains all three, showing the largest recent
change in a radius you drag with a slider.

## Imports

Your IDE will usually find these, but `differencing` is easy to miss. It lives in a package called
just `difference`.

```kotlin
import org.openrndr.extra.delegatemagic.smoothing.smoothing
import org.openrndr.extra.delegatemagic.smoothing.following
import org.openrndr.extra.delegatemagic.dynamics.springForcing
import org.openrndr.extra.delegatemagic.tracking.tracking
import org.openrndr.extra.delegatemagic.aggregation.aggregating
import org.openrndr.extra.delegatemagic.aggregation.maxMag
import difference.differencing
```

<!-- __demos__ -->
## Demos
### DemoDifferencing01

Demonstrates the use of the `differencing`, `tracking` and `aggregating` delegates.

All three are used to track changes to a variable. Try changing the `radius` parameter
in the GUI.

The `difference` between the previous value and the current one will be displayed as a red line
that starts in the center of the screen and grows right when the value increases, or left
when the value decreases. As soon as `radius` stops changing, the line becomes invisible
due to having a length of zero.

`tracking` is used to keep track of recent values. The number of samples kept is passed
in its constructor. `tracking` can't be used directly, but it can be passed to an `aggregating`
delegate. In this case it is used to find the maximum value among the last 50 samples
and rendered as a blue line.

Note that new values keep being added to `differenceHistory` and old values discarded.
Therefore, a large increase or decrease in `radius` followed lack of change will be visualized
as a blue line for a short while, until the large value gets replaced by newer values.
How long the large value is visible depends on the `length` parameter passed to `tracking`.

![DemoDifferencing01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-delegate-magic/images/DemoDifferencing01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoDifferencing01.kt)

### DemoFollowing01

Demonstrates using delegate-magic tools with
[Double] and [Vector2].

The white circle's position uses [following].
The red circle's position uses [smoothing].

`following` uses physics (velocity and acceleration).
`smoothing` eases values towards the target.

Variables using delegates (`by`) interpolate
toward target values, shown as gray lines.

The behavior of the delegate-magic functions can be configured
via arguments that affect their output.

The arguments come in pairs of similar name:
The first one, often of type [Double], is constant,
The second one contains `Property` in its name and can be
modified after its creation and even be linked to a UI
to modify the behavior of the delegate function in real time.
The `Property` argument overrides the other.

Notice how the discontinuities present while using `smoothing`
are not there when using `following`.

![DemoFollowing01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-delegate-magic/images/DemoFollowing01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoFollowing01.kt)

### DemoSmoothing01

Demonstrates the use of the `smoothing` delegate, which interpolates
properties over time towards a target value.

In this program, the state of the object is kept in an `object` with
three properties: `x`, `y` and `radius`.

A second set of variables is used to track and smooth changes to
the `state` object: `sx`, `sy` and `sradius`. The `smoothing` factor
is not provided in the constructor, assuming its default value.

The properties in the `state` object are randomly (and independently)
updated with a 1% probability.

By the nature of the used interpolation, changed properties interpolate
first faster and then at a decreasing rate (decelerating) until
reaching the target value.

![DemoSmoothing01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-delegate-magic/images/DemoSmoothing01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoSmoothing01.kt)

### DemoSpring01

Demonstrates the use of `springForcing` to animate the `x`, `y` and `radius`
properties of a circle simulating spring physics.

The target values of all three properties change randomly with a 1% chance.
Note how the spring stiffness is higher for the `x` value.

Since `springForcing` is a method of `Clock`, there is no need to call any
update methods for the values to be interpolated over time.

![DemoSpring01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-delegate-magic/images/DemoSpring01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoSpring01.kt)

### DemoTracking01

Demonstrates the use of the `tracking` delegate.

In this case it is used to visualize the history of a variable
which changes based on the simplex noise of the current time in seconds.

![DemoTracking01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-delegate-magic/images/DemoTracking01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoTracking01.kt)
