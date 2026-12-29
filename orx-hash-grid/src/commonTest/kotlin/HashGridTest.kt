package org.openrndr.extra.hashgrid

import org.openrndr.math.Vector2
import org.openrndr.math.Vector3
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class HashGridTest {
    @Test
    fun ignoredCellDoesNotHideNearbyPoints() {
        val grid = HashGrid(1.0)
        val query = Vector2(0.65, 0.0)
        grid.insert(query, "a")
        assertTrue(grid.isFree(query, setOf("a")))
        grid.insert(Vector2(0.75, 0.0), "b")
        assertFalse(grid.isFree(query, setOf("a")))
        assertTrue(grid.isFree(query, setOf("a", "b")))
    }

    @Test
    fun ignoredCellDoesNotHideNearbyPointsIn3D() {
        val grid = HashGrid3D(1.0)
        val query = Vector3(0.0, 0.0, 0.55)
        grid.insert(query, "a")
        assertTrue(grid.isFree(query, setOf("a")))
        grid.insert(Vector3(0.0, 0.0, 0.6), "b")
        assertFalse(grid.isFree(query, setOf("a")))
        assertTrue(grid.isFree(query, setOf("a", "b")))
    }

    @Test
    fun negativeBoundaryBelongsToTheCellStartingThere() {
        val grid = HashGrid(1.0)
        val point = Vector2(-grid.cellSize, 0.0)
        grid.insert(point)
        assertTrue(point in assertNotNull(grid.cell(point)).bounds)

        val grid3D = HashGrid3D(1.0)
        val point3D = Vector3(0.0, 0.0, -grid3D.cellSize)
        grid3D.insert(point3D)
        assertTrue(point3D in assertNotNull(grid3D.cell(point3D)).bounds)
    }

    @Test
    fun randomUsesTheSuppliedGeneratorWithinACell() {
        val random = object : Random() {
            var pointSelections = 0

            override fun nextBits(bitCount: Int) = 0

            override fun nextInt(until: Int): Int {
                if (until == 2) pointSelections++
                return until - 1
            }
        }
        val grid = HashGrid(1.0)
        grid.insert(Vector2.ZERO)
        grid.insert(Vector2(0.1, 0.0))
        val grid3D = HashGrid3D(1.0)
        grid3D.insert(Vector3.ZERO)
        grid3D.insert(Vector3(0.0, 0.0, 0.1))

        val point = grid.random(random)
        val point3D = grid3D.random(random)
        assertEquals(2, random.pointSelections)
        assertEquals(Vector2(0.1, 0.0), point)
        assertEquals(Vector3(0.0, 0.0, 0.1), point3D)
    }
}
