import boofcv.struct.image.GrayF32
import boofcv.struct.image.GrayU8
import boofcv.struct.image.InterleavedF32
import boofcv.struct.image.Planar
import org.openrndr.boofcv.binding.*
import org.openrndr.color.ColorRGBa
import org.openrndr.draw.ColorBuffer
import org.openrndr.draw.ColorFormat
import org.openrndr.draw.ColorType
import org.openrndr.draw.colorBuffer
import org.openrndr.extra.testing.AbstractApplicationTestFixture
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

/** the conversions between color buffers and BoofCV images go through the GPU, they need a GL context */
class TestBoofcvBinding : AbstractApplicationTestFixture() {
    private val w = 16
    private val h = 8

    /** a distinct value per pixel and band, in 0..255 */
    private fun value(x: Int, y: Int, band: Int = 0) = (x * 13 + y * 29 + band * 71) % 256

    private fun grayU8() = GrayU8(w, h).apply {
        for (y in 0 until h) for (x in 0 until w) set(x, y, value(x, y))
    }

    private fun grayF32() = GrayF32(w, h).apply {
        for (y in 0 until h) for (x in 0 until w) set(x, y, value(x, y).toFloat())
    }

    private fun planarU8(bands: Int) = Planar(GrayU8::class.java, w, h, bands).apply {
        for (b in 0 until bands) for (y in 0 until h) for (x in 0 until w) getBand(b).set(x, y, value(x, y, b))
    }

    private fun planarF32(bands: Int) = Planar(GrayF32::class.java, w, h, bands).apply {
        for (b in 0 until bands) for (y in 0 until h) for (x in 0 until w) {
            getBand(b).set(x, y, value(x, y, b).toFloat())
        }
    }

    @Test
    fun `a GrayU8 goes to a color buffer and back unchanged`() {
        val cb = grayU8().toColorBuffer()
        assertEquals(ColorFormat.RGB, cb.format)
        assertEquals(ColorType.UINT8, cb.type)

        val back = cb.toGrayU8()
        for (y in 0 until h) for (x in 0 until w) assertEquals(value(x, y), back.get(x, y), "($x, $y)")
        cb.destroy()
    }

    @Test
    fun `a GrayF32 goes to a float color buffer and back unchanged`() {
        val cb = grayF32().toColorBuffer()
        assertEquals(ColorType.FLOAT32, cb.type)

        val back = cb.toGrayF32()
        for (y in 0 until h) for (x in 0 until w) {
            assertEquals(value(x, y).toFloat(), back.get(x, y), 1E-3f, "($x, $y)")
        }
        cb.destroy()
    }

    @Test
    fun `a color buffer reads as GrayF32 and GrayF64 in the 0 to 255 range`() {
        val cb = grayU8().toColorBuffer()
        val f32 = cb.toGrayF32()
        val f64 = cb.toGrayF64()
        for (y in 0 until h) for (x in 0 until w) {
            assertEquals(value(x, y).toFloat(), f32.get(x, y), 1E-3f, "($x, $y)")
            assertEquals(value(x, y).toDouble(), f64.get(x, y), 1E-3, "($x, $y)")
        }
        cb.destroy()
    }

    @Test
    fun `a conversion into a target fills and returns that target`() {
        val cb = grayU8().toColorBuffer()
        val target = GrayU8(w, h)
        assertSame(target, cb.toGrayU8(target))
        assertEquals(value(3, 5), target.get(3, 5))

        val again = GrayU8(w, h).toColorBuffer(cb)
        assertSame(cb, again)
        assertEquals(0, cb.toGrayU8().get(3, 5), "the target color buffer is overwritten")
        cb.destroy()
    }

    @Test
    fun `a planar GrayU8 of three bands goes to an RGB color buffer and back unchanged`() {
        val cb = planarU8(3).toColorBuffer()
        assertEquals(ColorFormat.RGB, cb.format)

        val back = cb.toPlanarU8()
        for (b in 0 until 3) for (y in 0 until h) for (x in 0 until w) {
            assertEquals(value(x, y, b), back.getBand(b).get(x, y), "band $b ($x, $y)")
        }
        cb.destroy()
    }

    @Test
    fun `a planar GrayU8 of four bands takes its alpha from the fourth band`() {
        val cb = planarU8(4).toColorBuffer()
        assertEquals(ColorFormat.RGBa, cb.format)

        cb.shadow.download()
        for (y in 0 until h) for (x in 0 until w) {
            assertEquals(value(x, y, 3) / 255.0, cb.shadow.read(x, y).alpha, 1E-6, "($x, $y)")
        }
        cb.destroy()
    }

    @Test
    fun `a planar GrayF32 of three bands goes to a color buffer and back unchanged`() {
        val cb = planarF32(3).toColorBuffer()
        assertEquals(ColorFormat.RGB, cb.format)

        val back = cb.toPlanarF32()
        for (b in 0 until 3) for (y in 0 until h) for (x in 0 until w) {
            assertEquals(value(x, y, b).toFloat(), back.getBand(b).get(x, y), 1E-3f, "band $b ($x, $y)")
        }
        cb.destroy()
    }

    @Test
    fun `planar GrayU8 images of one, two and four bands go to a color buffer and back unchanged`() {
        for ((bands, format) in listOf(1 to ColorFormat.R, 2 to ColorFormat.RG, 4 to ColorFormat.RGBa)) {
            val cb = planarU8(bands).toColorBuffer()
            assertEquals(format, cb.format)

            val back = cb.toPlanarU8()
            assertEquals(bands, back.numBands)
            for (b in 0 until bands) for (y in 0 until h) for (x in 0 until w) {
                assertEquals(value(x, y, b), back.getBand(b).get(x, y), "$bands bands, band $b ($x, $y)")
            }
            cb.destroy()
        }
    }

    @Test
    fun `planar GrayF32 images of one, two and four bands go to a color buffer and back unchanged`() {
        for ((bands, format) in listOf(1 to ColorFormat.R, 2 to ColorFormat.RG, 4 to ColorFormat.RGBa)) {
            val cb = planarF32(bands).toColorBuffer()
            assertEquals(format, cb.format)

            val back = cb.toPlanarF32()
            assertEquals(bands, back.numBands)
            for (b in 0 until bands) for (y in 0 until h) for (x in 0 until w) {
                assertEquals(value(x, y, b).toFloat(), back.getBand(b).get(x, y), 1E-3f, "$bands bands, band $b ($x, $y)")
            }
            cb.destroy()
        }
    }

    @Test
    fun `a target with fewer bands than the color buffer gets the first channels`() {
        val cb = planarU8(4).toColorBuffer()
        val target = Planar(GrayU8::class.java, w, h, 2)
        cb.toPlanarU8(target)
        for (b in 0 until 2) for (y in 0 until h) for (x in 0 until w) {
            assertEquals(value(x, y, b), target.getBand(b).get(x, y), "band $b ($x, $y)")
        }
        cb.destroy()
    }

    private fun filled(type: ColorType, format: ColorFormat, color: ColorRGBa): ColorBuffer =
        colorBuffer(w, h, format = format, type = type).apply {
            shadow.buffer.rewind()
            for (y in 0 until h) for (x in 0 until w) shadow.write(x, y, color)
            shadow.upload()
        }

    @Test
    fun `resizing an RGBa color buffer keeps its color and alpha`() {
        val color = ColorRGBa(0.2, 0.4, 0.6, 0.5)
        for (type in listOf(ColorType.UINT8, ColorType.FLOAT32)) {
            val cb = filled(type, ColorFormat.RGBa, color)
            for (resized in listOf(cb.resizeBy(0.5), cb.resizeTo(32, 4))) {
                assertEquals(ColorFormat.RGBa, resized.format, "$type")
                resized.shadow.download()
                for (y in 0 until resized.height) for (x in 0 until resized.width) {
                    val c = resized.shadow.read(x, y)
                    assertEquals(color.r, c.r, 1.5 / 255, "$type red ($x, $y)")
                    assertEquals(color.g, c.g, 1.5 / 255, "$type green ($x, $y)")
                    assertEquals(color.b, c.b, 1.5 / 255, "$type blue ($x, $y)")
                    assertEquals(color.alpha, c.alpha, 1.5 / 255, "$type alpha ($x, $y)")
                }
                resized.destroy()
            }
            cb.destroy()
        }
    }

    @Test
    fun `resizing a color buffer of one channel works`() {
        val cb = filled(ColorType.UINT8, ColorFormat.R, ColorRGBa(0.6, 0.0, 0.0, 1.0))
        val resized = cb.resizeBy(2.0)
        assertEquals(ColorFormat.R, resized.format)
        assertEquals(w * 2, resized.width)
        resized.shadow.download()
        assertEquals(0.6, resized.shadow.read(5, 5).r, 1.5 / 255)
        resized.destroy()
        cb.destroy()
    }

    @Test
    fun `a planar GrayF32 keeps fractional and out of range values in a float color buffer`() {
        val values = floatArrayOf(-10.5f, 0.25f, 127.5f, 300.25f)
        val planar = Planar(GrayF32::class.java, w, h, 3).apply {
            for (b in 0 until 3) for (y in 0 until h) for (x in 0 until w) {
                getBand(b).set(x, y, values[(x + y + b) % values.size])
            }
        }
        val cb = planar.toColorBuffer()
        assertEquals(ColorType.FLOAT32, cb.type)

        val back = cb.toPlanarF32()
        for (b in 0 until 3) for (y in 0 until h) for (x in 0 until w) {
            assertEquals(values[(x + y + b) % values.size], back.getBand(b).get(x, y), 1E-3f, "band $b ($x, $y)")
        }
        cb.destroy()
    }

    @Test
    fun `resizing a float color buffer gives a float color buffer`() {
        val cb = filled(ColorType.FLOAT32, ColorFormat.RGBa, ColorRGBa(0.25, 0.5, 0.75, 1.0))
        val resized = cb.resizeBy(0.5)
        assertEquals(ColorType.FLOAT32, resized.type)
        resized.destroy()
        cb.destroy()
    }

    @Test
    fun `out of range values of a float color buffer saturate in a planar GrayU8`() {
        val cb = filled(ColorType.FLOAT32, ColorFormat.RGBa, ColorRGBa(1.2, -0.2, 0.5, 2.0))
        val planar = cb.toPlanarU8()
        for (y in 0 until h) for (x in 0 until w) {
            assertEquals(255, planar.getBand(0).get(x, y), "red above 1 ($x, $y)")
            assertEquals(0, planar.getBand(1).get(x, y), "green below 0 ($x, $y)")
            assertEquals(127, planar.getBand(2).get(x, y), "blue in range ($x, $y)")
            assertEquals(255, planar.getBand(3).get(x, y), "alpha above 1 ($x, $y)")
        }
        cb.destroy()
    }

    @Test
    fun `an InterleavedF32 flow field goes to an RG float color buffer`() {
        val flow = InterleavedF32(w, h, 2).apply {
            for (y in 0 until h) for (x in 0 until w) set(x, y, x * 0.5f, -y * 0.25f)
        }
        val cb = flow.toColorBuffer()
        assertEquals(ColorFormat.RG, cb.format)
        assertEquals(ColorType.FLOAT32, cb.type)

        cb.shadow.download()
        for (y in 0 until h) for (x in 0 until w) {
            val c = cb.shadow.read(x, y)
            assertEquals(x * 0.5, c.r, 1E-6, "($x, $y)")
            assertEquals(-y * 0.25, c.g, 1E-6, "($x, $y)")
        }
        cb.destroy()
    }
}
