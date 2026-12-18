package org.openrndr.extra.math.matrix

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class MatrixStackTest {

    private fun matrixOf(vararg rows: DoubleArray): Matrix =
        Matrix(rows.size, rows[0].size) { row, column -> rows[row][column] }

    private fun assertMatrixEquals(expected: Matrix, actual: Matrix) {
        assertEquals(expected.rows, actual.rows, "rows")
        assertEquals(expected.cols, actual.cols, "columns")
        for (row in 0 until expected.rows) {
            assertContentEquals(expected.data[row], actual.data[row], "row $row")
        }
    }

    private val column = matrixOf(doubleArrayOf(1.0), doubleArrayOf(2.0))
    private val row = matrixOf(doubleArrayOf(1.0, 2.0))
    private val square = matrixOf(doubleArrayOf(3.0, 4.0), doubleArrayOf(5.0, 6.0))

    @Test
    fun hstackPlacesMatricesSideBySide() {
        val result: Matrix = listOf(column, square).hstack()
        val expected = matrixOf(
            doubleArrayOf(1.0, 3.0, 4.0),
            doubleArrayOf(2.0, 5.0, 6.0)
        )
        assertMatrixEquals(expected, result)
    }

    @Test
    fun vstackPlacesMatricesOnTopOfEachOther() {
        val result: Matrix = listOf(row, square).vstack()
        val expected = matrixOf(
            doubleArrayOf(1.0, 2.0),
            doubleArrayOf(3.0, 4.0),
            doubleArrayOf(5.0, 6.0)
        )
        assertMatrixEquals(expected, result)
    }

    @Test
    fun stackingASingleMatrixGivesAnIndependentCopy() {
        val h = listOf(square).hstack()
        val v = listOf(square).vstack()
        assertMatrixEquals(square, h)
        assertMatrixEquals(square, v)

        h[0, 0] = 100.0
        v[0, 0] = 100.0
        assertEquals(3.0, square[0, 0])
    }

    @Test
    fun stackingAnEmptyListFails() {
        assertFailsWith<IllegalArgumentException> { emptyList<Matrix>().hstack() }
        assertFailsWith<IllegalArgumentException> { emptyList<Matrix>().vstack() }
    }

    @Test
    fun stackingMatricesOfDifferentSizesFails() {
        // a single row (1 x 2) can not be placed next to 2 rows
        assertFailsWith<IllegalArgumentException> { listOf(row, square).hstack() }
        // a single column (2 x 1) can not be placed above 2 columns
        assertFailsWith<IllegalArgumentException> { listOf(column, square).vstack() }
    }
}
