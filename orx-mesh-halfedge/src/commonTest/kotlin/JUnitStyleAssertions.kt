package org.openrndr.extra.mesh.halfedge

/*
 * Assertions in the order of JUnit, the message first, for the tests that came from simplex
 */

internal fun assertEquals(expected: Any?, actual: Any?) = kotlin.test.assertEquals(expected, actual)
internal fun assertEquals(message: String?, expected: Any?, actual: Any?) = kotlin.test.assertEquals(expected, actual, message)
internal fun assertEquals(expected: Double, actual: Double, delta: Double) = kotlin.test.assertEquals(expected, actual, delta)
internal fun assertEquals(message: String?, expected: Double, actual: Double, delta: Double) = kotlin.test.assertEquals(expected, actual, delta, message)
internal fun assertTrue(condition: Boolean) = kotlin.test.assertTrue(condition)
internal fun assertTrue(message: String?, condition: Boolean) = kotlin.test.assertTrue(condition, message)
internal fun assertNull(actual: Any?) = kotlin.test.assertNull(actual)
internal fun assertNull(message: String?, actual: Any?) = kotlin.test.assertNull(actual, message)
