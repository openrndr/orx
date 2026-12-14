import org.openrndr.extra.integralimage.IntegralImage
import org.openrndr.shape.IntRectangle
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals

class TestIntegralImage {
    private fun bruteForceSum(values: Array<LongArray>, area: IntRectangle): Long {
        var sum = 0L
        for (y in area.y until area.y + area.height) {
            for (x in area.x until area.x + area.width) {
                if (y in values.indices && x in values[y].indices) {
                    sum += values[y][x]
                }
            }
        }
        return sum
    }

    @Test
    fun `integral holds the sums from the origin`() {
        val ii = IntegralImage.fromValues(4, 3) { _, _ -> 1L }
        for (y in 0 until 3) {
            for (x in 0 until 4) {
                assertEquals(((x + 1) * (y + 1)).toLong(), ii.integral[x + y * 4])
            }
        }
    }

    @Test
    fun `sum of the whole image`() {
        val ii = IntegralImage.fromValues(4, 4) { _, _ -> 1L }
        assertEquals(16L, ii.sum(IntRectangle(0, 0, 4, 4)))
    }

    @Test
    fun `sum of a single pixel is its value`() {
        val ii = IntegralImage.fromValues(5, 4) { x, y -> (x + 10 * y).toLong() }
        for (y in 0 until 4) {
            for (x in 0 until 5) {
                assertEquals((x + 10 * y).toLong(), ii.sum(IntRectangle(x, y, 1, 1)))
            }
        }
    }

    @Test
    fun `sum of every rectangle matches a brute force sum`() {
        val random = Random(0)
        val width = 7
        val height = 5
        val values = Array(height) { LongArray(width) { random.nextLong(0, 256) } }
        val ii = IntegralImage.fromValues(width, height) { x, y -> values[y][x] }

        for (y in 0 until height) for (x in 0 until width) {
            for (h in 1..height - y) for (w in 1..width - x) {
                val area = IntRectangle(x, y, w, h)
                assertEquals(bruteForceSum(values, area), ii.sum(area), "sum of $area")
            }
        }
    }

    @Test
    fun `parts outside the image add nothing`() {
        val ii = IntegralImage.fromValues(4, 4) { _, _ -> 1L }
        assertEquals(4L, ii.sum(IntRectangle(-2, -2, 4, 4)))
        assertEquals(4L, ii.sum(IntRectangle(2, 2, 10, 10)))
        assertEquals(16L, ii.sum(IntRectangle(-5, -5, 20, 20)))
        assertEquals(0L, ii.sum(IntRectangle(10, 10, 2, 2)))
        assertEquals(0L, ii.sum(IntRectangle(-3, 0, 2, 2)))
    }

    @Test
    fun `empty area sums to zero`() {
        val ii = IntegralImage.fromValues(4, 4) { _, _ -> 1L }
        assertEquals(0L, ii.sum(IntRectangle(1, 1, 0, 3)))
    }
}
