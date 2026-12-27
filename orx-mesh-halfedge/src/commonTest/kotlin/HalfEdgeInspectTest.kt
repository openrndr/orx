package org.openrndr.extra.mesh.halfedge

import kotlin.test.Test
import org.openrndr.math.Vector3
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** looking at how a surface bends, and a line run out over the ground */
class HalfEdgeInspectTest {
    // a ball of [r] metres of quads, by a ring of rings less its poles: a barrel of it between 30 and 150 degrees
    private fun barrel(r: Double) = HalfEdgeMesh.loft((0..24).map { j ->
        val a = PI / 6.0 + PI * 2.0 / 3.0 * j / 24
        (0 until 48).map { i -> val b = 2.0 * PI * i / 48; Vector3(r * sin(a) * cos(b), r * cos(a), -r * sin(a) * sin(b)) }
    }, closed = true, flipped = true)

    @Test
    fun `curvature painted, a ball red all over, as curved as one over its radius`() {
        val ball = barrel(5.0)
        assertNull(ball.check())
        val most = ball.paintCurvature()
        assertEquals("one over five metres", 0.2, most, 0.01)
        val inner = ball.vertexList.filter { v -> ball.outgoing(v).none { ball.face[it] < 0 || ball.face[ball.twin(it)] < 0 } }
        assertTrue("red: bulging out", inner.all { ball.color(it).let { c -> c.r > 0.8 && c.b < 0.4 } })
        // a flat sheet white, and a bowl, the ball seen from within, blue
        val flat = HalfEdgeMesh.loft((0..6).map { j -> (0..6).map { i -> Vector3(i.toDouble(), 0.0, -j.toDouble()) } })
        flat.paintCurvature(most = 0.2)
        assertTrue("white where it is flat", flat.vertexList.all { flat.color(it).let { c -> c.r > 0.99 && c.g > 0.99 && c.b > 0.99 } })
        val bowl = HalfEdgeMesh.loft((0..24).map { j ->
            val a = PI / 6.0 + PI * 2.0 / 3.0 * j / 24
            (0 until 48).map { i -> val b = 2.0 * PI * i / 48; Vector3(5.0 * sin(a) * cos(b), 5.0 * cos(a), -5.0 * sin(a) * sin(b)) }
        }, closed = true)
        bowl.paintCurvature()
        val within = bowl.vertexList.filter { v -> bowl.outgoing(v).none { bowl.face[it] < 0 || bowl.face[bowl.twin(it)] < 0 } }
        assertTrue("blue: bulging in", within.all { bowl.color(it).let { c -> c.b > 0.8 && c.r < 0.4 } })
        // the Gaussian of a ball one over its radius squared
        assertEquals(0.04, barrel(5.0).paintCurvature(gaussian = true), 0.004)
    }

    @Test
    fun `stripes by the turn of the normal, both dark and light on a ball, one shade on a sheet`() {
        val ball = barrel(5.0)
        ball.paintIsophotes(Vector3.UNIT_Y, 12)
        val shades = ball.vertexList.map { ball.color(it).r }
        assertTrue("dark and light: ${shades.min()} to ${shades.max()}", shades.min() < 0.2 && shades.max() > 0.9)
        // as dark all round a ring of it, whose normals are all as far from up
        for (j in listOf(3, 9, 17)) { val ring = (0 until 48).map { ball.color(j * 48 + it).r }; assertTrue("one shade round a ring", ring.max() - ring.min() < 1e-6) }
        val flat = HalfEdgeMesh.loft((0..6).map { j -> (0..6).map { i -> Vector3(i.toDouble(), 0.0, -j.toDouble()) } })
        flat.paintIsophotes()
        assertEquals("one shade", 1, flat.vertexList.map { kotlin.math.round(flat.color(it).r * 1e6) }.distinct().size)
    }

    @Test
    fun `where the bending changes most, along a fold, none that stand out on a ball`() {
        // a roof folded along its middle, subdivided with its ridge a crease: the kinks are on the ridge
        val roof = HalfEdgeMesh.loft((0..8).map { j -> (0..8).map { i -> Vector3(i - 4.0, 2.0 - abs(i - 4.0) * 0.5, -j.toDouble()) } })
        var sharp: Collection<Int> = (0 until 8).map { roof.edgeBetween(it * 9 + 4, (it + 1) * 9 + 4)!! }
        repeat(3) { sharp = roof.subdivide(sharp = sharp) }
        val found = roof.kinks(12)
        assertTrue("on the ridge: ${found.map { it.first.x }}", found.all { abs(it.first.x) < 1e-9 })
        val ball = barrel(5.0)
        val smooth = ball.kinks(5)
        assertTrue("a fold stands out: ${found.first().second} against ${smooth.first().second}", found.first().second > smooth.first().second * 20.0)
    }

    @Test
    fun `a line run out over the ground goes on level the way it came down`() {
        // down a slope to the ground, then twelve metres more in three
        val line = listOf(Vector3(0.0, 6.0, 0.0), Vector3(3.0, 2.0, 1.0), Vector3(5.0, 0.3, 2.0))
        val landed = line.landed(listOf(3.0, 4.0, 5.0))
        assertEquals(6, landed.size)
        assertEquals("its end on the ground", 0.0, landed[2].y, 1e-12)
        assertTrue("level", landed.drop(2).all { it.y == 0.0 })
        val way = Vector3(2.0, 0.0, 1.0).normalized
        assertTrue("the way it came down, seen from above", (landed[5] - (Vector3(5.0, 0.0, 2.0) + way * 12.0)).length < 1e-9)
        // from its start: the places before it, furthest first
        val before = line.reversed().landed(listOf(3.0, 4.0, 5.0), atStart = true)
        assertEquals(6, before.size)
        assertTrue("furthest first", (before[0] - (Vector3(5.0, 0.0, 2.0) + way * 12.0)).length < 1e-9 && (before[3] - Vector3(5.0, 0.0, 2.0)).length < 1e-9)
        assertTrue("the rest as it was", before.drop(4) == line.reversed().drop(1))
    }
}
