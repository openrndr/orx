package org.openrndr.poissonfill

import org.openrndr.color.ColorRGBa
import org.openrndr.draw.*
import org.openrndr.resourceUrl

internal class PassthroughNoAlpha : Filter(filterShaderFromUrl(resourceUrl("/shaders/gl3/poisson/passthrough-noalpha.frag")))

/**
 * Computes the Laplacian field of the input, with black around it. Write it to a floating point target, as the field
 * has negative values.
 *
 * Give it a target 2 pixels wider and taller than the input to also get the field of the 1-pixel black border around
 * the input. [LaplacianIntegrator] needs that border to turn the field back into the input, unless the input is black
 * along its edges.
 */
class Laplacian : Filter1to1(filterShaderFromUrl(resourceUrl("/shaders/gl3/poisson/laplacian.frag")))

/**
 * Computes the gradients of the input, with black around it. The first target gets how much each pixel changes toward
 * the pixel on its right, the second how much it changes toward the pixel below it. [Divergence] turns them into a
 * Laplacian field for [LaplacianIntegrator].
 *
 * Use floating point targets, as gradients have negative values. As with [Laplacian], targets 2 pixels wider and taller
 * than the input also get the gradients into the 1-pixel black border around it, which the integrator needs.
 */
class Gradient : Filter1to2(filterShaderFromUrl(resourceUrl("/shaders/gl3/poisson/gradient.frag")))

/**
 * Turns gradients, as [Gradient] makes them, into a Laplacian field for [LaplacianIntegrator]. This is their
 * divergence with the sign flipped to match [Laplacian], so for the gradients of an image it's the same field
 * [Laplacian] computes for that image.
 *
 * Unlike the field itself, the gradients can be changed in any way before this. The field always adds up to zero, which
 * the integration needs, because the gradients that lead out of the inputs, to the right in their last column and down
 * in their bottom row, are left out. Use a floating point target the size of the inputs.
 */
class Divergence : Filter2to1(filterShaderFromUrl(resourceUrl("/shaders/gl3/poisson/divergence.frag")))

/**
 * Turns a Laplacian field, as [Laplacian] makes, back into an image.
 *
 * @param width the width of the image
 * @param height the height of the image
 * @param downscaling integrates at a resolution this many times lower, for speed, and scales the result up
 * @param type the color type of the buffers, a floating point one, as the field has negative values
 */
class LaplacianIntegrator(width: Int, height: Int, private val downscaling: Int = 1, type: ColorType = ColorType.FLOAT32) {
    /** the size of the field with its border, at the resolution of the integration */
    private val fieldWidth = width / downscaling + 2
    private val fieldHeight = height / downscaling + 2

    private val pyramid = ConvolutionPyramid(fieldWidth, fieldHeight, type = type)
    private val h1 = floatArrayOf(0.15f, 0.5f, 0.7f, 0.5f, 0.15f)
    private val h2 = 1.0f
    private val g = floatArrayOf(0.175f, 0.547f, 0.175f)
    private val preproc = colorBuffer(fieldWidth, fieldHeight, type = type)
    private val combined = colorBuffer(width, height, type = type)
    private val passthrough = PassthroughNoAlpha()

    init {
        pyramid.h1 = h1
        pyramid.g = g
        pyramid.h2 = h2
    }

    /**
     * Integrates [input], the Laplacian field of an image of `width / downscaling` by `height / downscaling` pixels
     * with its border, which is what [Laplacian] writes to a target 2 pixels larger than that image. A field without
     * the border is taken as one of an image that is black along its edges.
     *
     * @return a buffer of `width` by `height` pixels that belongs to the integrator and that the next call overwrites
     */
    fun process(input: ColorBuffer): ColorBuffer {
        // a field without its border gets a border of zeros
        val padding = when {
            input.width == fieldWidth && input.height == fieldHeight -> 0
            input.width == fieldWidth - 2 && input.height == fieldHeight - 2 -> 1
            else -> error("expected a field of ${fieldWidth}x$fieldHeight pixels, or ${fieldWidth - 2}x${fieldHeight - 2} without its border, got ${input.width}x${input.height}")
        }
        if (padding > 0) {
            preproc.fill(ColorRGBa.TRANSPARENT)
        }

        pyramid.h1 = h1
        pyramid.g = g
        pyramid.h2 = h2

        passthrough.padding = padding
        passthrough.apply(input, preproc)
        passthrough.padding = 0

        // leave the border out and scale up to the size of the image
        val result = pyramid.process(preproc)
        passthrough.padding = -downscaling
        passthrough.apply(result, combined)
        passthrough.padding = 0
        return combined
    }
}
