package org.openrndr.extra.propertywatchers

import org.openrndr.draw.ColorBuffer
import org.openrndr.draw.loadImage
import org.openrndr.events.Event
import java.io.File
import kotlin.reflect.KProperty0

/**
 * Delegate property value to an image that is loaded from a watched path property
 *
 * The image is loaded when the delegated property is read for the first time, and reloaded on a later
 * read only if the path has changed since. The previous image is destroyed before a new one is loaded.
 *
 * @param pathProperty the property holding the path of the image file to load
 * @param imageChangedEvent an optional event that is triggered with the new image after it is loaded
 * @param imageTransform an optional image transform function, when it returns a different
 * [ColorBuffer] than it received, the received one is destroyed
 * @return a delegate to be used with `by`
 * @throws IllegalArgumentException when the path does not exist or is not a file
 * @since 0.4.3
 */
fun watchingImagePath(
    pathProperty: KProperty0<String>,
    imageChangedEvent: Event<ColorBuffer>? = null,
    imageTransform: (ColorBuffer) -> ColorBuffer = { it }
) =
    watchingProperty(pathProperty, imageChangedEvent, cleaner = { it.destroy() }) {
        val file = File(it)
        require(file.exists()) { "$it does not exist" }
        require(file.isFile) { "$it is not a file" }
        val image = loadImage(file)
        val transformedImage = imageTransform(image)
        if (image != transformedImage) {
            image.destroy()
        }
        transformedImage
    }