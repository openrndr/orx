package org.openrndr.extra.mesh.halfedge

import kotlin.test.Test
import org.openrndr.math.Vector3
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** surfaces from a network of curves: fields filled between curves, patches joined along those they share */
class HalfEdgePatchesTest {
    private fun line(a: Vector3, b: Vector3, n: Int) = (0..n).map { a + (b - a) * (it.toDouble() / n) }
    private fun rimLength(m: HalfEdgeMesh) = m.edgeList.count { m.isBoundary(it) }

    @Test
    fun `between four curves a patch whose rims are the curves, flat where they are`() {
        // an arch to the south and to the north, straight sides: a barrel
        fun arch(z: Double) = (0..8).map { Vector3(-4.0 * cos(PI * it / 8), 4.0 * sin(PI * it / 8), z) }
        val south = arch(0.0); val north = arch(10.0)
        val west = line(south.first(), north.first(), 5); val east = line(south.last(), north.last(), 5)
        // round it, some of them from their other end
        val grids = between(listOf(south, east.reversed(), north, west))
        assertEquals(1, grids.size)
        val g = grids[0]
        assertEquals(6, g.size); assertEquals(9, g[0].size)
        for (i in 0..8) { assertTrue((g[0][i] - south[i]).length < 1e-12); assertTrue((g[5][i] - north[i]).length < 1e-12) }
        for (row in g) for (p in row) assertEquals("on the barrel", 4.0, Vector3(p.x, p.y, 0.0).length, 1e-9)
        // a flat field stays flat, and evenly spaced where its curves are
        val flat = between(listOf(line(Vector3.ZERO, Vector3(6.0, 0.0, 0.0), 3), line(Vector3(6.0, 0.0, 0.0), Vector3(6.0, 0.0, 4.0), 2), line(Vector3(6.0, 0.0, 4.0), Vector3(0.0, 0.0, 4.0), 3), line(Vector3(0.0, 0.0, 4.0), Vector3.ZERO, 2)))[0]
        assertTrue((flat[1][1] - Vector3(2.0, 0.0, 2.0)).length < 1e-12)
        val mesh = HalfEdgeMesh.patches(grids)
        assertNull(mesh.check())
        assertEquals(40, mesh.faceList.size)
        // as a loft: seen from the side that along its rows crossed with from row to row points to, here from within
        fun outward(m: HalfEdgeMesh) = m.faceList.map { f -> m.faceMiddle(f).let { c -> m.faceNormal(f).dot(Vector3(c.x, c.y, 0.0)) } }
        assertTrue("seen from within", outward(mesh).all { it < 0.0 })
        assertTrue("and turned over, from outside", outward(HalfEdgeMesh.patches(grids, flipped = true)).all { it > 0.0 })
    }

    @Test
    fun `patches that share a curve are one mesh along it, facing the same way`() {
        // two fields either side of a ridge, the second given the other way round
        val ridge = line(Vector3(0.0, 3.0, 0.0), Vector3(0.0, 3.0, 8.0), 4)
        val left = line(Vector3(-5.0, 0.0, 0.0), Vector3(-5.0, 0.0, 8.0), 4); val right = line(Vector3(5.0, 0.0, 0.0), Vector3(5.0, 0.0, 8.0), 4)
        val a = between(listOf(line(left.first(), ridge.first(), 3), ridge, line(ridge.last(), left.last(), 3), left))
        val b = between(listOf(right, line(right.last(), ridge.last(), 3), ridge, line(ridge.first(), right.first(), 3)))
        val mesh = HalfEdgeMesh.patches(a + b)
        assertNull(mesh.check())
        assertEquals("the ridge's five points once: 4 by 5 and 4 by 5 less 5", 35, mesh.vertexList.size)
        assertEquals(24, mesh.faceList.size)
        assertEquals("one rim round both", 20, rimLength(mesh))
        val ups = mesh.faceList.map { mesh.faceNormal(it).y }
        assertTrue("both seen from the same side: $ups", ups.all { it > 0.0 } || ups.all { it < 0.0 })
        assertEquals(setOf(0, 1), mesh.faceList.map { mesh.group(it) }.toSet())
        // the edges along the ridge, for a crease
        val along = mesh.edgesAlong(ridge)
        assertEquals(4, along.size)
        assertTrue(along.all { h -> abs(mesh.position(mesh.origin[h]).x) < 1e-9 && abs(mesh.position(mesh.target(h)).x) < 1e-9 })
        // rounded across it without, kept with: how far the ridge's middle comes down
        fun ridgeAfter(sharp: Boolean): Double {
            val m = HalfEdgeMesh.patches(a + b)
            var s = if (sharp) m.edgesAlong(ridge).associateWith { 9.0 } else emptyMap()
            repeat(3) { s = m.subdivide(s) }
            return m.vertexList.filter { abs(m.position(it).z - 4.0) < 1e-6 }.maxOf { m.position(it).y }
        }
        assertEquals("a crease stays where it was drawn", 3.0, ridgeAfter(true), 1e-9)
        assertTrue("and without it is rounded off: ${ridgeAfter(false)}", ridgeAfter(false) < 2.7)
    }

    @Test
    fun `between three curves a patch for each corner, about the middle of the field`() {
        // three arches from foot to foot of a tripod, and the field between them, a vault on three feet
        val feet = (0 until 3).map { Vector3(6.0 * cos(2 * PI * it / 3), 0.0, 6.0 * sin(2 * PI * it / 3)) }
        fun arch(a: Vector3, b: Vector3) = (0..6).map { t -> (a + (b - a) * (t / 6.0)).let { Vector3(it.x, 4.0 * sin(PI * t / 6.0), it.z) } }
        val arches = (0 until 3).map { arch(feet[it], feet[(it + 1) % 3]) }
        val grids = between(arches)
        assertEquals(3, grids.size)
        for (g in grids) { assertEquals(4, g.size); assertEquals(4, g[0].size) }
        val mesh = HalfEdgeMesh.patches(grids)
        assertNull(mesh.check())
        assertEquals(27, mesh.faceList.size)
        assertEquals("the arches are its rim", 18, rimLength(mesh))
        val middle = mesh.vertexList.single { mesh.outgoing(it).size == 3 && mesh.outgoing(it).none { h -> mesh.isBoundary(h) } }
        assertTrue("its middle over the feet, above the arches' crowns: ${mesh.position(middle)}", mesh.position(middle).let { abs(it.x) < 1e-9 && abs(it.z) < 1e-9 && it.y > 4.0 })
        val ups = mesh.faceList.map { mesh.faceNormal(it).y }
        assertTrue(ups.all { it > 0.0 } || ups.all { it < 0.0 })
        // curves of an even number of points have no middle
        assertTrue(runCatching { between((0 until 3).map { k -> line(feet[k], feet[(k + 1) % 3], 5) }) }.isFailure)
        assertTrue("and curves that do not meet are no field", runCatching { between(listOf(arches[0], arches[1], line(Vector3(9.0, 0.0, 9.0), Vector3(8.0, 0.0, 9.0), 6))) }.isFailure)
    }

    @Test
    fun `a curve that is one point is a point the patch comes to`() {
        // a cone: its rim in four quarters, each with two lines to the tip, and the tip for the fourth side
        val tip = Vector3(0.0, 5.0, 0.0)
        fun rim(k: Int) = (0..4).map { (PI / 2 * (k + it / 4.0)).let { a -> Vector3(3.0 * cos(a), 0.0, 3.0 * sin(a)) } }
        val grids = (0 until 4).flatMap { k -> rim(k).let { r -> between(listOf(r, line(r.last(), tip, 3), List(5) { tip }, line(tip, r.first(), 3))) } }
        val mesh = HalfEdgeMesh.patches(grids)
        assertNull(mesh.check())
        assertEquals("one tip", 1, mesh.vertexList.count { (mesh.position(it) - tip).length < 1e-9 })
        assertEquals("16 round the rim, twice 16 between, and the tip", 49, mesh.vertexList.size)
        assertEquals("triangles at the tip, quads below", 16, mesh.faceList.count { mesh.faceVertices(it).size == 3 })
        assertEquals(32, mesh.faceList.count { mesh.faceVertices(it).size == 4 })
        assertEquals(16, rimLength(mesh))
        val out = mesh.faceList.map { f -> mesh.faceNormal(f).dot(mesh.faceMiddle(f).let { Vector3(it.x, 0.0, it.z) }) }
        assertTrue(out.all { it > 0.0 } || out.all { it < 0.0 })
    }

    @Test
    fun `pulled through, the rounded surface goes through the curves as they were drawn`() {
        fun arch(z: Double, high: Double) = (0..6).map { Vector3(-6.0 * cos(PI * it / 6), high * sin(PI * it / 6), z) }
        val sections = listOf(arch(0.0, 5.0), arch(6.0, 8.0), arch(12.0, 4.0), arch(18.0, 6.0))
        val grids = (0 until 3).flatMap { k -> between(listOf(sections[k], line(sections[k].last(), sections[k + 1].last(), 2), sections[k + 1], line(sections[k + 1].first(), sections[k].first(), 2))) }
        val crown = Vector3(0.0, 8.0, 6.0)
        fun crownAfter(m: HalfEdgeMesh): Double { repeat(3) { m.subdivide() }; return m.vertexList.minOf { (m.position(it) - crown).length } }
        val rounded = crownAfter(HalfEdgeMesh.patches(grids))
        assertTrue("rounded, the surface is inside of the crown of the high arch: $rounded", rounded > 0.5)
        val pulled = HalfEdgeMesh.patches(grids)
        val drawn = pulled.vertexList.map { pulled.position(it) }
        val miss = pulled.pullThrough()
        assertTrue("through every point it was drawn by: $miss", miss < 1e-3)
        assertNull(pulled.check())
        repeat(3) { pulled.subdivide() }
        assertTrue("the crown among them", pulled.vertexList.minOf { (pulled.position(it) - crown).length } < 1e-3)
        for ((v, p) in drawn.withIndex()) assertTrue((pulled.position(v) - p).length < 1e-3)
    }

    @Test
    fun `a band that comes back to itself turned over has one side only`() {
        // a Moebius band in four patches
        fun at(a: Double, s: Double) = Vector3((4.0 + s * cos(a / 2)) * cos(a), s * sin(a / 2), (4.0 + s * cos(a / 2)) * sin(a))
        val grids = (0 until 4).map { k -> (0..1).map { j -> (0..4).map { i -> at(2 * PI * (k + i / 4.0) / 4, j * 2.0 - 1.0) } } }
        assertTrue(runCatching { HalfEdgeMesh.patches(grids, merge = 1e-9) }.isFailure)
    }
}
