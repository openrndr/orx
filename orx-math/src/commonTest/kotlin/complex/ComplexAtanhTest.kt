package org.openrndr.extra.math.complex

import kotlin.math.PI
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ComplexAtanhTest {

    /**
     * Points on a grid from -3 to 3 in steps of 0.25 along both axes, used by the property tests below.
     *
     * Points on the real axis at or beyond ±1 are left out: ±1 are singular points, where atanh is infinite,
     * and beyond them lies the branch cut, where the result depends on which side of the cut is meant.
     */
    private val grid: List<Complex> = (-12..12).flatMap { i ->
        (-12..12).map { j -> Complex(i * 0.25, j * 0.25) }
    }.filterNot { it.imaginary == 0.0 && abs(it.real) >= 1.0 }

    /**
     * Computes tanh(w) with real functions only, so the tests below do not depend on [tanh]:
     * tanh(a + bi) = (sinh(2a) + i·sin(2b)) / (cosh(2a) + cos(2b)).
     */
    private fun tanhReference(w: Complex): Complex {
        val d = kotlin.math.cosh(2 * w.real) + kotlin.math.cos(2 * w.imaginary)
        return Complex(kotlin.math.sinh(2 * w.real) / d, kotlin.math.sin(2 * w.imaginary) / d)
    }
    
    @Test
    fun testAtanhOfZero() {
        val z = Complex(0.0, 0.0)
        val result = atanh(z)
        assertEquals(0.0, result.real, 1e-10)
        assertEquals(0.0, result.imaginary, 1e-10)
    }
    
    @Test
    fun testAtanhOfHalf() {
        val z = Complex(0.5, 0.0)
        val result = atanh(z)
        // atanh(0.5) = 0.5493061443340548
        assertEquals(0.5493061443340548, result.real, 1e-10)
        assertEquals(0.0, result.imaginary, 1e-10)
    }
    
    @Test
    fun testAtanhOfImaginaryUnit() {
        val z = Complex(0.0, 1.0)
        val result = atanh(z)
        assertEquals(0.0, result.real, 1e-10)
        // atanh(i) = i*π/4
        assertEquals(PI/4, result.imaginary, 1e-10)
    }
    
    @Test
    fun testAtanhOfNegativeImaginaryUnit() {
        val z = Complex(0.0, -1.0)
        val result = atanh(z)
        assertEquals(0.0, result.real, 1e-10)
        // atanh(-i) = -i*π/4
        assertEquals(-PI/4, result.imaginary, 1e-10)
    }
    
    /**
     * Compares [atanh] with reference values at points off the real axis, in all four quadrants.
     *
     * The values come from numpy's `arctanh` (numpy 1.26.4); Python's `cmath.atanh` gives the same values.
     */
    @Test
    fun testAtanhOfComplexNumbersInAllQuadrants() {
        val cases = listOf(
            Complex(1.0, 1.0) to Complex(0.40235947810852507, 1.0172219678978514),
            Complex(-2.0, 0.5) to Complex(-0.500370000052531, 1.421546861001807),
            Complex(0.5, -2.0) to Complex(0.09641562020299617, -1.1265564408348223),
            Complex(0.0, 3.0) to Complex(0.0, 1.2490457723982544),
            Complex(-0.25, -0.75) to Complex(-0.15899719167999918, -0.6629088318340163),
        )
        for ((z, expected) in cases) {
            val result = atanh(z)
            assertEquals(expected.real, result.real, 1e-12, "real part of atanh($z)")
            assertEquals(expected.imaginary, result.imaginary, 1e-12, "imaginary part of atanh($z)")
        }
    }

    /**
     * Verifies that [atanh] inverts tanh and returns the principal value.
     *
     * tanh repeats every iπ, so many values w satisfy tanh(w) = z. The principal value is the one whose
     * imaginary part lies between -π/2 and π/2; together, the two checks leave only one correct answer.
     */
    @Test
    fun testAtanhInvertsTanhWithinThePrincipalRange() {
        for (z in grid) {
            val w = atanh(z)
            assertTrue(w.imaginary in -PI / 2..PI / 2, "imaginary part of atanh($z) = $w is outside [-π/2, π/2]")
            val back = tanhReference(w)
            val tolerance = 1e-12 * maxOf(1.0, z.magnitude())
            assertEquals(z.real, back.real, tolerance, "real part of tanh(atanh($z))")
            assertEquals(z.imaginary, back.imaginary, tolerance, "imaginary part of tanh(atanh($z))")
        }
    }

    /**
     * Verifies that [atanh] is an odd function: atanh(-z) = -atanh(z).
     */
    @Test
    fun testAtanhIsOdd() {
        for (z in grid) {
            val result = atanh(-z)
            val expected = -atanh(z)
            assertEquals(expected.real, result.real, 1e-12, "real part of atanh(-z) for z = $z")
            assertEquals(expected.imaginary, result.imaginary, 1e-12, "imaginary part of atanh(-z) for z = $z")
        }
    }

    /**
     * Verifies that the [atanh] of a conjugate is the conjugate of the [atanh].
     */
    @Test
    fun testAtanhOfConjugateIsConjugateOfAtanh() {
        for (z in grid) {
            val result = atanh(z.conjugate())
            val expected = atanh(z).conjugate()
            assertEquals(expected.real, result.real, 1e-12, "real part of atanh(conjugate) for z = $z")
            assertEquals(expected.imaginary, result.imaginary, 1e-12, "imaginary part of atanh(conjugate) for z = $z")
        }
    }

    /**
     * Verifies that on the real axis between -1 and 1, [atanh] gives the real inverse hyperbolic tangent.
     */
    @Test
    fun testAtanhOnTheRealAxisMatchesRealAtanh() {
        for (i in -19..19) {
            val x = i * 0.05
            val result = atanh(Complex(x, 0.0))
            assertEquals(kotlin.math.atanh(x), result.real, 1e-12, "real part of atanh($x)")
            assertEquals(0.0, result.imaginary, 1e-12, "imaginary part of atanh($x)")
        }
    }

    /**
     * Verifies that on the imaginary axis, atanh(i·y) = i·atan(y), using the real arctangent.
     */
    @Test
    fun testAtanhOnTheImaginaryAxisIsIAtan() {
        for (i in -20..20) {
            val y = i * 0.25
            val result = atanh(Complex(0.0, y))
            assertEquals(0.0, result.real, 1e-12, "real part of atanh(${y}i)")
            assertEquals(kotlin.math.atan(y), result.imaginary, 1e-12, "imaginary part of atanh(${y}i)")
        }
    }

    @Test
    fun testAtanhOfComplexNumber() {
        val z = Complex(0.5, 0.5)
        val result = atanh(z)
        
        // Calculate expected values using the formula: atanh(z) = 0.5 * ln((1+z)/(1-z))
        val one = Complex(1.0, 0.0)
        val numerator = one + z
        val denominator = one - z
        val fraction = numerator / denominator
        val expected = ln(fraction) * Complex(0.5, 0.0)
        
        assertEquals(expected.real, result.real, 1e-10)
        assertEquals(expected.imaginary, result.imaginary, 1e-10)
    }
    
    @Test
    fun testAtanhIdentity() {
        // Test the identity: tanh(atanh(z)) = z for |z| < 1
        val z = Complex(0.3, 0.4)
        
        // Calculate atanh(z)
        val atanhZ = atanh(z)
        
        // Calculate tanh(atanh(z))
        val result = tanh(atanhZ)
        
        assertEquals(z.real, result.real, 1e-10)
        assertEquals(z.imaginary, result.imaginary, 1e-10)
    }
}