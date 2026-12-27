package org.openrndr.extra.mesh.halfedge

import kotlin.test.Test
import org.openrndr.math.Vector2
import org.openrndr.math.Vector3
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** surfaces from curves: a skin through sections, a section along a path and between two rails */
class HalfEdgeLoftTest {
    private fun circle(n: Int, r: Double) = List(n) { Vector2(r * cos(2.0 * PI * it / n), r * sin(2.0 * PI * it / n)) }

    @Test
    fun `a curve through points goes through them, evenly`() {
        val through = listOf(Vector3(0.0, 0.0, 0.0), Vector3(1.0, 2.0, 0.0), Vector3(4.0, 2.5, 1.0), Vector3(9.0, 0.0, 0.0))
        val curve = curveThrough(through, 200)
        assertEquals(200, curve.size)
        assertTrue("from the first to the last", (curve.first() - through.first()).length < 1e-9 && (curve.last() - through.last()).length < 1e-9)
        for (p in through) assertTrue("near $p: ${curve.minOf { (it - p).length }}", curve.minOf { (it - p).length } < 0.06)
        val steps = curve.zipWithNext { a, b -> (b - a).length }
        assertTrue("evenly: ${steps.min()} to ${steps.max()}", steps.max() < steps.min() * 1.25)
        // closed: round and not back onto its first point
        val ring = curveThrough(listOf(Vector3(1.0, 0.0, 0.0), Vector3(0.0, 0.0, 1.0), Vector3(-1.0, 0.0, 0.0), Vector3(0.0, 0.0, -1.0)), 64, closed = true)
        assertEquals(64, ring.size)
        assertTrue("not back onto its first", (ring.last() - ring.first()).length > 0.01)
        assertTrue("about a circle: ${ring.minOf { it.length }} to ${ring.maxOf { it.length }}", ring.all { it.length > 0.85 && it.length < 1.1 })
    }

    @Test
    fun `a skin through open sections is a sheet of quads in rows`() {
        val sections = (0..4).map { j -> (0..6).map { i -> Vector3(i.toDouble(), sin(i * 0.5) * j * 0.3, -j * 2.0) } }
        val m = HalfEdgeMesh.loft(sections)
        assertNull(m.check())
        assertEquals(35, m.vertexList.size)
        assertEquals(24, m.faceList.size)
        assertTrue("all quads", m.faceList.all { m.faceVertices(it).size == 4 })
        assertEquals("one rim", 1, m.rims().size)
        // seen from above: across is +x and along is -z, their cross up
        assertTrue("seen from above", m.faceList.all { m.faceNormal(it).y > 0.0 })
        assertEquals("the rows its groups", listOf(0, 1, 2, 3), m.faceList.map { m.group(it) }.distinct())
        // its texture coordinates from 0 to 1 across and along
        val data = m.toMeshData()
        val uv = data.vertexData.textureCoords
        assertEquals(0.0, uv.minOf { it.x }, 1e-6); assertEquals(1.0, uv.maxOf { it.x }, 1e-6)
        assertEquals(0.0, uv.minOf { it.y }, 1e-6); assertEquals(1.0, uv.maxOf { it.y }, 1e-6)
        val turned = HalfEdgeMesh.loft(sections, flipped = true)
        assertNull(turned.check())
        assertTrue("turned over", turned.faceList.all { turned.faceNormal(it).y < 0.0 })
    }

    @Test
    fun `a section along a path is a tube seen from outside, closed with its caps`() {
        // a circle of a metre along ten metres, straight
        val path = (0..10).map { Vector3(0.0, 0.0, -it.toDouble()) }
        val tube = HalfEdgeMesh.sweep(circle(24, 1.0), path, caps = true)
        assertNull(tube.check())
        assertTrue("closed", tube.isClosed())
        assertEquals("the volume of the cylinder, of a ring of 24", 10.0 * 0.5 * 24 * sin(2.0 * PI / 24), tube.volume(), 1e-6)
        val open = HalfEdgeMesh.sweep(circle(24, 1.0), path)
        assertEquals("two rims", 2, open.rims().size)
        assertTrue("seen from outside", open.faceList.all { f -> val c = open.faceVertices(f).map { open.position(it) }.reduce { a, b -> a + b } / 4.0; open.faceNormal(f).dot(Vector3(c.x, c.y, 0.0)) > 0.0 })
        // its x to the right and its y up, seen from the end looking back: a point at x = 1 is at -x of the world on a path down -z
        val marked = HalfEdgeMesh.sweep(listOf(Vector2(1.0, 0.0), Vector2(0.0, 2.0)), path, closed = false)
        assertTrue("x to the right seen looking back, y up", (marked.position(0) - Vector3(-1.0, 0.0, 0.0)).length < 1e-9 && (marked.position(1) - Vector3(0.0, 2.0, 0.0)).length < 1e-9)
        // larger along the way, and turned
        val cone = HalfEdgeMesh.sweep(circle(24, 1.0), path, scale = { 1.0 + it }, twist = { 90.0 * it }, caps = true)
        assertNull(cone.check())
        assertTrue("larger: ${cone.volume()}", cone.volume() > tube.volume() * 2.0)
    }

    @Test
    fun `a section round a bend stays upright and round`() {
        // a quarter of a circle of ten metres on the ground
        val path = (0..16).map { val a = PI / 2.0 * it / 16; Vector3(10.0 * cos(a), 0.0, -10.0 * sin(a)) }
        val pipe = HalfEdgeMesh.sweep(circle(16, 0.5), path, caps = true)
        assertNull(pipe.check())
        assertTrue("closed", pipe.isClosed())
        // every section still half a metre about its point of the path
        for ((k, p) in path.withIndex()) for (i in 0 until 16) assertEquals(0.5, (pipe.position(k * 16 + i) - p).length, 1e-9)
        assertTrue("its volume about that of the bend: ${pipe.volume()}", abs(pipe.volume() - PI * 0.25 * (PI / 2.0 * 10.0)) < 0.5)
        // over the top: a path that loops over, carried, not upright, does not turn over on itself
        val loop = (0..24).map { val a = 2.0 * PI * it / 24; Vector3(0.0, 5.0 - 5.0 * cos(a), -5.0 * sin(a)) }
        val over = HalfEdgeMesh.sweep(circle(12, 0.4), loop, upright = false)
        assertNull(over.check())
        assertTrue("no face of it turned in", over.faceList.all { over.faceArea(it) > 1e-4 })
    }

    @Test
    fun `a section between two rails follows both`() {
        // two rails that part and come together, an arch between them as high as half of how far apart they are
        val left = (0..12).map { Vector3(-2.0 - sin(PI * it / 12.0) * 3.0, 0.0, -it * 2.0) }
        val right = (0..12).map { Vector3(2.0 + sin(PI * it / 12.0), 0.0, -it * 2.0) }
        val arch = (0..8).map { Vector2(it / 8.0, 0.5 * sin(PI * it / 8.0)) }
        val shell = HalfEdgeMesh.sweepBetween(left, right) { arch }
        assertNull(shell.check())
        assertEquals(13 * 9, shell.vertexList.size)
        for (k in 0..12) {
            assertTrue("on the left rail", (shell.position(k * 9) - left[k]).length < 1e-9)
            assertTrue("on the right rail", (shell.position(k * 9 + 8) - right[k]).length < 1e-9)
            assertEquals("as high as half of how far apart", 0.5 * (right[k] - left[k]).length, shell.position(k * 9 + 4).y, 1e-9)
        }
        assertTrue("seen from above", shell.faceList.all { shell.faceNormal(it).y > 0.0 })
    }

    @Test
    fun `a skin through sections is a cage for a smooth surface`() {
        // a ring of sections, itself a ring: a torus, and after two subdivisions still one, closed and smooth
        val sections = (0 until 12).map { j ->
            val a = 2.0 * PI * j / 12
            (0 until 8).map { i -> val b = 2.0 * PI * i / 8; Vector3((4.0 + cos(b)) * cos(a), sin(b), -(4.0 + cos(b)) * sin(a)) }
        }
        // its sections go clockwise seen from the next looking back, so it is turned over to be seen from outside
        assertTrue("as given, seen from inside", HalfEdgeMesh.loft(sections, closed = true, ring = true).volume() < 0.0)
        val torus = HalfEdgeMesh.loft(sections, closed = true, ring = true, flipped = true)
        assertNull(torus.check())
        assertTrue("closed", torus.isClosed())
        assertEquals("of genus 1", 1, torus.genus())
        assertTrue("seen from outside: ${torus.volume()}", torus.volume() > 0.0)
        repeat(2) { torus.subdivide() }
        assertNull(torus.check())
        assertEquals(96 * 16, torus.faceList.size)
        assertEquals("still of genus 1", 1, torus.genus())
    }

    @Test
    fun `two vaults that go through one another, each trimmed under the other, meet along one line`() {
        // a vault of five metres along x and one of three and a half along z, across it
        fun vault(r: Double, long: Double, alongX: Boolean) = HalfEdgeMesh.loft((0..20).map { j ->
            val s = -long / 2.0 + long * j / 20
            (0..16).map { i -> val a = PI * i / 16; if (alongX) Vector3(s, r * sin(a), -r * cos(a)) else Vector3(r * cos(a), r * sin(a), s) }
        })
        val great = vault(5.0, 24.0, true); val lesser = vault(3.5, 18.0, false)
        assertTrue("seen from above", great.faceList.all { great.faceNormal(it).y > -1e-9 } && lesser.faceList.all { lesser.faceNormal(it).y > -1e-9 })
        val a = great.trimmedUnder(lesser); val b = lesser.trimmedUnder(great)
        assertNull(a.check()); assertNull(b.check())
        assertTrue("less of each: ${a.area()} of ${great.area()}, ${b.area()} of ${lesser.area()}", a.area() < great.area() - 1.0 && b.area() < lesser.area() - 10.0)
        // nothing left of the great one inside the lesser, nor of the lesser inside the great: no place of either under the other's surface by more than a hair
        for (v in a.vertexList) { val p = a.position(v); if (abs(p.z) < 9.0) assertTrue("the great one not within the lesser at $p", p.x * p.x + p.y * p.y > 3.5 * 3.5 * 0.985) }
        for (v in b.vertexList) { val p = b.position(v); if (abs(p.x) < 12.0) assertTrue("the lesser not within the great at $p", p.z * p.z + p.y * p.y > 5.0 * 5.0 * 0.985) }
        // they meet: the places along the cut of the one are on the other
        val cut = a.vertexList.map { a.position(it) }.filter { p -> abs(p.x * p.x + p.y * p.y - 3.5 * 3.5) < 0.2 && abs(p.z) < 8.99 }
        assertTrue("places along the line they meet at: ${cut.size}", cut.size > 20)
        // the great one still one piece, notched at its feet where the lesser comes out of it; the lesser in two, one to either side
        assertEquals("the great one in one piece", 1, a.islands().size)
        assertEquals("the lesser in two", 2, b.islands().size)
        // what has nothing of the other over it is as it was
        assertEquals("apart, nothing is taken", great.area(), great.trimmedUnder(vault(1.0, 4.0, false).also { m -> for (v in m.vertexList) m.position(v, m.position(v) + Vector3(100.0, 0.0, 0.0)) }).area(), 1e-9)
    }
}
