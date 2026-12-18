package org.openrndr.extra.math.complex

import kotlin.math.PI
import kotlin.test.Test
import kotlin.test.assertEquals

class ComplexSinTest {

    @Test
    fun testSinOfZero() {
        val result = sin(Complex(0.0, 0.0))
        assertEquals(0.0, result.real, 1e-10)
        assertEquals(0.0, result.imaginary, 1e-10)
    }

    @Test
    fun testSinOfRealNumber() {
        // for a real number the result is the real sine
        val result = sin(Complex(PI / 6, 0.0))
        assertEquals(0.5, result.real, 1e-10)
        assertEquals(0.0, result.imaginary, 1e-10)
    }

    @Test
    fun testSinOfImaginaryUnit() {
        // sin(i) = i·sinh(1)
        val result = sin(Complex(0.0, 1.0))
        assertEquals(0.0, result.real, 1e-10)
        assertEquals(kotlin.math.sinh(1.0), result.imaginary, 1e-10)
    }

    @Test
    fun testSinOfComplexNumber() {
        // sin(a + bi) = sin(a)cosh(b) + i·cos(a)sinh(b)
        val result = sin(Complex(1.0, 1.0))
        assertEquals(kotlin.math.sin(1.0) * kotlin.math.cosh(1.0), result.real, 1e-10)
        assertEquals(kotlin.math.cos(1.0) * kotlin.math.sinh(1.0), result.imaginary, 1e-10)
    }

    @Test
    fun testSinMatchesReferenceValues() {
        // reference values from Python's cmath.sin
        val result1 = sin(Complex(1.0, 1.0))
        assertEquals(1.2984575814159773, result1.real, 1e-10)
        assertEquals(0.6349639147847361, result1.imaginary, 1e-10)

        val result2 = sin(Complex(0.5, -2.0))
        assertEquals(1.8036926955321817, result2.real, 1e-10)
        assertEquals(-3.1828694483371494, result2.imaginary, 1e-10)
    }

    @Test
    fun testSinOfImaginaryMultipleIsSinh() {
        // sin(i·z) = i·sinh(z)
        val z = Complex(0.7, -0.4)
        val left = sin(Complex(0.0, 1.0) * z)
        val right = Complex(0.0, 1.0) * sinh(z)
        assertEquals(right.real, left.real, 1e-10)
        assertEquals(right.imaginary, left.imaginary, 1e-10)
    }
}
