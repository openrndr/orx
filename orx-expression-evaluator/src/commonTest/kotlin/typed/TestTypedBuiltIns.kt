package typed

import org.openrndr.color.ColorRGBa
import org.openrndr.extra.expressions.ExpressionProblem.Kind
import org.openrndr.extra.expressions.builtInFunctions
import org.openrndr.extra.expressions.evaluateExpression
import org.openrndr.extra.expressions.typed.ExpressionException
import org.openrndr.extra.expressions.typed.checkTypedExpression
import org.openrndr.extra.expressions.typed.compileTypedExpression
import org.openrndr.extra.expressions.typed.evaluateTypedExpression
import org.openrndr.math.Vector2
import org.openrndr.math.Vector3
import org.openrndr.math.Vector4
import kotlin.math.abs
import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class TestTypedBuiltIns {
    private fun eval(expression: String, vararg constants: Pair<String, Any>) =
        evaluateTypedExpression(expression, constants.toMap()::get)

    @Test
    fun `every built-in function of the untyped evaluator gives the same in the typed evaluator`() {
        val arguments = listOf(0.3, 0.7, 1.9, 2.6, 0.45)
        for ((name, arities) in builtInFunctions) {
            for (n in arities) {
                val expression = "$name(${arguments.take(n).joinToString(", ")})"
                assertTrue(checkTypedExpression(expression, emptySet()).isEmpty(), "$expression is checked as it is")
                val typed = eval(expression) as Double
                if (name == "random") {
                    val (low, high) = if (n == 0) 0.0 to 1.0 else 0.3 to 0.7
                    assertTrue(typed in low..<high, "$expression is $typed")
                } else {
                    val untyped = evaluateExpression(expression)!!
                    assertTrue(abs(typed - untyped) <= 1E-12 * max(1.0, abs(untyped)), "$expression: $typed, not $untyped")
                }
            }
        }
    }

    @Test
    fun `the functions of the untyped evaluator, of numbers and of vectors`() {
        assertEquals(15.0, eval("map(0, 1, 10, 20, 0.5)"))
        assertEquals(Vector2(15.0, 20.0), eval("map(0, 1, 10, 20, vec2(0.5, 1))"))
        assertEquals(15.0, eval("sum(1, 2, 3, 4, 5)"))
        assertEquals(Vector2(6.0, 9.0), eval("sum(vec2(1, 2), vec2(2, 3), vec2(3, 4))"))
        assertEquals(1.0, eval("min(5, 4, 3, 2, 1)"))
        assertEquals(Vector2(0.0, 2.0), eval("min(vec2(1, 5), vec2(3, 2), vec2(0, 9))"))
        assertEquals(5.0, eval("max(1, 5, 3, 2)"))
        // a number stands for every component, now also with min and max of two
        assertEquals(Vector3(0.0, 0.5, 0.0), eval("max(vec3(-1, 0.5, -2), 0)"))
        assertEquals(5.0, eval("length(3, 4)"))
        assertEquals(3.0, eval("length(1, 2, 2)"))
        assertEquals(2.0, eval("length(1, 1, 1, 1)"))
        repeat(1000) {
            val r = eval("random(5, 6)") as Double
            assertTrue(r in 5.0..<6.0)
            val v = eval("random(vec2(0, 10), vec2(1, 20))") as Vector2
            assertTrue(v.x in 0.0..<1.0 && v.y >= 10.0 && v.y < 20.0)
        }
        assertFailsWith<ExpressionException> { eval("length(vec2(1, 2), 3)") }
        assertFailsWith<ExpressionException> { eval("min(vec2(1, 2), vec3(1, 2, 3))") }
        // the arguments they take, also when checked
        assertEquals(listOf(Triple(Kind.WRONG_ARGUMENTS, "sum(1, 2)", "sum takes 3 to 5 arguments, not 2")),
            checkTypedExpression("sum(1, 2)", emptySet()).map { Triple(it.kind, "sum(1, 2)".substring(it.start, it.end), it.message) })
        assertEquals(listOf(Kind.WRONG_ARGUMENTS), checkTypedExpression("min(1)", emptySet()).map { it.kind })
        assertTrue(checkTypedExpression("map(a, b, c, d, e)", setOf("a", "b", "c", "d", "e")).isEmpty())
    }

    @Test
    fun `numbers give what Kotlin gives, also when compiled without boxing them`() {
        val values = mutableMapOf<String, Any>()
        val f = compileTypedExpression(
            "length(a, b) + length(a, b, c) + length(a, b, c, a) + sum(a, b, c) + sum(a, b, c, a) + sum(a, b, c, a, b) + " +
                    "min(a, b) + min(a, b, c) + min(c, b, a, b) + min(b, c, a, c, b) + " +
                    "max(a, b) + max(a, b, c) + max(c, b, a, b) + max(b, c, a, c, b) + map(a, b, c, a, 0.25)",
            values::get
        )
        for ((a, b, c) in listOf(Triple(1.0, 2.0, 3.0), Triple(-4.5, 0.25, 8.0), Triple(3.0, -3.0, 0.0))) {
            values["a"] = a; values["b"] = b; values["c"] = c
            val kotlin = Vector2(a, b).length + Vector3(a, b, c).length + Vector4(a, b, c, a).length +
                    (a + b + c) + (a + b + c + a) + (a + b + c + a + b) +
                    minOf(a, b) + minOf(a, b, c) + minOf(a, b, c) + minOf(a, b, c) +
                    maxOf(a, b) + maxOf(a, b, c) + maxOf(a, b, c) + maxOf(a, b, c) + org.openrndr.math.map(a, b, c, a, 0.25)
            assertEquals(kotlin, f())
        }
        // vectors and missing values among four or five arguments
        assertEquals(Vector2(4.0, 9.0), eval("max(vec2(1, 5), vec2(3, 2), vec2(0, 9), vec2(4, 0))"))
        val missing = assertFailsWith<ExpressionException> { eval("map(0, 1, 10, 20, nope)") }
        assertEquals(listOf(Kind.UNKNOWN_VALUE), missing.problems.map { it.kind })
    }

    @Test
    fun `the swizzles of vectors, w and every pair of two of x, y and z`() {
        assertEquals(4.0, eval("vec4(1, 2, 3, 4).w"))
        val pairs = mapOf("xy" to Vector2(1.0, 2.0), "yx" to Vector2(2.0, 1.0), "xz" to Vector2(1.0, 3.0),
            "zx" to Vector2(3.0, 1.0), "yz" to Vector2(2.0, 3.0), "zy" to Vector2(3.0, 2.0))
        for ((swizzle, expected) in pairs) {
            assertEquals(expected, eval("vec3(1, 2, 3).$swizzle"), "vec3 $swizzle")
            assertEquals(expected, eval("vec4(1, 2, 3, 4).$swizzle"), "vec4 $swizzle")
        }
        assertEquals(Vector3(1.0, 2.0, 3.0), eval("vec3(1, 2, 3).xyz"))
        assertEquals(Vector3(1.0, 2.0, 3.0), eval("vec4(1, 2, 3, 4).xyz"))
        // those there were
        assertEquals(Vector2(2.0, 1.0), eval("vec2(1, 2).yx"))
        assertEquals(Vector3(1.0, 1.0, 2.0), eval("vec2(1, 2).xxy"))
        assertEquals(5.0, eval("vec2(3, 4).length"))
        // the swizzles of OPENRNDR to homogeneous coordinates and back, as in `m * p.xyz1`
        assertEquals(Vector3(1.0, 2.0, 0.0), eval("vec2(1, 2).xy0"))
        assertEquals(Vector3(1.0, 2.0, 1.0), eval("vec2(1, 2).xy1"))
        assertEquals(Vector4(1.0, 2.0, 0.0, 0.0), eval("vec2(1, 2).xy00"))
        assertEquals(Vector4(1.0, 2.0, 0.0, 1.0), eval("vec2(1, 2).xy01"))
        assertEquals(Vector4(1.0, 2.0, 3.0, 0.0), eval("vec3(1, 2, 3).xyz0"))
        assertEquals(Vector4(1.0, 2.0, 3.0, 1.0), eval("vec3(1, 2, 3).xyz1"))
        assertEquals(Vector3(1.0, 2.0, 3.0), eval("vec4(2, 4, 6, 2).div"))
        val p = Vector3(1.0, 2.0, 3.0)
        assertEquals(Vector3(11.0, 2.0, 3.0), eval("(translate(vec3(10, 0, 0)) * p.xyz1).div", "p" to p))
        assertEquals(Vector3(10.0, 0.0, 0.0), eval("(translate(vec3(10, 0, 0)) * vec2(0, 0).xy01).xyz"))
        // not every combination, like the vectors of OPENRNDR
        for (wrong in listOf("vec2(1, 2).z", "vec3(1, 2, 3).w", "vec4(1, 2, 3, 4).wzyx", "vec3(1, 2, 3).zyx")) {
            assertFailsWith<ExpressionException>(wrong) { eval(wrong) }
        }
    }

    @Test
    fun `a color of three numbers`() {
        assertEquals(ColorRGBa(0.1, 0.2, 0.3, 1.0), eval("rgb(0.1, 0.2, 0.3)"))
        assertEquals(ColorRGBa(0.5, 0.5, 0.5, 1.0), eval("rgb(0.5)"))
        assertTrue(checkTypedExpression("rgb(r, g, b)", setOf("r", "g", "b")).isEmpty())
        assertFailsWith<ExpressionException> { eval("rgb(vec2(1, 2), 3, 4)") }
    }

    @Test
    fun `dropLast drops the last elements`() {
        assertEquals("hel", eval("\"hello\".dropLast(2)"))
        assertEquals(listOf(1.0, 2.0), eval("[1, 2, 3].dropLast(1)"))
        assertEquals("lo", eval("\"hello\".takeLast(2)"))
        assertEquals(listOf(3.0), eval("[1, 2, 3].takeLast(1)"))
    }
}
