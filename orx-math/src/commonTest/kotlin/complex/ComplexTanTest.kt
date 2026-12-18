package org.openrndr.extra.math.complex

import kotlin.math.PI
import kotlin.test.Test
import kotlin.test.assertEquals

class ComplexTanTest {

    @Test
    fun testTanOfRealNumber() {
        // for a real number the result is the real tangent
        val result = tan(Complex(PI / 4, 0.0))
        assertEquals(1.0, result.real, 1e-10)
        assertEquals(0.0, result.imaginary, 1e-10)
    }

    @Test
    fun testTanOfImaginaryUnit() {
        // tan(i) = i·tanh(1)
        val result = tan(Complex(0.0, 1.0))
        assertEquals(0.0, result.real, 1e-10)
        assertEquals(kotlin.math.tanh(1.0), result.imaginary, 1e-10)
    }

    @Test
    fun testTanMatchesReferenceValues() {
        // reference values from Python's cmath.tan
        val result1 = tan(Complex(1.0, 1.0))
        assertEquals(0.2717525853195118, result1.real, 1e-10)
        assertEquals(1.0839233273386946, result1.imaginary, 1e-10)

        val result2 = tan(Complex(0.5, -2.0))
        assertEquals(0.030215987322877582, result2.real, 1e-10)
        assertEquals(-0.979940849961738, result2.imaginary, 1e-10)
    }
}
