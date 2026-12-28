package org.openrndr.extra.mesh.halfedge

import kotlin.test.Test
import org.openrndr.extra.meshgenerators.box
import org.openrndr.extra.meshgenerators.buildIndexedMesh
import org.openrndr.math.Vector2
import org.openrndr.math.Vector3
import kotlin.math.abs

class HalfEdgeBevelTest {
    private fun loop(vararg xy: Double) = (0 until xy.size / 2).map { Vector2(xy[it * 2], xy[it * 2 + 1]) }
    private fun area(loops: List<List<Vector2>>) = loops.sumOf { l -> l.indices.sumOf { l[it].x * l[(it + 1) % l.size].y - l[it].y * l[(it + 1) % l.size].x } / 2.0 }
    private fun inside(p: Vector2, loops: List<List<Vector2>>): Boolean {
        var odd = false
        for (l in loops) for (i in l.indices) {
            val a = l[i]; val b = l[(i + 1) % l.size]
            if ((a.y > p.y) != (b.y > p.y) && p.x < a.x + (p.y - a.y) / (b.y - a.y) * (b.x - a.x)) odd = !odd
        }
        return odd
    }

    // the area of a shape of upright and level edges with its outline moved in by d, or out: where a square of d each way about a point is all in the shape, or any of it is.
    // That changes only where a side of the square passes a corner of the shape, so it is the same all over each cell between those places; and a square is in the
    // shape where each piece of it between the corners is, which is the same all over that piece
    private fun moved(loops: List<List<Vector2>>, d: Double): Double {
        val r = abs(d) * 0.999
        val xs = loops.flatMap { l -> l.map { it.x } }.distinct()
        val ys = loops.flatMap { l -> l.map { it.y } }.distinct()
        fun edges(at: List<Double>) = at.flatMap { listOf(it - r, it + r) }.distinct().sorted()
        // the middles of the pieces of from - r to from + r between the corners
        fun pieces(from: Double, at: List<Double>) = (listOf(from - r, from + r) + at.filter { it > from - r && it < from + r }).sorted().zipWithNext { a, b -> (a + b) / 2.0 }
        val ex = edges(xs); val ey = edges(ys)
        var sum = 0.0
        for (j in 0 until ey.size - 1) for (i in 0 until ex.size - 1) {
            val p = Vector2((ex[i] + ex[i + 1]) / 2.0, (ey[j] + ey[j + 1]) / 2.0)
            val about = pieces(p.x, xs).flatMap { x -> pieces(p.y, ys).map { y -> inside(Vector2(x, y), loops) } }
            if (if (d >= 0.0) about.all { it } else about.any { it }) sum += (ex[i + 1] - ex[i]) * (ey[j + 1] - ey[j])
        }
        return sum
    }

    private val rectangle = listOf(loop(0.0, 0.0, 4.0, 0.0, 4.0, 2.0, 0.0, 2.0))
    private val ell = listOf(loop(0.0, 0.0, 3.0, 0.0, 3.0, 1.0, 1.0, 1.0, 1.0, 3.0, 0.0, 3.0))
    // an H: two uprights of 1 by 3, a bar of 0.6 between them
    private val aitch = listOf(loop(0.0, 0.0, 1.0, 0.0, 1.0, 1.2, 2.0, 1.2, 2.0, 0.0, 3.0, 0.0, 3.0, 3.0, 2.0, 3.0, 2.0, 1.8, 1.0, 1.8, 1.0, 3.0, 0.0, 3.0))
    private val frame = listOf(loop(0.0, 0.0, 4.0, 0.0, 4.0, 4.0, 0.0, 4.0), loop(1.0, 1.0, 1.0, 3.0, 3.0, 3.0, 3.0, 1.0))
    private val comb = listOf(loop(0.0, 0.0, 5.0, 0.0, 5.0, 3.0, 4.0, 3.0, 4.0, 1.0, 3.0, 1.0, 3.0, 2.5, 2.0, 2.5, 2.0, 1.0, 1.0, 1.0, 1.0, 3.0, 0.0, 3.0))
    private val two = listOf(loop(0.0, 0.0, 1.0, 0.0, 1.0, 1.0, 0.0, 1.0), loop(1.4, 0.0, 2.4, 0.0, 2.4, 1.5, 1.4, 1.5))
    private val shapes = mapOf("rectangle" to rectangle, "ell" to ell, "aitch" to aitch, "frame" to frame, "comb" to comb, "two" to two)

    private fun sound(m: HalfEdgeMesh) = m.check() == null && m.isClosed()

    @Test
    fun `an outline moved in and out is what a square pushed along it leaves and covers, through edges that go and parts that come apart or meet`() {
        for ((name, shape) in shapes) for (d in listOf(-0.6, -0.3, -0.1, 0.1, 0.2, 0.3, 0.4, 0.45, 0.6, 0.9, 1.2)) {
            val loops = offsetOutlines(shape, d)
            val expected = moved(shape, d)
            assertEquals("$name moved in by $d", expected, area(loops), 0.02 * area(shape) + 0.03 * expected)
        }
        assertEquals("the H comes apart when its bar is gone", 2, offsetOutlines(aitch, 0.35).size)
        assertEquals("the frame is gone", 0, offsetOutlines(frame, 0.55).size)
        assertEquals("the two are one, moved out", 1, offsetOutlines(two, -0.25).size)
        assertEquals("the hole of the frame closes, moved out", 1, offsetOutlines(frame, -1.05).size)
    }

    @Test
    fun `a shape by a straight profile is a prism, by a slope a roof, closed and of the size it should be`() {
        for ((name, shape) in shapes) {
            val prism = HalfEdgeMesh.beveled(shape, bevelProfile(0.5, segments = 2))
            assertTrue(name, sound(prism))
            assertEquals(name, area(shape) * 0.5, prism.volume(), 1e-9)
            assertEquals("$name: two caps for each part, and two walls to an edge", 2 * (if (name == "two") 2 else 1) + 2 * shape.sumOf { it.size }, prism.faceList.size)
            // a roof as steep as it is wide, to where nothing is left: as much under it as the areas of the outline moved in add up to
            val roof = HalfEdgeMesh.beveled(shape, BevelProfile(listOf(Vector2.ZERO, Vector2(3.0, 3.0))))
            assertTrue("$name roof", sound(roof))
            val steps = 100
            val under = (0 until steps).sumOf { k -> area(offsetOutlines(shape, (k + 0.5) * 3.0 / steps)) * 3.0 / steps }
            assertEquals("$name roof", under, roof.volume(), 0.01 * under)
            assertTrue("$name roof: no part of it under the ground or over half as high as the shape is wide", roof.vertexList.all { roof.position(it).z in -1e-9..2.0 })
        }
        // a rectangle of 4 by 2 under a hipped roof: a ridge of 2 along it, 1 high
        val hipped = HalfEdgeMesh.beveled(rectangle, BevelProfile(listOf(Vector2.ZERO, Vector2(1.5, 1.5))))
        assertEquals(8.0 - 6.0 + 4.0 / 3.0, hipped.volume(), 1e-9)
        assertEquals("the ground and four sides", 5, hipped.faceList.size)
        assertEquals("the four corners and the two ends of the ridge", 6, hipped.vertexList.size)
        assertEquals(2, hipped.vertexList.count { abs(hipped.position(it).z - 1.0) < 1e-9 })
    }

    @Test
    fun `bevels at the start and the end take from a prism what their lines leave out, and the faces are of their groups`() {
        // of a shape of upright and level edges and no holes, moved in by w: its area less its outline times w, and four corners of w by w more
        fun beveled(shape: List<List<Vector2>>, w: Double, d: Double) = d * (area(shape) - shape.sumOf { l -> l.indices.sumOf { (l[(it + 1) % l.size] - l[it]).length } } * w / 2.0 + 4.0 * w * w / 3.0)
        for (shape in listOf(rectangle, ell, comb)) {
            val line = bevelLine(Bevel.LINEAR, 0.2, 0.15)
            val solid = HalfEdgeMesh.beveled(shape, bevelProfile(1.0, end = line, start = line))
            assertTrue(sound(solid))
            assertEquals(area(shape) * 0.6 + 2.0 * beveled(shape, 0.15, 0.2), solid.volume(), 1e-9)
            assertEquals(1, solid.selectGroup(BEVEL_START_CAP).size); assertEquals(1, solid.selectGroup(BEVEL_END_CAP).size)
            assertEquals(shape[0].size, solid.selectGroup(BEVEL_SIDES).size)
            assertEquals(shape[0].size, solid.selectGroup(BEVEL_START).size); assertEquals(shape[0].size, solid.selectGroup(BEVEL_END).size)
            assertTrue("the caps face down and up", solid.faceNormal(solid.selectGroup(BEVEL_START_CAP).first()).z < 0.0 && solid.faceNormal(solid.selectGroup(BEVEL_END_CAP).first()).z > 0.0)
            assertTrue("the sides face out", solid.selectGroup(BEVEL_SIDES).all { abs(solid.faceNormal(it).normalized.z) < 1e-9 })
            assertTrue("the bevels up and down", solid.selectGroup(BEVEL_END).all { solid.faceNormal(it).z > 0.0 } && solid.selectGroup(BEVEL_START).all { solid.faceNormal(it).z < 0.0 })
        }
        // every line, on a shape with a hole and one that comes apart: closed, and no more than the prism about it moved out by what the line goes out
        for (preset in Bevel.entries) for (push in listOf(1.0, -0.5)) for ((name, shape) in shapes) {
            val solid = HalfEdgeMesh.beveled(shape, bevelProfile(1.0, end = bevelLine(preset, 0.3, 0.35, push = push), start = bevelLine(preset, 0.1, 0.1)))
            assertTrue("$name $preset", sound(solid))
            assertTrue("$name $preset: ${solid.volume()}", solid.volume() > 0.0 && solid.volume() <= area(shape) + 1e-9)
            assertTrue(solid.vertexList.all { solid.position(it).z in -1e-9..1.0 + 1e-9 })
            assertTrue(solid.texCoords != null)
        }
        // out and in again: half a circle about the outline, on sides moved in by its width
        val round = HalfEdgeMesh.beveled(two, bevelProfile(0.6, end = bevelLine(Bevel.HALF_CIRCLE, 0.3, 0.15), outline = 0.3))
        assertTrue(sound(round))
        assertEquals("the two are two below and above, and one between, where they are moved out to meet", 2, round.selectGroup(BEVEL_START_CAP).size); assertEquals(2, round.selectGroup(BEVEL_END_CAP).size)
        assertEquals(1, round.islands().size)
    }

    @Test
    fun `shapes of many edges in no order, and of many that go at once, are closed solids`() {
        val random = kotlin.random.Random(11)
        repeat(50) { round ->
            // a star of corners at any distance, and a skyline of whole numbers, where much happens at once
            val n = 5 + random.nextInt(40)
            val star = (0 until n).map { i -> (2.0 * kotlin.math.PI * (i + 0.8 * random.nextDouble()) / n).let { a -> Vector2(kotlin.math.cos(a), kotlin.math.sin(a)) * (0.3 + random.nextDouble()) } }
            val heights = (0 until 3 + random.nextInt(8)).map { 1 + random.nextInt(4) }
            val skyline = listOf(Vector2(heights.size.toDouble(), 0.0)) + heights.indices.reversed().flatMap { i -> listOf(Vector2(i + 1.0, heights[i].toDouble()), Vector2(i.toDouble(), heights[i].toDouble())) } + Vector2(0.0, 0.0)
            for ((name, shape) in listOf("star" to listOf(star), "skyline" to listOf(skyline))) {
                val profile = if (round % 3 == 0) BevelProfile(listOf(Vector2.ZERO, Vector2(5.0, 5.0)))
                    else bevelProfile(1.0, end = bevelLine(Bevel.entries[round % Bevel.entries.size], 0.4, 0.1 + random.nextDouble()), outline = if (round % 2 == 0) 0.0 else 0.2)
                val solid = HalfEdgeMesh.beveled(shape, profile)
                assertNull("$name $round", solid.check())
                assertTrue("$name $round closed", solid.isClosed())
                assertTrue("$name $round", solid.volume() > 0.0)
            }
            for (d in listOf(0.05, 0.25, 0.5, 1.0)) assertEquals("skyline $round by $d", moved(listOf(skyline), d), area(offsetOutlines(listOf(skyline), d)), 0.03 * area(listOf(skyline)))
        }
    }

    @Test
    fun `the top of a cube by a profile is the cube with what the profile makes of its top on it`() {
        val cube = buildIndexedMesh { box(2.0, 2.0, 2.0) }.toHalfEdgeMesh()
        val top = cube.faceList.first { cube.faceNormal(it).normalized.y > 0.9 }
        val made = cube.extrudeProfile(listOf(top), bevelProfile(0.5, end = bevelLine(Bevel.LINEAR, 0.2, 0.2)))
        assertTrue(sound(cube))
        assertEquals("four walls, four of the bevel and the cap", 9, made.size)
        assertEquals(5 + 9, cube.faceList.size)
        assertEquals(8.0 + 4.0 * 0.3 + 0.2 * (4.0 - 8.0 * 0.2 / 2.0 + 4.0 * 0.04 / 3.0), cube.volume(), 1e-9)
        assertEquals(2.0 + 1.0 + 0.5, cube.vertexList.maxOf { cube.position(it).y } + 1.0 + 1.0, 1e-9)
        // and a ring of faces, with a hole in it
        val sheet = HalfEdgeMesh.of((0..3).flatMap { j -> (0..3).map { i -> Vector3(i.toDouble(), 0.0, j.toDouble()) } }, (0 until 3).flatMap { j -> (0 until 3).map { i -> (j * 4 + i).let { a -> intArrayOf(a, a + 4, a + 5, a + 1) } } })
        val ring = sheet.faceList.filter { f -> sheet.faceMiddle(f).let { abs(it.x - 1.5) > 0.5 || abs(it.z - 1.5) > 0.5 } }
        val walls = sheet.extrudeProfile(ring, BevelProfile(listOf(Vector2.ZERO, Vector2(0.0, 0.4), Vector2(0.3, 0.6))))
        assertNull(sheet.check())
        assertEquals("the middle stays, and the ring is walls outside and inside, a bevel on each, and a cap", 1 + 12 + 4 + 12 + 4 + 1, sheet.faceList.size)
        assertEquals(walls.size, sheet.faceList.size - 1)
        assertEquals(1, (0 until sheet.halfEdges).filter { sheet.origin[it] >= 0 && sheet.face[it] < 0 }.map { h -> sheet.loop(h).min() }.distinct().size)
    }

    @Test
    fun `a profile that comes round is the section of a ring along the outline, closed without caps, whichever way round it goes`() {
        // a section of 0.5 by 0.5, from 0.2 outside the outline to 0.3 inside: as much as lies between the outline moved out and moved in, half a meter high
        val square = listOf(Vector2(-0.2, 0.0), Vector2(-0.2, 0.5), Vector2(0.3, 0.5), Vector2(0.3, 0.0))
        for (section in listOf(square, square.reversed())) {
            val ring = HalfEdgeMesh.beveled(rectangle, bevelSection(section))
            assertTrue(sound(ring))
            assertEquals((4.4 * 2.4 - 3.4 * 1.4) * 0.5, ring.volume(), 1e-9)
            assertEquals("a ring", 1, ring.genus()); assertEquals(1, ring.islands().size)
            assertTrue("no caps", ring.selectGroup(BEVEL_START_CAP).isEmpty() && ring.selectGroup(BEVEL_END_CAP).isEmpty())
        }
        // round sections along every shape, wider than some of them have room for within: closed, and of as many holes as the shape has outlines where they stay apart
        val round = roundSection(0.12, 12)
        for ((name, shape) in shapes) {
            val tube = HalfEdgeMesh.beveled(shape, bevelSection(round))
            assertTrue(name, sound(tube))
            assertTrue("$name: ${tube.volume()}", tube.volume() > 0.0)
        }
        assertEquals("one tube along the rectangle", 1, HalfEdgeMesh.beveled(rectangle, bevelSection(round)).genus())
        assertEquals("the two squares each their own", 2, HalfEdgeMesh.beveled(two, bevelSection(round)).islands().size)
        val thin = HalfEdgeMesh.beveled(frame, bevelSection(roundSection(0.05, 12)))
        assertEquals("a tube along the outside of the frame and one along its hole", 2, thin.islands().size)
    }

    private fun roundSection(radius: Double, n: Int) = (0 until n).map { i -> (2.0 * kotlin.math.PI * i / n).let { Vector2(kotlin.math.cos(it), 1.0 + kotlin.math.sin(it)) * radius } }
}
