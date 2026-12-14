package org.openrndr.extra.integralimage

import org.openrndr.color.ColorRGBa
import org.openrndr.draw.ColorBufferShadow
import org.openrndr.shape.IntRectangle

/**
 * An integral image (summed-area table) computed on the CPU.
 *
 * [integral] holds, for each pixel, the sum of the values of all pixels from (0, 0) up to and including
 * that pixel, row by row: the entry for pixel (x, y) is at index `x + y * width`.
 */
class IntegralImage(val width: Int, val height: Int, val integral: LongArray) {

    internal val maximum: Long
        get() = integral[integral.size - 1]

    companion object {
        /**
         * Computes the integral image of a downloaded color buffer.
         *
         * @param shadow the shadow of a color buffer, with its contents downloaded
         * @param sampler the value of a pixel, by default its red channel scaled to 0..255
         */
        fun fromColorBufferShadow(
            shadow: ColorBufferShadow,
            sampler: (ColorRGBa) -> Long = { (it.r * 255.0).toLong() }
        ): IntegralImage =
            fromValues(shadow.colorBuffer.width, shadow.colorBuffer.height) { x, y -> sampler(shadow.read(x, y)) }

        internal fun fromValues(width: Int, height: Int, value: (x: Int, y: Int) -> Long): IntegralImage {
            val integral = LongArray(width * height)
            for (y in 0 until height) {
                for (x in 0 until width) {
                    val i10 = if (x > 0) integral[x - 1 + y * width] else 0L
                    val i01 = if (y > 0) integral[x + (y - 1) * width] else 0L
                    val i11 = if (x > 0 && y > 0) integral[x - 1 + (y - 1) * width] else 0L
                    integral[x + y * width] = value(x, y) + i10 + i01 - i11
                }
            }
            return IntegralImage(width, height, integral)
        }
    }

    /**
     * The integral at (x, y), with 0 above and left of the image.
     * Only called with x < width and y < height.
     */
    private fun integralAt(x: Int, y: Int): Long =
        if (x < 0 || y < 0) 0L else integral[x + y * width]

    /**
     * The sum of the values of the pixels in [area]. The parts of [area] outside the image add nothing.
     */
    fun sum(area: IntRectangle): Long {
        return sum(area.x, area.y, area.x + area.width - 1, area.y + area.height - 1)
    }

    /**
     * The sum of the values of the pixels from ([left], [top]) to ([right], [bottom]), all inclusive,
     * clipped to the image.
     */
    private fun sum(left: Int, top: Int, right: Int, bottom: Int): Long {
        val l = left.coerceAtLeast(0)
        val t = top.coerceAtLeast(0)
        val r = right.coerceAtMost(width - 1)
        val b = bottom.coerceAtMost(height - 1)
        if (l > r || t > b) {
            return 0L
        }
        return integralAt(r, b) - integralAt(l - 1, b) - integralAt(r, t - 1) + integralAt(l - 1, t - 1)
    }

    /**
     * The average value of the pixels from ([left], [top]) to ([right], [bottom]), all inclusive,
     * clipped to the image.
     */
    private fun average(left: Int, top: Int, right: Int, bottom: Int): Double {
        val l = left.coerceAtLeast(0)
        val t = top.coerceAtLeast(0)
        val r = right.coerceAtMost(width - 1)
        val b = bottom.coerceAtMost(height - 1)
        val area = ((r - l + 1) * (b - t + 1)).toDouble()
        return sum(l, t, r, b) / area
    }
}
