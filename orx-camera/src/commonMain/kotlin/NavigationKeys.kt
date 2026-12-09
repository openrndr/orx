package org.openrndr.extra.camera

import org.openrndr.KEY_ARROW_DOWN
import org.openrndr.KEY_ARROW_LEFT
import org.openrndr.KEY_ARROW_RIGHT
import org.openrndr.KEY_ARROW_UP
import org.openrndr.KEY_PAGE_DOWN
import org.openrndr.KEY_PAGE_UP
import org.openrndr.KeyEvent
import org.openrndr.Program
import org.openrndr.math.Vector3

/**
 * The navigation keys of [OrbitalControls] and [GeneralizedOrbital] that are held down, so that the camera moves
 * smoothly and continuously, every frame by the time since the last, for as long as they are held, rather than in
 * steps at the pace of the keyboard's repeat, after its delay.
 *
 * The arrow keys and a, d pan sideways and up and down, q and e down and up, w and s forward and back, page up and
 * page down zoom. While one is held, the camera moves [RATE] times `keySpeed` a second: the pace of a key held down
 * and repeated, but without its steps.
 */
internal class NavigationKeys {
    private val held = mutableSetOf<String>()

    /** the navigation key of [event], null for other keys */
    private fun keyOf(event: KeyEvent): String? = when (event.key) {
        KEY_ARROW_RIGHT -> "right"
        KEY_ARROW_LEFT -> "left"
        KEY_ARROW_UP -> "up"
        KEY_ARROW_DOWN -> "down"
        KEY_PAGE_UP -> "page-up"
        KEY_PAGE_DOWN -> "page-down"
        else -> event.name.lowercase().takeIf { it in letters }
    }

    /** whether any navigation key is held */
    val active: Boolean get() = held.isNotEmpty()

    /**
     * Listens to the keyboard of [program]: a navigation key is held from its key down to its key up, unless
     * [accept] is false for its key down; all are let go when the window loses its focus, which may hide the key
     * up.
     */
    fun listen(program: Program, accept: (KeyEvent) -> Boolean) {
        program.keyboard.keyDown.listen { event ->
            val key = keyOf(event)
            if (key != null && accept(event)) held += key
        }
        program.keyboard.keyUp.listen { event -> keyOf(event)?.let { held -= it } }
        program.window.unfocused.listen { held.clear() }
    }

    /**
     * The pan, sideways, up and forward, and the zoom of the keys held, for [seconds] of holding them at [speed]; a
     * key and its opposite cancel out.
     */
    fun motion(seconds: Double, speed: Double): Pair<Vector3, Double> {
        fun axis(positive: String, negative: String) =
            (if (positive in held) 1.0 else 0.0) - (if (negative in held) 1.0 else 0.0)

        val x = (axis("right", "left") + axis("d", "a")).coerceIn(-1.0, 1.0)
        val y = (axis("up", "down") + axis("e", "q")).coerceIn(-1.0, 1.0)
        val z = axis("s", "w")
        val zoom = axis("page-up", "page-down")
        // no jump after a frame that took long, or after a pause
        val amount = RATE * speed * seconds.coerceIn(0.0, MAX_STEP)
        return Vector3(x, y, z) * amount to zoom * amount
    }

    companion object {
        /** steps of `keySpeed` a second while a key is held: the pace at which a held key used to repeat */
        const val RATE = 30.0

        /** the longest time a frame moves the camera by, in seconds */
        private const val MAX_STEP = 0.1

        private val letters = setOf("q", "e", "w", "s", "a", "d")
    }
}
