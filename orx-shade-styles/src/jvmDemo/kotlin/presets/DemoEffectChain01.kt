package presets

import org.openrndr.application
import org.openrndr.draw.createEquivalent
import org.openrndr.draw.loadImage
import org.openrndr.extra.imageFit.imageFit
import org.openrndr.extra.shadestyles.presets.BlendLayer
import org.openrndr.extra.shadestyles.presets.CheckersSource
import org.openrndr.extra.shadestyles.presets.ChromaticAberration
import org.openrndr.extra.shadestyles.presets.Grade
import org.openrndr.extra.shadestyles.presets.LayerBlend
import org.openrndr.extra.shadestyles.presets.LayerBlendMode
import org.openrndr.extra.shadestyles.presets.Ripple
import org.openrndr.extra.shadestyles.presets.Vignette
import org.openrndr.extra.shadestyles.presets.effectChain
import kotlin.math.sin

/**
 * Demonstrates how to post-process an image with an `effectChain`.
 *
 * The chain warps the image with an animated `Ripple`, boosts its saturation
 * with `Grade`, blends a checkerboard over it in `OVERLAY` mode,
 * splits the color channels with `ChromaticAberration` and darkens the edges
 * with a `Vignette`.
 *
 * The warp, color and blend stages before the sample stage are fused into
 * a single shader pass. The sample stage starts a second pass.
 *
 * The presets are regular objects: changing their properties every frame
 * animates the effect without compiling new shaders.
 */
fun main() = application {
    configure {
        width = 720
        height = 540
    }
    program {
        val image = loadImage("demo-data/images/image-001.png")
        val result = image.createEquivalent()

        val ripple = Ripple().apply {
            amount = 0.01
            frequency = 40.0
        }
        val aberration = ChromaticAberration()
        val checkers = CheckersSource().apply {
            xCells = 16
            yCells = 12
        }

        val chain = effectChain {
            warp(ripple)
            color(Grade().apply {
                saturation = 1.2
            })
            blend(
                LayerBlend(LayerBlendMode.OVERLAY).apply { opacity = 0.25 },
                BlendLayer.Source(checkers)
            )
            sample(aberration)
            color(Vignette().apply {
                radius = 0.25
                softness = 0.5
            })
        }

        extend {
            ripple.phase = seconds * 4.0
            aberration.amount = 3.0 + 2.0 * sin(seconds)
            chain.time = seconds
            chain.apply(image, result)
            drawer.imageFit(result, drawer.bounds)
        }
    }
}
