# orx-file-watcher

Monitor files on disk and auto-reload them if they change.

Handy for anything you like to tweak while the program runs, such as texts, JSON settings or data
exported from another application.

## Usage

`watchFile` takes a file and a function that turns it into a value. 
It returns a function you can call to get the latest value.

```kotlin
import org.openrndr.application
import org.openrndr.extra.filewatcher.watchFile
import java.io.File

fun main() = application {
    program {
        val watchedText = watchFile(File("someFile.txt")) {
            it.readText()
        }
        extend {
            drawer.text(watchedText(), 50.0, 50.0)
        }
    }
}
```

The file is read once right away, so it has to exist when the program starts. After that it's only
read again when it changes, which makes calling `watchedText()` on every frame cheap. When a reload
fails, for instance because you saved a JSON file with a typo in it, the error is logged and you keep
the previous value.

Inside a program you can also use the `by` keyword and leave out the parentheses:

```kotlin
val text by watchingFile(File("someFile.txt")) { it.readText() }
extend {
    drawer.text(text, 50.0, 50.0)
}
```

`watchingFile` can only change between frames. With `watchFile` the value can change halfway through a
frame, which matters if you use it more than once while drawing.

To watch several files, keep the functions in a map:

```kotlin
val watchedTexts = listOf("intro", "credits").associateWith { name ->
    watchFile(File("$name.txt")) { it.readText() }
} //.toMutableMap()
extend {
    drawer.text(watchedTexts.getValue("intro")(), 50.0, 50.0)
}
```

## Images, shaders and other GPU resources

Don't call `loadImage` or create a shader in the function you pass to `watchFile`. It works at first,
because the first read happens on the thread of your program. Reloads run on a background thread that has no
access to the graphics card, and the whole program crashes the first time you save the file.

Load those in the program instead. Give `watchFile` a postponed event, and deliver it from `extend`:

```kotlin
val file = File("someImage.png")
var image = loadImage(file)

val imageChanged = Event<File>("image-changed", postpone = true)
imageChanged.listen {
    image.destroy()
    image = loadImage(file)
}
watchFile(file, imageChanged) { it }

extend {
    imageChanged.deliver()
    drawer.image(image)
}
```

The event is triggered after every successful reload and carries the new value. It's just as useful
without images, whenever a change should set something off.

## Stop watching

Pass an event as `requestStopEvent` and trigger it when you're done with the file. The last value
stays available.

```kotlin
val stopWatching = Event<Unit>()
val watchedText = watchFile(File("someFile.txt"), requestStopEvent = stopWatching) { it.readText() }

keyboard.keyDown.listen {
    if (it.name == "s") stopWatching.trigger(Unit)
}
```

## If changes are not detected

Changes arrive about a tenth of a second after the last write, so a program that writes a file in
many small steps causes one reload rather than dozens.

Some programs save by writing a temporary file and renaming it over the original. On Linux such a
save might not be noticed. If your editor does this, look for a setting called "safe write" or "atomic save"
and turn it off.
