# orx-property-watchers

Variables that recalculate themselves when the variables they depend on change.

In a sketch, things are often derived from something else: an image is loaded from a path, a
blurred copy is made from that image, shapes are generated based on a slider value. Calculating
them on every frame can be wasteful, and keeping track by hand of what needs to be updated
is easy to get wrong.

With a property watcher you describe once how a value is calculated from another one. After that
you just use the value: it is recalculated only when its source has changed, and reused otherwise.
Watchers can watch other watchers, forming a pipeline in which a change at the start travels
through all the steps that depend on it.

## Usage

### watchingProperty

`watchingProperty` takes a reference to the property to watch (`::name`) and a function that
converts the value of that property into a new value:

```kotlin
val state = object {
    var radius = 100.0
    val circle by watchingProperty(::radius) {
        println("radius changed")
        Circle(drawer.bounds.center, it).contour
    }
}

extend {
    drawer.contour(state.circle)
}
```

The contour is created the first time `state.circle` is used, and again only after `state.radius`
is given a different value.

Two details of the syntax:

- `by` makes `circle` a [delegated property](https://kotlinlang.org/docs/delegated-properties.html):
  each time it is read, the watcher decides whether to return the stored value or calculate a new one.
- Kotlin can not make references to local variables, which is why the properties live inside an
  `object` (a class works too). Properties of other objects can be watched as well, for
  instance `mouse::position` or `settings::radius`.

### Pipelines

A watcher is a property like any other, so it can be watched too:

```kotlin
val state = object {
    val x by watchingProperty(mouse::position) { it.x }
    val xx by watchingProperty(::x) { it * it }
}
```

Reading `state.xx` first brings `x` up to date and then, if `x` changed, `xx`.

### Watching several properties

`watchingProperties` watches two or three properties and recalculates when any of them changes.
The function receives all the values:

```kotlin
val state = object {
    var columns = 8
    var rows = 6
    val cells by watchingProperties(::columns, ::rows) { c, r ->
        drawer.bounds.grid(c, r).flatten()
    }
}
```

`grid` comes from `orx-shapes`.

### Cleaning up

Values like color buffers, render targets and vertex buffers occupy memory on the graphics card
until they are destroyed. If the function creates such a value, pass a `cleaner`. It receives the
old value just before a new one is calculated:

```kotlin
val blurred by watchingProperty(::image, cleaner = { it.destroy() }) {
    val result = it.createEquivalent()
    blur.apply(it, result)
    result
}
```

### Loading images

`watchingImagePath` (JVM only) watches a `String` property holding a file path and provides the
image at that path as a `ColorBuffer`. When the path changes, the previous image is destroyed and
the new one is loaded:

```kotlin
val state = object {
    var path = "data/images/cheeta.jpg"
    val image by watchingImagePath(::path)
}
```

An optional function transforms the image after loading, for instance to resize or filter it. If
it returns a new color buffer, the loaded original is destroyed for you:

```kotlin
val state = object {
    var path = "data/images/cheeta.jpg"
    val gray by watchingImagePath(::path) {
        drawImage(it.width, it.height) {
            drawStyle.colorMatrix = grayscale()
            image(it)
        }
    }
}
```

The program stops with an error if the file does not exist.

### Getting notified

All the functions accept an optional `Event`, which is triggered with the new value after each
recalculation:

```kotlin
val imageChanged = Event<ColorBuffer>()
imageChanged.listen {
    println("new image: ${it.width} x ${it.height}")
}

val state = object {
    var path = "data/images/cheeta.jpg"
    val image by watchingImagePath(::path, imageChanged)
}
```

### Good to know

- Watchers are lazy: nothing happens at the moment the watched property changes. The check is
  done when the watching property is read, so a value that is never used is never calculated,
  and several changes between two reads cause only one recalculation.
- Values are compared with `==`. Assigning a new value is noticed; modifying the contents of the
  same object (adding an element to a `MutableList`, drawing onto a `ColorBuffer`) is not.
- The watched value and the result of the function should not be `null`.

## API overview

| Function | Watches | Provides |
| --- | --- | --- |
| `watchingProperty(property, valueChangedEvent, cleaner, function)` | one property | the result of `function(value)` |
| `watchingProperties(property0, property1, valueChangedEvent, cleaner, function)` | two properties | the result of `function(value0, value1)` |
| `watchingProperties(property0, property1, property2, valueChangedEvent, cleaner, function)` | three properties | the result of `function(value0, value1, value2)` |
| `watchingImagePath(pathProperty, imageChangedEvent, imageTransform)` | a `String` file path | the loaded, optionally transformed, `ColorBuffer` (JVM only) |

<!-- __demos__ -->
## Demos
### DemoImagePathWatcher01

Demonstrates `watchingImagePath()` and `watchingProperty()`.

`watchingImagePath()` detects changes to a String, loads the image the String points to, and returns it as a
ColorBuffer. It allows transforming the loaded image, for instance, by making it grayscale, resizing it,
or applying a filter.

`watchingProperty()` detects changes to the watched variable which can be of any type. The returned type is not
fixed and is determined by whatever is returned by its `function` argument. A `cleaner` argument, if present,
will be executed before calling `function`, ideal to free resources.

Press the `ENTER` key to update the `state.path` variable, which will trigger an update of `state.image`, followed
by an update to `state.redImage`.

![DemoImagePathWatcher01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-property-watchers/images/DemoImagePathWatcher01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoImagePathWatcher01.kt)

### DemoPropertyWatchers01

This program demonstrates how to use `watchingProperty()` to track changes
to variables.

The method is used to define and keep two variables up to date:
First, it creates a variable `x` that tracks the horizontal position of the mouse.
Second, it creates the variable `xx` with the square of `x` and
keeps it up to date by watching it change.

Note how the variables are defined just once outside the draw loop
but are kept up to date nonetheless.

The two variables are used to control the position and the thickness of a
horizontal black line.

![DemoPropertyWatchers01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-property-watchers/images/DemoPropertyWatchers01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoPropertyWatchers01.kt)
