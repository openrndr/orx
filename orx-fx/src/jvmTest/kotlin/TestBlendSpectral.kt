import org.openrndr.color.ColorRGBa
import org.openrndr.color.Linearity
import org.openrndr.draw.ColorBuffer
import org.openrndr.draw.ColorType
import org.openrndr.draw.colorBuffer
import org.openrndr.extra.fx.blend.BlendSpectral
import org.openrndr.extra.testing.AbstractApplicationTestFixture
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertTrue

class TestBlendSpectral : AbstractApplicationTestFixture() {
    /** opaque colors in linear RGB, with gray, black, white, primaries and a few in between */
    private val colors = listOf(
        ColorRGBa(0.5, 0.5, 0.5),
        ColorRGBa(0.2, 0.2, 0.2),
        ColorRGBa.WHITE,
        ColorRGBa.BLACK,
        ColorRGBa(1.0, 0.0, 0.0),
        ColorRGBa(0.0, 1.0, 0.0),
        ColorRGBa(0.0, 0.0, 1.0),
        ColorRGBa(0.03, 0.13, 0.6),
        ColorRGBa(0.8, 0.6, 0.1),
    )

    /** a buffer of one row, with a pixel per color */
    private fun row(colors: List<ColorRGBa>, type: ColorType): ColorBuffer =
        colorBuffer(colors.size, 1, type = type).apply {
            for ((x, color) in colors.withIndex()) shadow[x, 0] = color
            shadow.upload()
        }

    /** blends [a] and [b], pixel by pixel */
    private fun blend(
        a: List<ColorRGBa>, b: List<ColorRGBa>, fill: Double, clip: Boolean = false,
        type: ColorType = ColorType.FLOAT32
    ): List<ColorRGBa> {
        val spectral = BlendSpectral()
        spectral.fill = fill
        spectral.clip = clip
        val target = colorBuffer(a.size, 1, type = type)
        spectral.apply(row(a, type), row(b, type), target)
        target.shadow.download()
        return a.indices.map { target.shadow[it, 0] }
    }

    private fun difference(a: ColorRGBa, b: ColorRGBa) =
        maxOf(abs(a.r - b.r), abs(a.g - b.g), abs(a.b - b.b), abs(a.alpha - b.alpha))

    private fun assertColors(expected: List<ColorRGBa>, actual: List<ColorRGBa>, tolerance: Double, message: String) {
        for (i in expected.indices) {
            assertTrue(difference(expected[i], actual[i]) <= tolerance, "$message: ${actual[i]}, not ${expected[i]}")
        }
    }

    @Test
    fun `mixing a color with itself gives that color`() {
        for (fill in listOf(0.0, 0.25, 0.5, 1.0)) {
            assertColors(colors, blend(colors, colors, fill), 1E-3, "fill $fill")
        }
    }

    @Test
    fun `fill 0 gives the first input and fill 1 the second`() {
        val reversed = colors.reversed()
        assertColors(colors, blend(colors, reversed, 0.0), 1E-3, "fill 0")
        assertColors(reversed, blend(colors, reversed, 1.0), 1E-3, "fill 1")
    }

    @Test
    fun `sRGB buffers keep their values when a color is mixed with itself`() {
        // the values as stored in the buffers, the shader sees them decoded to linear
        val stored = listOf(
            ColorRGBa(0.5, 0.5, 0.5, linearity = Linearity.SRGB),
            ColorRGBa(0.737, 0.737, 0.737, linearity = Linearity.SRGB),
            ColorRGBa(0.2, 0.4, 0.8, linearity = Linearity.SRGB),
        )
        assertColors(stored, blend(stored, stored, 0.5, type = ColorType.UINT8_SRGB), 1.5 / 255, "sRGB")
    }

    @Test
    fun `blue and yellow mix to green`() {
        val blue = ColorRGBa(0.0, 0.015, 0.235)
        val yellow = ColorRGBa(0.973, 0.644, 0.0)
        // averaging them gives a tan, (0.49, 0.33, 0.12)
        val mixed = blend(listOf(blue), listOf(yellow), 0.5).single()
        assertTrue(mixed.g > 2 * maxOf(mixed.r, mixed.b), "blue and yellow gave $mixed")
    }

    @Test
    fun `transparent pixels let the other input through, or clip it`() {
        val red = ColorRGBa(1.0, 0.0, 0.0)
        val clear = ColorRGBa(0.0, 0.0, 0.0, 0.0)
        assertColors(listOf(red, red), blend(listOf(red, clear), listOf(clear, red), 0.5), 1E-3, "over")
        assertColors(listOf(clear, clear), blend(listOf(red, clear), listOf(clear, red), 0.5, clip = true), 1E-6, "clipped")
    }
}
