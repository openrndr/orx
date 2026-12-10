package presets

import org.openrndr.application
import org.openrndr.color.ColorRGBa
import org.openrndr.draw.StrokeAlignment
import org.openrndr.extra.shadestyles.presets.ColorStop
import org.openrndr.extra.shadestyles.presets.GradientSpread
import org.openrndr.extra.shadestyles.presets.LinearGradientPaint
import org.openrndr.extra.shadestyles.presets.NoiseSource
import org.openrndr.extra.shadestyles.presets.PaintUnits
import org.openrndr.extra.shadestyles.presets.paintStyle
import org.openrndr.extra.shapes.primitives.grid
import org.openrndr.math.Vector2
import org.openrndr.math.transforms.transform

/**
 * Demonstrates how to paint fills and strokes with `paintStyle`.
 *
 * Both rows of circles use the same gradient for their fills, but in different units:
 * - in the top row the gradient is in `PaintUnits.BOUNDS` units,
 *   so every circle gets its own copy of the gradient.
 * - in the bottom row it is in `PaintUnits.WORLD` units, so one gradient
 *   spans all circles. Its `fillTransform` is animated to rotate the gradient
 *   around the center of the window.
 *
 * The strokes are painted with a `NoiseSource` in world units, so the noise
 * continues from one circle to the next.
 */
fun main() = application {
    configure {
        width = 720
        height = 540
    }
    program {
        val stops = listOf(
            ColorStop(0.0, ColorRGBa.PINK),
            ColorStop(0.5, ColorRGBa.WHITE),
            ColorStop(1.0, ColorRGBa.CYAN)
        )

        val noise = NoiseSource().apply {
            from = ColorRGBa.TRANSPARENT
            to = ColorRGBa.PINK
        }
        // noise is read at 0..1 coordinates: scale them so one unit spans 100 pixels
        val noiseTransform = transform { scale(100.0, 100.0, 1.0) }

        val boundsStyle = paintStyle {
            fill(LinearGradientPaint(stops = stops))
            stroke(noise, PaintUnits.WORLD, noiseTransform)
        }

        val worldStyle = paintStyle {
            fill(
                LinearGradientPaint(stops = stops, spread = GradientSpread.REFLECT),
                PaintUnits.WORLD
            )
            stroke(noise, PaintUnits.WORLD, noiseTransform)
        }

        val grid = drawer.bounds.grid(4, 2)

        extend {
            drawer.clear(ColorRGBa.GRAY.shade(0.2))
            drawer.strokeWeight = 8.0
            drawer.strokeAlignment = StrokeAlignment.OUTSIDE

            drawer.shadeStyle = boundsStyle
            drawer.circles(grid[0].map { it.center }, 64.0)

            // the gradient goes from 0 to 1 over 90 pixels, rotating around the window center
            worldStyle.fillTransform = transform {
                translate(drawer.bounds.center)
                rotate(seconds * 20.0 + 30.0)
                scale(90.0, 90.0, 1.0)
            }
            drawer.shadeStyle = worldStyle
            drawer.circles(grid[1].map { it.center }, 64.0)
        }
    }
}
