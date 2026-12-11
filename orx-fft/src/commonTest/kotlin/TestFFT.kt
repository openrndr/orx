import org.openrndr.extra.fft.FFT
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class TestFFT {
    private fun cosine(size: Int, cycles: Int, amplitude: Double) =
        FloatArray(size) { (amplitude * cos(2.0 * PI * cycles * it / size)).toFloat() }

    @Test
    fun `size must be a power of two`() {
        for (size in listOf(1, 2, 4, 64, 1024)) {
            assertEquals(size, FFT(size).size)
        }
        for (size in listOf(0, -4, 3, 48, 1000)) {
            val e = assertFailsWith<IllegalArgumentException> { FFT(size) }
            assertTrue("power of two" in e.message!!)
        }
    }

    @Test
    fun `a cosine ends up in its band`() {
        val size = 64
        val fft = FFT(size)
        fft.forward(cosine(size, cycles = 4, amplitude = 0.5))
        // -- not normalized: amplitude * size / 2
        assertEquals(16.0f, fft.magnitude(4), 1e-4f)
        for (i in 0..size / 2) {
            if (i != 4) assertEquals(0.0f, fft.magnitude(i), 1e-4f, "band $i")
        }
    }

    @Test
    fun `forward then inverse returns the samples`() {
        val size = 256
        val samples = FloatArray(size) { (sin(it * 0.3) + 0.5 * cos(it * 1.7)).toFloat() }
        val fft = FFT(size)
        fft.forward(samples.copyOf())
        val result = FloatArray(size)
        fft.inverse(result)
        for (i in 0 until size) {
            assertTrue(abs(samples[i] - result[i]) < 1e-5f, "sample $i: ${samples[i]} != ${result[i]}")
        }
    }

    @Test
    fun `complex forward with buffers of the wrong size fails`() {
        val fft = FFT(8)
        assertFailsWith<IllegalStateException> { fft.forward(FloatArray(8), FloatArray(4)) }
        assertFailsWith<IllegalStateException> { fft.forward(FloatArray(4), FloatArray(8)) }
        assertFailsWith<IllegalStateException> { fft.forward(FloatArray(4)) }
        assertFailsWith<IllegalStateException> { fft.inverse(FloatArray(16)) }
    }
}
