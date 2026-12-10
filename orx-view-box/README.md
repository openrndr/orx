# orx-view-box

Create independent views inside one program window.

A `ViewBox` is a `Program` that lives inside another program. It renders to its own off-screen
render target, which is then drawn at a given rectangle in the main window. Each view box has
its own extensions (cameras, post effects, `extend {}` blocks), its own coordinate system, and
its own input events. This makes it easy to build split-screen layouts, show the same scene
from several cameras, or combine 2D and 3D content side by side.

## Usage

Create a view box with `viewBox(area) { ... }` and call `draw()` on it from the main program.
Inside the configuration block you write code as you would in a regular `program {}`:

```kotlin
program {
    val left = viewBox(Rectangle(0.0, 0.0, width / 2.0, height * 1.0)) {
        extend(Camera2D())
        extend {
            drawer.circle(drawer.bounds.center, 100.0)
        }
    }
    val right = viewBox(Rectangle(width / 2.0, 0.0, width / 2.0, height * 1.0)) {
        extend(Orbital())
        val cube = boxMesh()
        extend {
            drawer.vertexBuffer(cube, DrawPrimitive.TRIANGLES)
        }
    }

    extend {
        left.draw()
        right.draw()
    }
}
```

Inside a view box, `width`, `height` and `drawer.bounds` refer to the view box itself, not the
window. The view box is cleared to black before each frame.

The view box's position and size are set by `clientArea`, which can be changed at any time.
If the size changes, the render target is recreated.

## Input events

By default, input events are translated to the view box:

* mouse events are forwarded only when the cursor is inside the view box, with positions
  relative to its top-left corner. The view box then becomes the one with input focus.
* keyboard events and pinch gestures are forwarded only to the view box with input focus.
* pointer events are forwarded with positions relative to the view box.

Forwarded events have their propagation cancelled, so overlapping view boxes and the main
program do not receive the same event twice. Translation can be turned off per input type
with the `translateMouse`, `translateKeyboard`, `translatePointers` and `translateGestures`
arguments; the view box then shares the parent program's events.

## Drawing once, showing many times

`draw()` renders the view box and draws the result in its `clientArea`. To render it once and
place the result yourself (several times, transformed, or as input to a filter), call
`update()` and use the `result` color buffer:

```kotlin
extend {
    vbx.update()
    drawer.image(vbx.result, 0.0, 0.0)
    drawer.image(vbx.result, 200.0, 0.0)
}
```

## Avoiding unnecessary redraws

Set `shouldDraw` to skip rendering when nothing has changed. The last rendered image is kept
and drawn again. Cameras from `orx-camera` expose `hasChanged`, which fits this well:

```kotlin
viewBox(area) {
    extend(Camera2D()).also {
        shouldDraw = { it.hasChanged }
    }
    extend { /* ... */ }
}
```

## Render target options

`viewBox()` takes optional `colorType`, `contentScale` and `multisample` arguments. When they
are not set, they are taken from the currently active render target. For example, a
multisampled 3D view:

```kotlin
viewBox(area, multisample = BufferMultisample.SampleCount(8)) { /* ... */ }
```

## Proxy programs

Since a view box is a `Program`, sketches written as `Program` extension functions can run
inside one unchanged. This makes it possible to combine several sketches in one window, or
to switch between them. Values and functions can be shared between the sketch and the main
program through `userProperties`:

```kotlin
fun Program.sketch() {
    var color: ColorRGBa by userProperties
    color = ColorRGBa.WHITE
    extend {
        drawer.fill = color
        drawer.circle(drawer.bounds.center, 100.0)
    }
}

program {
    val box = viewBox(drawer.bounds).apply { sketch() }
    var color: ColorRGBa by box.userProperties
    color = ColorRGBa.PINK

    extend {
        box.draw()
    }
}
```

<!-- __demos__ -->
## Demos
### DemoGestures01

Demonstrates how view boxes receive pinch gestures. The window is split
into two view boxes, each drawing a circle. A pinch gesture (on a touch
screen or trackpad) scales the circle of the view box under the cursor.

Gesture events are forwarded only to the view box that has input focus,
so each circle can be resized independently.


![DemoGestures01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-view-box/images/DemoGestures01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoGestures01.kt)

### DemoPointers01

Demonstrates how view boxes receive pointer events. The window is split
into two view boxes. Each one uses a `PointerTracker` to follow the active
pointers (for example, fingers on a touch screen) and draws a circle at each
of them. The circles in the left view box are pink.

Pointer positions are translated to be relative to the top-left
corner of each view box.


![DemoPointers01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-view-box/images/DemoPointers01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoPointers01.kt)

### DemoProxyProgram01

Demonstrates how to use a proxy program inside a [viewBox],
how the main program can access its variables and methods,
and execute its `extend` block by calling its `draw()` method.

![DemoProxyProgram01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-view-box/images/DemoProxyProgram01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoProxyProgram01.kt)

### DemoProxyProgram02

Demonstrates how to use two proxy programs and
toggle between them by clicking the mouse.

programA draws a circle and can be moved by pressing the
arrow keys.

programB draws a ring located at the current mouse
position.

Note that programA keeps listening to the key events
even if programB is currently displayed.

![DemoProxyProgram02Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-view-box/images/DemoProxyProgram02Kt.webp)

[source code](src/jvmDemo/kotlin/DemoProxyProgram02.kt)

### DemoUpdate01

Demonstrates how to create a viewBox with an interactive 2D camera and
display it multiple times.

Instead of calling the viewBox's `.draw()` method multiple times,
we call its `.update()` method once, then draw its `.result`
repeatedly, in a grid of 4 columns and 4 rows.

The camera's initial rotation and scaling are specified as a transformation matrix.
To control the camera use the mouse wheel and buttons on the top-left view.

![DemoUpdate01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-view-box/images/DemoUpdate01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoUpdate01.kt)

### DemoViewBox01

Demonstrates how to draw multiple view boxes. The first two feature
interactive 2D cameras, the third one uses an Orbital 3D camera.
All three can be controlled with the mouse wheel and buttons.

The `shouldDraw` viewBox variable is used to avoid re-rendering the view
unnecessarily when the camera has not changed.


![DemoViewBox01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-view-box/images/DemoViewBox01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoViewBox01.kt)
