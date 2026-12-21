package org.openrndr.poissonfill

import org.openrndr.draw.*
import org.openrndr.extra.fx.blend.Passthrough
import org.openrndr.resourceUrl
import org.openrndr.shape.Rectangle

/** Signed target - source. orx-fx Subtract is a blend mode that clamps at zero, which loses half of the differences. */
internal class BlendDifference : Filter(filterShaderFromUrl(resourceUrl("/shaders/gl3/poisson/blend-difference.frag")))
internal class BlendBoundary : Filter(filterShaderFromUrl(resourceUrl("/shaders/gl3/poisson/blend-boundary.frag")))
/** Makes a mask from alpha: white where the alpha is at least [threshold], black elsewhere. */
class AlphaToBitmap : Filter(filterShaderFromUrl(resourceUrl("/shaders/gl3/poisson/alpha-to-bitmap.frag"))) {
    var threshold: Double by parameters

    init {
        threshold = 0.01
    }
}

internal class BlendCombine : Filter(filterShaderFromUrl(resourceUrl("/shaders/gl3/poisson/blend-combine.frag"))) {
    var softMaskGain: Double by parameters
    init {
        softMaskGain = 1.0
    }
}

internal class Clamp : Filter(filterShaderFromUrl(resourceUrl("/shaders/gl3/poisson/clamp.frag"))) {
    var minValue: Double by parameters
    var maxValue: Double by parameters
}

private val passthrough by lazy { Passthrough() }

class PoissonBlender(val width: Int, val height: Int, type: ColorType = ColorType.FLOAT32) {
    private val pyramid = ConvolutionPyramid(width, height, 0, type = type)
    private val preprocess = colorBuffer(width, height, type = type)
    private val combined = colorBuffer(width, height, type = type)

    private val blendDifference = BlendDifference()
    private val fillBoundary = BlendBoundary()
    private val fillCombine = BlendCombine()

    private val difference = colorBuffer(width, height, type = type)

    private val h1 = floatArrayOf(0.1507146f, 0.6835785f, 1.0334191f, 0.6836f, 0.1507f)
    private val h2 = 0.0269546f
    private val g = floatArrayOf(0.0311849f, 0.7752854f, 0.0311849f)


    init {
        pyramid.h1 = h1
        pyramid.g = g
        pyramid.h2 = h2
    }

    fun process(target: ColorBuffer, source: ColorBuffer, mask: ColorBuffer,
                softMask: ColorBuffer = mask, softMaskGain: Double = 1.0): ColorBuffer {
        blendDifference.apply(arrayOf(target, source), arrayOf(difference))
        fillBoundary.apply(arrayOf(difference, mask), preprocess)
        val result = pyramid.process(preprocess)
        fillCombine.softMaskGain = softMaskGain
        fillCombine.apply(arrayOf(result, target, source, mask, softMask), arrayOf(combined))
        return combined
    }

    fun destroy() {
        pyramid.destroy()
        preprocess.destroy()
        combined.destroy()
        difference.destroy()
    }

}

/**
 * Poisson blending as a filter: pastes the second input onto the first so that the seam disappears. The second input's
 * alpha is the mask. Both inputs are left as they are.
 *
 * The blend happens in linear light without converting anything: shaders read sRGB color buffers as linear values and
 * write linear values back encoded.
 */
class PoissonBlend: Filter2to1(null) {
    private var blender: PoissonBlender? = null

    /**
     * Makes the mask from the second input's alpha. Its threshold is 0.5: the pixels along the edge of the mask set the
     * colors of the seam, and in an 8-bit buffer pixels with less alpha than that carry too little color to rely on.
     */
    val alphaToBitmap = AlphaToBitmap().apply { threshold = 0.5 }
    var mask: ColorBuffer? = null

    /** [buffer] if it has the given size, otherwise a new buffer from [create], after destroying [buffer] */
    private fun sized(buffer: ColorBuffer?, width: Int, height: Int, create: () -> ColorBuffer): ColorBuffer {
        if (buffer != null && buffer.width == width && buffer.height == height) return buffer
        buffer?.destroy()
        return create()
    }

    override fun apply(source: Array<ColorBuffer>, target: Array<ColorBuffer>, clip: Rectangle?) {
        require(clip == null)
        if (target.isNotEmpty()) {
            val width = target[0].width
            val height = target[0].height

            val mask = sized(this.mask, width, height) { colorBuffer(width, height) }.also { this.mask = it }

            val blender = this.blender?.takeIf { it.width == width && it.height == height }
                ?: PoissonBlender(width, height).also { this.blender?.destroy(); this.blender = it }

            alphaToBitmap.apply(source[1], mask)
            val result = blender.process(source[0], source[1], mask)
            passthrough.apply(result, target[0])
        }
    }
}
