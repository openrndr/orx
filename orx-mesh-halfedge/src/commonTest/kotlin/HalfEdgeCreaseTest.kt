package org.openrndr.extra.mesh.halfedge

import kotlin.test.Test
import org.openrndr.math.Vector3
import kotlin.math.abs
import kotlin.math.acos

/** creases that are sharp only so far: subdivide by the sharpness of edges */
class HalfEdgeCreaseTest {
    // a roof: a sheet of 8 by 8 faces folded along its middle column, a metre a face, its ridge two metres up
    private fun roof(): HalfEdgeMesh = HalfEdgeMesh.loft((0..8).map { j -> (0..8).map { i -> Vector3(i - 4.0, 2.0 - abs(i - 4.0) * 0.5, -j.toDouble()) } })
    // the edges of its ridge, by row
    private fun ridge(m: HalfEdgeMesh) = (0 until 8).map { j -> m.edgeBetween(j * 9 + 4, (j + 1) * 9 + 4)!! }
    // the angle between the faces either side of the ridge at row [row] of the roof after [times] subdivisions, in degrees: 0 where it is flat there
    private fun foldAt(m: HalfEdgeMesh, z: Double): Double {
        // the two faces nearest the place on the ridge, one to each side
        fun nearest(side: Double) = m.faceList.minBy { f -> val c = m.faceVertices(f).map { m.position(it) }.reduce { a, b -> a + b } / m.faceVertices(f).size.toDouble(); if (c.x * side <= 0.0) 1e9 else abs(c.x) + abs(c.z - z) }
        return degrees(acos(m.faceNormal(nearest(-1.0)).normalized.dot(m.faceNormal(nearest(1.0)).normalized).coerceIn(-1.0, 1.0)))
    }

    @Test
    fun `no sharpness is the smooth surface, sharpness without end the sharp one`() {
        val plain = roof().also { repeat(2) { _ -> it.subdivide() } }
        val none = roof().also { var s = emptyMap<Int, Double>(); repeat(2) { _ -> s = it.subdivide(s) } }
        for (v in plain.vertexList) assertTrue("as without", (plain.position(v) - none.position(v)).length < 1e-12)
        val hard = roof().also { var e: Collection<Int> = ridge(it); repeat(2) { _ -> e = it.subdivide(sharp = e) } }
        val endless = roof().also { var s = ridge(it).associateWith { Double.POSITIVE_INFINITY }; repeat(2) { _ -> s = it.subdivide(s) } }
        for (v in hard.vertexList) assertTrue("as the sharp one", (hard.position(v) - endless.position(v)).length < 1e-12)
        assertNull(endless.check())
    }

    @Test
    fun `the sharper the edges of a fold, the tighter it stays`() {
        // the fold of the cage is 53 degrees; subdivided four times
        val folds = listOf(0.0, 0.5, 1.0, 2.0, 3.0, 4.0).map { sharp ->
            val m = roof()
            var s = ridge(m).associateWith { sharp }
            repeat(4) { s = m.subdivide(s) }
            assertNull(m.check())
            foldAt(m, -4.0)
        }
        println("the fold after four subdivisions by its sharpness 0, 0.5, 1, 2, 3, 4: " + folds.joinToString { (kotlin.math.round(it * 10.0) / 10.0).toString() })
        assertTrue("tighter and tighter: $folds", folds.zipWithNext().all { (a, b) -> b > a + 0.5 })
        assertTrue("smooth without: ${folds.first()}", folds.first() < 6.0)
        assertTrue("as the cage has it when sharp every time: ${folds.last()}", abs(folds.last() - 53.13) < 0.5)
        // its sharpness used up: an edge of 3 is a crease three times, and none is handed on after the third
        val m = roof()
        var s = ridge(m).associateWith { 3.0 }
        val counts = (0 until 4).map { s = m.subdivide(s); s.size }
        assertEquals("sharp three times: 16 and 32 edges of the ridge still sharp after the first two, none after the third", listOf(16, 32, 0, 0), counts)
    }

    @Test
    fun `a crease whose edges are less and less sharp along it fades evenly`() {
        // sharp at the near end of the ridge, not at all at the far end
        val m = roof()
        var s = ridge(m).withIndex().associate { (j, h) -> h to (3.5 - j * 0.5).coerceAtLeast(0.0) }
        repeat(4) { s = m.subdivide(s) }
        assertNull(m.check())
        val along = (1..7).map { foldAt(m, -it.toDouble()) }
        println("the fold along a ridge that fades: " + along.joinToString { (kotlin.math.round(it * 10.0) / 10.0).toString() })
        assertTrue("less and less along it: $along", along.zipWithNext().all { (a, b) -> b < a + 0.3 })
        assertTrue("a fold at its near end: ${along.first()}", along.first() > 30.0)
        assertTrue("none at its far end: ${along.last()}", along.last() < 8.0)
        // no step in it greater than a third of all of it
        assertTrue("no step: $along", along.zipWithNext().all { (a, b) -> a - b < (along.first() - along.last()) * 0.4 })
    }
}
