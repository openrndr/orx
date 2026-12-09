package org.openrndr.extra.camera

import org.openrndr.*
import org.openrndr.draw.Drawer
import org.openrndr.math.Vector2
import org.openrndr.math.Vector3
import org.openrndr.math.asRadians
import kotlin.math.abs
import kotlin.math.tan

class OrbitalControls(
    val orbitalCamera: OrbitalCamera,
    var userInteraction: Boolean = true,
    val keySpeed: Double = 1.0
) : Extension {
    enum class STATE {
        NONE,
        ROTATE,
        PAN,
    }

    private var state = STATE.NONE
    var fov = orbitalCamera.fov

    private lateinit var program: Program
    private lateinit var lastMousePosition: Vector2

    private fun mouseScrolled(event: MouseEvent) {
        // a touchpad zooms by pinching
        if (userInteraction && !event.propagationCancelled && event.source != ScrollSource.TOUCHPAD) {
            val rot = event.rotation
            if (orbitalCamera.projectionType == ProjectionType.PERSPECTIVE) {
                if (abs(rot.x) > abs(rot.y)) return
                when {
                    rot.y > 0 -> orbitalCamera.dollyIn(rot.y)
                    rot.y < 0 -> orbitalCamera.dollyOut(rot.y)
                }
            } else {
                if (abs(rot.x) > abs(rot.y)) return
                when {
                    rot.y > 0 -> orbitalCamera.scale(1.0)
                    rot.y < 0 -> orbitalCamera.scale(-1.0)
                }
            }
        }
    }

    private fun mouseMoved(event: MouseEvent) {

        if (userInteraction && !event.propagationCancelled) {
            if (state == STATE.NONE) return
            val delta = lastMousePosition - event.position
            lastMousePosition = event.position

            if (state == STATE.PAN) {

                val offset = Vector3.fromSpherical(orbitalCamera.spherical) - orbitalCamera.lookAt

                // half of the fov is center to top of screen
                val targetDistance = offset.length * tan(fov.asRadians / 2)
                val panX = (2 * delta.x * targetDistance / program.width)
                val panY = (2 * delta.y * targetDistance / program.height)

                orbitalCamera.pan(panX, -panY, 0.0)

            } else {
                val rotX = 360.0 * delta.x / program.width
                val rotY = 360.0 * delta.y / program.height
                orbitalCamera.rotate(rotX, rotY)
            }
        }
    }

    private fun mouseButtonDown(event: MouseEvent) {
        if (userInteraction && !event.propagationCancelled) {
            val previousState = state

            when (event.button) {
                MouseButton.LEFT -> {
                    state = STATE.ROTATE
                }

                MouseButton.RIGHT -> {
                    state = STATE.PAN
                }

                MouseButton.CENTER -> {
                }

                MouseButton.NONE -> {
                }
            }

            if (previousState == STATE.NONE) {
                lastMousePosition = event.position
            }
        }
    }

    private val navigationKeys = NavigationKeys()
    private var lastSeconds = -1.0

    /**
     * Moves the camera by the navigation keys held, see [NavigationKeys]: smoothly, by the time since the last frame,
     * [NavigationKeys.RATE] times [keySpeed] a second.
     */
    override fun beforeDraw(drawer: Drawer, program: Program) {
        val seconds = program.seconds
        val delta = if (lastSeconds < 0.0) 0.0 else seconds - lastSeconds
        lastSeconds = seconds
        if (!userInteraction || !navigationKeys.active) return
        val (pan, zoom) = navigationKeys.motion(delta, keySpeed)
        if (pan != Vector3.ZERO) orbitalCamera.pan(pan.x, pan.y, pan.z)
        if (zoom != 0.0) orbitalCamera.zoom(zoom)
    }

    // EXTENSION
    override var enabled: Boolean = true

    override fun setup(program: Program) {
        this.program = program

        program.mouse.moved.listen { mouseMoved(it) }
        program.mouse.buttonDown.listen { mouseButtonDown(it) }
        program.mouse.buttonUp.listen { state = STATE.NONE }
        program.mouse.scrolled.listen { mouseScrolled(it) }
        program.gestures.pinchUpdated.listen {
            if (userInteraction && !it.propagationCancelled) orbitalCamera.pinch(it.scale)
        }
        navigationKeys.listen(program) { userInteraction && !it.propagationCancelled }
    }
}
