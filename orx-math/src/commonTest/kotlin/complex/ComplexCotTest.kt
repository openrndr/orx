package org.openrndr.extra.math.complex

import kotlin.math.PI
import kotlin.test.Test
import kotlin.test.assertEquals

class ComplexCotTest {

    @Test
    fun testCotOfRealNumber() {
        // for a real number the result is the real cotangent
        val result = cot(Complex(PI / 4, 0.0))
        assertEquals(1.0, result.real, 1e-10)
        assertEquals(0.0, result.imaginary, 1e-10)
    }

    @Test
    fun testCotOfImaginaryUnit() {
        // cot(i) = -i / tanh(1)
        val result = cot(Complex(0.0, 1.0))
        assertEquals(0.0, result.real, 1e-10)
        assertEquals(-1.0 / kotlin.math.tanh(1.0), result.imaginary, 1e-10)
    }

    @Test
    fun testCotMatchesReferenceValues() {
        // reference values from Python's cmath: 1 / cmath.tan(z)
        val result1 = cot(Complex(1.0, 1.0))
        assertEquals(0.21762156185440273, result1.real, 1e-10)
        assertEquals(-0.8680141428959249, result1.imaginary, 1e-10)

        val result2 = cot(Complex(0.5, -2.0))
        assertEquals(0.03143578783052204, result2.real, 1e-10)
        assertEquals(1.0195004491061235, result2.imaginary, 1e-10)
    }
}
