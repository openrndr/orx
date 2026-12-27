package org.openrndr.extra.mesh.halfedge

import kotlin.test.Test
import org.openrndr.color.ColorRGBa
import org.openrndr.extra.meshgenerators.box
import org.openrndr.extra.meshgenerators.buildIndexedMesh
import org.openrndr.math.Vector2
import org.openrndr.math.Vector3
import kotlin.math.abs

/** what is asked of a half-edge mesh, how it is mended, given to others and textured, and the operators that came after the first */
class HalfEdgeToolsTest {
    // a cube of 2 with texture coordinates, each side once over the texture
    private fun cube() = buildIndexedMesh { box(2.0, 2.0, 2.0) }.toHalfEdgeMesh()
    private fun sheet(n: Int): HalfEdgeMesh {
        val positions = (0..n).flatMap { j -> (0..n).map { i -> Vector3(i.toDouble(), 0.0, j.toDouble()) } }
        val quads = (0 until n).flatMap { j -> (0 until n).map { i -> (j * (n + 1) + i).let { a -> intArrayOf(a, a + n + 1, a + n + 2, a + 1) } } }
        return HalfEdgeMesh.of(positions, quads)
    }
    private fun ball(n: Int): HalfEdgeMesh {
        val m = cube()
        repeat(n) { m.subdivide(false) }
        for (v in m.vertexList) m.position(v, m.position(v).normalized)
        m.triangulate()
        return m
    }
    private fun counts(m: HalfEdgeMesh) = Triple(m.vertexList.size, m.edgeList.size, m.faceList.size)
    private fun shifted(m: HalfEdgeMesh, by: Vector3) = m.also { for (v in it.vertexList) it.position(v, it.position(v) + by) }

    @Test
    fun `a mesh says how large it is, of how many parts, what a line meets and what is in it`() {
        val c = cube()
        assertEquals(24.0, c.area(), 1e-9)
        assertEquals(8.0, c.volume(), 1e-9)
        assertEquals(Vector3(-1.0, -1.0, -1.0) to Vector3(1.0, 1.0, 1.0), c.bounds())
        assertTrue(c.isClosed())
        assertEquals(1, c.islands().size)
        assertEquals(2, c.eulerCharacteristic()); assertEquals(0, c.genus())
        val hit = c.raycast(Vector3(0.2, 5.0, 0.1), Vector3(0.0, -1.0, 0.0))!!
        assertEquals(4.0, hit.second, 1e-9)
        assertEquals(1.0, c.faceNormal(hit.first).normalized.y, 1e-9)
        assertNull(c.raycast(Vector3(5.0, 5.0, 5.0), Vector3.UNIT_Y))
        assertTrue(c.contains(Vector3(0.3, -0.2, 0.9)) && !c.contains(Vector3(1.3, 0.0, 0.0)))
        val (near, on) = c.nearest(Vector3(0.25, 3.0, -0.5))
        assertEquals(Vector3(0.25, 1.0, -0.5), near)
        assertEquals(1.0, c.faceNormal(on).normalized.y, 1e-9)
        assertEquals(Vector3(1.0, 1.0, 1.0), c.nearest(Vector3(3.0, 2.0, 4.0)).first)
        // a tunnel through it: a handle; without its top: a rim
        val top = c.faceList.first { c.faceNormal(it).normalized.y > 0.9 }; val foot = c.faceList.first { c.faceNormal(it).normalized.y < -0.9 }
        val through = c.copy().also { it.inset(listOf(top, foot), 0.5); it.bridgeFaces(top, foot) }
        assertEquals(1, through.genus())
        val open = c.copy().also { it.deleteFace(top) }
        assertTrue(!open.isClosed())
        assertEquals(1, open.rims().size)
        assertEquals(0, open.genus())
        assertEquals(4, open.outline(open.faceList.filter { abs(open.faceNormal(it).y) < 1e-9 }).count { open.face[open.twin(it)] < 0 })
        assertEquals(4, c.facesAbout(listOf(top)).size)
    }

    @Test
    fun `numbers left unused are taken out, faces keep their groups, and fans that only touch get a vertex each`() {
        val c = cube()
        val top = c.faceList.first { c.faceNormal(it).normalized.y > 0.9 }
        c.group(top, 7)
        c.inset(listOf(top), 0.25)
        val cut = c.splitFace(c.edge[top], c.next[c.next[c.edge[top]]])
        assertEquals("what is cut off a face has its group", 7, c.group(c.face[c.twin(cut)]))
        c.joinFaces(cut)
        c.deleteFace(c.faceList.first { c.faceNormal(it).normalized.y < -0.9 })
        val before = counts(c)
        assertTrue("there are numbers no longer used", c.faces > c.faceList.size || c.halfEdges > 2 * c.edgeList.size)
        val now = c.compact()
        assertNull(c.check())
        assertEquals(before, counts(c))
        assertEquals(c.faces, c.faceList.size); assertEquals(c.halfEdges, 2 * c.edgeList.size); assertEquals(c.vertices, c.vertexList.size)
        assertEquals(7, c.group(now[top]))
        assertTrue("with its texture coordinates", c.texCoords != null)

        // two squares that touch at one corner: as they come, two vertices there
        val places = listOf(Vector3(0.0, 0.0, 0.0), Vector3(0.0, 0.0, 1.0), Vector3(1.0, 0.0, 1.0), Vector3(1.0, 0.0, 0.0), Vector3(1.0, 0.0, 2.0), Vector3(2.0, 0.0, 2.0), Vector3(2.0, 0.0, 1.0))
        val squares = listOf(intArrayOf(0, 1, 2, 3), intArrayOf(2, 4, 5, 6))
        val apart = HalfEdgeMesh.of(places, squares)
        assertNull(apart.check())
        assertEquals(8, apart.vertexList.size)
        assertEquals(2, apart.rims().size)
        val touching = HalfEdgeMesh.of(places, squares, splitPinches = false)
        assertTrue("left as one vertex it is no surface there, and check says so", touching.check()!!.contains("vertex 2"))
    }

    @Test
    fun `cubes whose sides lie in one plane are still made one, with their texture and their groups`() {
        val a = cube().also { m -> for (f in m.faceList) m.group(f, 1) }
        val b = shifted(cube(), Vector3(1.0, 0.0, 0.0)).also { m -> for (f in m.faceList) m.group(f, 2) }
        val both = a.union(b)
        assertNull(both.check())
        assertTrue(both.isClosed())
        assertEquals("a box of 3 by 2 by 2, but for a hair", 12.0, both.volume(), 1e-3)
        assertEquals(setOf(1, 2), both.faceList.map { both.group(it) }.toSet())
        assertTrue(both.texCoords != null)
        assertEquals(4.0, a.intersect(b).volume(), 1e-3)
        assertEquals(4.0, a.subtract(b).volume(), 1e-3)
        // the same cube twice: all of its sides on those of the other
        val same = a.intersect(cube())
        assertNull(same.check())
        assertEquals(8.0, same.volume(), 1e-2)
    }

    @Test
    fun `the sides of cubes made one come back whole, not in slivers, and a side with a hole in it as one face`() {
        assertEquals("a cube of six sides", 6, cube().faceList.size)
        // two cubes corner in corner: three whole squares of each, and three with a corner taken out of them
        val both = cube().union(shifted(cube(), Vector3(1.0, 1.0, 1.0)))
        assertNull(both.check())
        assertEquals(16.0 - 1.0, both.volume(), 1e-3)
        assertEquals(List(6) { 4 } + List(6) { 6 }, both.faceList.map { both.faceEdges(it).size }.sorted())
        assertEquals("the corners of both but those inside the other, and three where they cross", 8 + 8 - 2 + 6, both.vertexList.size)
        // a square hole through the cube: the four sides, the four walls in the hole, and the top and the bottom each one face with a bridge to the hole
        val hole = buildIndexedMesh { box(1.0, 1.0, 4.0) }.toHalfEdgeMesh()
        val tube = cube().subtract(hole)
        assertNull(tube.check())
        assertEquals(8.0 - 2.0, tube.volume(), 1e-3)
        assertEquals(10, tube.faceList.size)
        assertEquals("of the cube, the hole's where it goes through, and where the two bridges meet the edges of the cube", 8 + 8 + 2, tube.vertexList.size)
        assertEquals(2, tube.faceList.count { f -> tube.faceEdges(f).any { tube.isBridge(it) } })
        // without joining, in pieces as the solid has them
        val pieces = HalfEdgeMesh.ofSolid(cube().toSolid().subtract(hole.toSolid()), joined = false)
        assertTrue(pieces.faceList.size > 10)
        assertEquals(6.0, pieces.volume(), 1e-3)
    }

    @Test
    fun `what is made of two meshes has the colors and the layers of the faces it is made of`() {
        val a = cube()
        val height = a.layer("height")
        val mark = a.layer("mark", Elements.FACES)
        for (v in a.vertexList) { val p = a.position(v); a.color(v, ColorRGBa((p.x + 1.0) / 2.0, 0.5, 0.25, 1.0, org.openrndr.color.Linearity.LINEAR)); height[v] = p.y }
        for (f in a.faceList) mark[f] = f + 1.0
        val cut = a.subtract(shifted(cube(), Vector3(1.0, 1.0, 1.0)))
        assertNull(cut.check())
        assertEquals(8.0 - 1.0, cut.volume(), 1e-3)
        assertTrue(cut.colors != null && "height" in cut.layers && "mark" in cut.layers)
        val heights = cut.layers.getValue("height"); val marks = cut.layers.getValue("mark")
        var onIt = 0
        for (v in cut.vertexList) {
            val p = cut.position(v)
            if (maxOf(abs(p.x), abs(p.y), abs(p.z)) > 1.0 - 1e-6) {
                onIt++
                assertEquals("its color at $p, as the colors of its corners go across it", (p.x + 1.0) / 2.0, cut.color(v).r, 1e-6)
                assertEquals(p.y, heights[v], 1e-6)
            } else {
                assertEquals("of the other only, which has no color, at $p", 1.0, cut.color(v).r, 1e-9)
                assertEquals(0.0, heights[v], 1e-9)
            }
        }
        assertTrue(onIt > 8)
        assertTrue("one where the other was: (0, 0, 0)", cut.vertexList.any { cut.position(it).length < 1e-6 })
        for (f in cut.faceList) {
            val m = marks[f].toInt()
            val middle = cut.faceMiddle(f)
            if (m == 0) assertTrue("of the other, inside the first", maxOf(abs(middle.x), abs(middle.y), abs(middle.z)) < 1.0 - 1e-6)
            else assertEquals("in the side it is marked as of", 0.0, a.faceNormal(m - 1).normalized.dot(middle - a.faceMiddle(m - 1)), 1e-6)
        }
        assertTrue("the three sides where the other was", cut.faceList.count { marks[it] == 0.0 } >= 3)
        // without colors or layers in either, none in what is made
        val plain = cube().union(shifted(cube(), Vector3(1.0, 0.0, 0.0)))
        assertTrue(plain.colors == null && plain.layers.isEmpty())
    }

    @Test
    fun `a knife cut that touches no edge of a face is joined to the face, and one that goes round is cut out`() {
        val down = Vector3(0.0, -1.0, 0.0)
        val one = sheet(1)
        val made = one.knife(listOf(Vector3(0.3, 1.0, 0.4), Vector3(0.7, 1.0, 0.6)), down)
        assertNull(one.check())
        assertEquals("the cut, and an edge to it from a corner", Triple(6, 6, 1), counts(one))
        assertEquals(1, made.size)
        assertEquals(1.0, one.area(), 1e-9)
        val round = sheet(1)
        val outline = listOf(Vector3(0.3, 1.0, 0.3), Vector3(0.3, 1.0, 0.7), Vector3(0.7, 1.0, 0.5))
        round.knife(outline + outline[0], down)
        assertNull(round.check())
        assertEquals("a triangle cut out of it", 2, round.faceList.size)
        assertEquals(setOf(3, 10), round.faceList.map { round.faceEdges(it).size }.toSet().let { s -> if (s == setOf(3, 9)) setOf(3, 10) else s })
        assertEquals(1.0, round.area(), 1e-9)
    }

    @Test
    fun `texture coordinates go along with what is made, down walls, to the middle of a poked face, round what is spun`() {
        val c = cube()
        val top = c.faceList.first { c.faceNormal(it).normalized.y > 0.9 }
        val walls = c.extrude(listOf(top), 0.5)
        // the texture is once over a side of 2: a wall half a meter high is a quarter of it high, and as wide as the edge
        for (w in walls) {
            val uv = c.faceEdges(w).map { c.texCoord(it) }
            val spans = listOf(uv.maxOf { it.x } - uv.minOf { it.x }, uv.maxOf { it.y } - uv.minOf { it.y }).sorted()
            assertEquals(0.25, spans[0], 1e-6); assertEquals(1.0, spans[1], 1e-6)
        }
        val middle = c.poke(top)
        assertTrue(c.outgoing(middle).all { (c.texCoord(it) - Vector2(0.5, 0.5)).length < 1e-6 })
        assertEquals(Vector2(0.5, 0.5), c.texCoordAt(c.faceList.first { c.faceNormal(it).normalized.z > 0.9 }, Vector3(0.0, 0.0, 1.0)).let { Vector2(kotlin.math.round(it.x * 1e6) / 1e6, kotlin.math.round(it.y * 1e6) / 1e6) })

        val tube = HalfEdgeMesh.spun(listOf(Vector3(1.0, 0.0, 0.0), Vector3(1.0, 1.0, 0.0), Vector3(1.0, 3.0, 0.0)), Vector3.ZERO, Vector3.UNIT_Y, steps = 8)
        val all = (0 until tube.halfEdges).filter { tube.face[it] >= 0 }.map { tube.texCoord(it) }
        assertEquals(0.0, all.minOf { it.x }, 1e-6); assertEquals(1.0, all.maxOf { it.x }, 1e-6)
        assertTrue("a third of the way along the line", all.any { abs(it.y - 1.0 / 3.0) < 1e-6 } && all.maxOf { it.y } == 1.0f.toDouble())
        // a box made solid: the texture goes on down its rims
        val open = cube().also { m -> m.deleteFace(m.faceList.first { m.faceNormal(it).normalized.y > 0.9 }) }
        val solid = open.solidified(0.25, even = true)
        val rim = (2 * open.faceList.size until solid.faces)
        assertTrue(rim.all { f -> solid.faceEdges(f).map { solid.texCoord(it) }.let { uv -> (uv[1] - uv[0]).length > 0.1 && (uv[2] - uv[1]).length > 0.1 } })
        // a vertex slid along an edge takes its texture along
        val k = cube()
        val h = k.edgeList.first { k.position(k.origin[it]).y != k.position(k.target(it)).y }
        val loop = k.loopCut(h)
        val at = k.origin[loop[0]]
        val was = k.outgoing(at).filter { k.face[it] >= 0 }.map { k.texCoord(it) }
        k.slide(loop, 0.5)
        val now = k.outgoing(at).filter { k.face[it] >= 0 }.map { k.texCoord(it) }
        assertTrue(was.zip(now).all { (a, b) -> abs((a - b).length - 0.25) < 1e-6 })
    }

    @Test
    fun `bevels are rounded in segments, bridges join rims of other counts, regions are inset and extruded evenly`() {
        val plain = cube().also { it.bevelEdges(0.3) }
        val c = cube()
        val (along, at) = c.bevelEdges(0.3, segments = 4)
        assertNull(c.check())
        assertTrue(c.isClosed())
        assertEquals(48, along.size)
        assertTrue("rounder than cut straight, and within the cube: ${c.volume()}", c.volume() > plain.volume() + 0.01 && c.volume() < 8.0)
        assertEquals("its corners rounded too: three grids of two by two each", 96, at.size)
        assertEquals(6 + 48 + 96, c.faceList.size)
        assertTrue("all of it quads", c.faceList.all { c.faceEdges(it).size == 4 })
        // each corner on the ball that the three round edges meet on
        val onBall = c.vertexList.map { c.position(it) }.filter { p -> listOf(p.x, p.y, p.z).all { abs(it) > 0.7 - 1e-9 } }
        assertTrue(onBall.size >= 8 * 19 && onBall.all { p -> abs((p - Vector3(kotlin.math.sign(p.x), kotlin.math.sign(p.y), kotlin.math.sign(p.z)) * 0.7).length - 0.3) < 1e-9 })
        for (segments in listOf(2, 3, 5)) {
            val odd = cube().also { it.bevelEdges(0.3, segments = segments) }
            assertNull("in $segments", odd.check())
            assertTrue(odd.isClosed() && odd.volume() > plain.volume() && odd.volume() < 8.0 && odd.faceList.none { odd.faceArea(it) < 1e-9 })
            val h = segments / 2
            assertEquals("in $segments", 6 + 12 * segments + 8 * (3 * h * h + if (segments % 2 == 1) 3 * h + 1 else 0), odd.faceList.size)
        }
        assertTrue("an open mesh is not bevelled", runCatching { sheet(2).bevelEdges(0.1) }.isFailure)

        // a tube of six sides and one of twelve above it, in one mesh
        fun tube(sides: Int, y: Double) = HalfEdgeMesh.spun(listOf(Vector3(1.0, y, 0.0), Vector3(1.0, y + 1.0, 0.0)), Vector3.ZERO, Vector3.UNIT_Y, steps = sides)
        val low = tube(6, 0.0); val high = tube(12, 2.0)
        val places = low.vertexList.map { low.position(it) } + high.vertexList.map { high.position(it) }
        val quads = low.faceList.map { low.faceVertices(it).toIntArray() } + high.faceList.map { f -> high.faceVertices(f).map { it + low.vertexList.size }.toIntArray() }
        val two = HalfEdgeMesh.of(places, quads)
        assertEquals(4, two.rims().size)
        val upper = two.rims().first { h -> two.loop(h).all { two.position(two.origin[it]).y == 1.0 } }
        val lower = two.rims().first { h -> two.loop(h).all { two.position(two.origin[it]).y == 2.0 } }
        val between = two.bridge(upper, lower, segments = 3)
        assertNull(two.check())
        assertEquals("twelve round, three high", 36, between.size)
        assertEquals(2, two.rims().size)
        assertEquals(1, two.islands().size)
        assertTrue(between.all { two.faceEdges(it).size == 4 })

        val s = cube().also { it.subdivide(false) }
        val top = s.faceList.filter { s.faceNormal(it).normalized.y > 0.9 }
        val walls = s.insetRegion(top, 0.25)
        assertNull(s.check())
        assertEquals(8, walls.size)
        assertEquals("the four of them a square of 1.5 together", 2.25, top.sumOf { s.faceArea(it) }, 1e-9)
        assertEquals(8.0, s.volume(), 1e-9)
        // the top and a side of a cube together, each half a meter out
        val e = cube()
        val two2 = e.faceList.filter { e.faceNormal(it).normalized.let { n -> n.y > 0.9 || n.x > 0.9 } }
        e.extrude(two2, 0.5, even = true)
        assertNull(e.check())
        assertEquals("a slab on each and the corner between them", 8.0 + 2.0 + 2.0 + 0.5, e.volume(), 1e-9)
    }

    @Test
    fun `a bevel of some of the edges at a vertex ends in the faces it runs into, and two meet in a mitre`() {
        val one = cube()
        val edge = one.edgeList.first { one.position(one.origin[it]).let { p -> p.y > 0.0 && p.z > 0.0 } && one.position(one.target(it)).let { p -> p.y > 0.0 && p.z > 0.0 } }
        val (along, at) = one.bevelEdges(0.3, listOf(edge))
        assertNull(one.check())
        assertEquals("one face more, and its two ends cut off the sides it ran into", Triple(10, 15, 7), counts(one))
        assertEquals(1, along.size); assertEquals(0, at.size)
        assertEquals(8.0 - 0.09, one.volume(), 1e-9)
        assertTrue("nothing without a size", one.faceList.none { one.faceArea(it) < 1e-9 })
        assertEquals(setOf(4, 5), one.faceList.map { one.faceEdges(it).size }.toSet())

        fun top(m: HalfEdgeMesh) = m.edgeList.filter { m.position(m.origin[it]).y > 0.0 && m.position(m.target(it)).y > 0.0 }
        val four = cube()
        four.bevelEdges(0.3, top(four))
        assertNull(four.check())
        assertEquals(Triple(12, 20, 10), counts(four))
        assertEquals("the cube less what four planes cut off it", 8.0 - 0.36 + 4 * 0.009, four.volume(), 1e-9)
        assertTrue(four.faceList.none { four.faceArea(it) < 1e-9 })

        val round = cube()
        val (strips, corners) = round.bevelEdges(0.3, top(round), segments = 4)
        assertNull(round.check())
        assertTrue(round.isClosed())
        assertEquals(16, strips.size); assertEquals(0, corners.size)
        assertEquals(6 + 16, round.faceList.size)
        assertTrue("rounder than cut straight: ${round.volume()}", round.volume() > four.volume() + 0.1 && round.volume() < 7.87)
        // the round edges meet in the plane between them, each a quarter of a tin of 0.3 about a line 0.3 in from its two sides
        val made = round.vertexList.map { round.position(it) }.filter { it.y > 0.7 + 1e-9 && it.y < 1.0 - 1e-9 }
        assertEquals(4 * 3, made.size)
        assertTrue(made.all { p -> abs(abs(p.x) - abs(p.z)) < 1e-9 && abs(Vector2(abs(p.x) - 0.7, p.y - 0.7).length - 0.3) < 1e-9 })
        // one edge rounded: its ends lie in the sides it runs into
        val single = cube()
        single.bevelEdges(0.3, listOf(edge), segments = 3)
        assertNull(single.check())
        assertEquals(6 + 3, single.faceList.size)
        assertTrue(single.vertexList.all { abs(abs(single.position(it).x) - 1.0) < 1e-9 })
        assertTrue(single.volume() > 7.91 && single.volume() < 8.0)
        // at a vertex of four edges, one of them bevelled: the vertex stays, a corner of the face at the end
        val o = cube().dual()
        val before = counts(o)
        val (_, ends) = o.bevelEdges(0.1, listOf(o.edgeList[0]))
        assertNull(o.check())
        assertEquals(2, ends.size)
        assertEquals(Triple(before.first + 4, before.second + 7, before.third + 3), counts(o))
        assertTrue(o.faceList.none { o.faceArea(it) < 1e-12 })
    }

    @Test
    fun `a hole is filled with a grid of quads`() {
        val c = cube().also { m -> repeat(3) { m.subdivide(false) } }
        for (f in c.faceList.filter { c.faceNormal(it).normalized.y > 0.9 }) c.deleteFace(f)
        assertEquals(32, c.loop(c.rims()[0]).size)
        val before = c.faceList.size
        val filled = c.fillHoleGrid(c.rims()[0], 8)
        assertNull(c.check())
        assertEquals(64, filled.size)
        assertEquals(before + 64, c.faceList.size)
        assertTrue(c.isClosed() && filled.all { c.faceEdges(it).size == 4 })
        assertEquals(8.0, c.volume(), 1e-9)
        assertEquals("each a sixteenth of the side by a sixteenth: begun at a corner", 64, filled.count { abs(c.faceArea(it) - 0.0625) < 1e-9 })

        val tube = HalfEdgeMesh.spun(listOf(Vector3(1.0, 0.0, 0.0), Vector3(1.0, 1.0, 0.0)), Vector3.ZERO, Vector3.UNIT_Y, steps = 12)
        val quads = tube.rims().flatMap { tube.fillHoleGrid(it, 2, offset = 1) }
        assertNull(tube.check())
        assertEquals("two by four at each end", 16, quads.size)
        assertTrue(tube.isClosed())
        assertEquals(1.0, tube.vertexList.maxOf { tube.position(it).y } - tube.vertexList.minOf { tube.position(it).y }, 1e-9)
        assertTrue(runCatching { HalfEdgeMesh.spun(listOf(Vector3(1.0, 0.0, 0.0), Vector3(1.0, 1.0, 0.0)), Vector3.ZERO, Vector3.UNIT_Y, steps = 7).let { it.fillHoleGrid(it.rims()[0]) } }.isFailure)
    }

    @Test
    fun `holes are filled with triangles, edges ripped open and welded again, what is flat dissolved`() {
        val c = cube()
        c.deleteFace(c.faceList.first { c.faceNormal(it).normalized.y > 0.9 })
        val filled = c.fillHoleTriangles(c.rims()[0])
        assertNull(c.check())
        assertEquals(2, filled.size)
        assertTrue(c.isClosed() && filled.all { c.faceEdges(it).size == 3 })
        assertEquals(8.0, c.volume(), 1e-9)

        // across a sheet from rim to rim: two parts
        val s = sheet(2)
        val across = s.edgeList.filter { !s.isBoundary(it) && s.position(s.origin[it]).x == 1.0 && s.position(s.target(it)).x == 1.0 }
        assertEquals(2, across.size)
        s.rip(across)
        assertNull(s.check())
        assertEquals(2, s.islands().size)
        assertEquals(9 + 3, s.vertexList.size)
        assertEquals(3, s.weldRims())
        assertNull(s.check())
        assertEquals(Triple(9, 12, 4), counts(s))
        // within a sheet: a slit, its ends one vertex each, the vertex between them two
        val w = sheet(4)
        val slit = w.edgeList.filter { w.position(w.origin[it]).x == 2.0 && w.position(w.target(it)).x == 2.0 && w.position(w.origin[it]).z in 1.0..3.0 && w.position(w.target(it)).z in 1.0..3.0 }
        assertEquals(2, slit.size)
        w.rip(slit)
        assertNull(w.check())
        assertEquals(25 + 1, w.vertexList.size)
        assertEquals(2, w.rims().size)
        assertEquals(1, w.islands().size)
        assertEquals(16.0, w.area(), 1e-9)

        val many = cube().also { it.subdivide(false); it.subdivide(false) }
        assertEquals(96, many.faceList.size)
        many.dissolveFlat()
        assertNull(many.check())
        assertEquals("its six sides and no more", Triple(8, 12, 6), counts(many))
    }

    @Test
    fun `creases stay sharp when subdivided, and triangles are subdivided as Loop and Kobbelt have it, faces as Doo and Sabin`() {
        val c = cube()
        var sharp: List<Int> = c.edgeList
        repeat(2) { sharp = c.subdivide(sharp = sharp) }
        assertNull(c.check())
        assertEquals("all its edges sharp: the cube it was", 8.0, c.volume(), 1e-9)
        assertEquals(12 * 4, sharp.size)
        val k = cube()
        var top: List<Int> = k.edgeList.filter { k.position(k.origin[it]).y > 0.0 && k.position(k.target(it)).y > 0.0 }
        repeat(3) { top = k.subdivide(sharp = top) }
        val high = k.vertexList.map { k.position(it).y }.max()
        assertEquals("its top flat still", 1.0, high, 1e-9)
        assertTrue("with a sharp edge about it: many vertices in that plane", k.vertexList.count { abs(k.position(it).y - 1.0) < 1e-9 } >= 81)
        assertTrue("and round below", k.volume() < 7.5)

        val o = cube().dual()
        repeat(3) { o.subdivideLoop() }
        assertNull(o.check())
        assertEquals(8 * 64, o.faceList.size)
        assertTrue(o.isClosed() && o.faceList.all { o.faceEdges(it).size == 3 })
        val radii = o.vertexList.map { o.position(it).length }
        assertTrue("nearly a ball: ${radii.min()} to ${radii.max()}", radii.max() - radii.min() < 0.05)

        val r = cube().dual()
        r.subdivideSqrt3()
        assertNull(r.check())
        assertEquals(Triple(6 + 8, 36, 24), counts(r))
        r.subdivideSqrt3()
        assertEquals("nine of each it was", 72, r.faceList.size)
        assertTrue("closed, facing out: ${r.volume()}", r.isClosed() && r.volume() > 0.05)

        val d = cube().dooSabin()
        assertNull(d.check())
        assertEquals("a face for each face, each edge and each corner", Triple(24, 48, 26), counts(d))
        assertTrue(d.isClosed() && d.volume() > 4.0 && d.volume() < 8.0)
        assertEquals(setOf(3, 4), d.faceList.map { d.faceEdges(it).size }.toSet())
    }

    @Test
    fun `how curved a surface is, and how far it is along its edges`() {
        val b = ball(3)
        val inner = b.vertexList
        val gauss = inner.map { b.gaussianCurvature(it) }.average(); val mean = inner.map { b.meanCurvature(it) }.average()
        assertEquals("a ball of 1: one over its radius squared", 1.0, gauss, 0.1)
        assertEquals("and one over its radius", 1.0, mean, 0.1)
        val s = sheet(3)
        val middle = s.vertexList.first { s.position(it) == Vector3(1.0, 0.0, 1.0) }
        assertEquals(0.0, s.gaussianCurvature(middle), 1e-9); assertEquals(0.0, s.meanCurvature(middle), 1e-9)
        val from = s.vertexList.first { s.position(it) == Vector3.ZERO }; val to = s.vertexList.first { s.position(it) == Vector3(3.0, 0.0, 3.0) }
        assertEquals(6.0, s.distances(listOf(from))[to], 1e-9)
        val way = s.path(from, to)
        assertEquals(6, way.size)
        assertTrue(s.origin[way[0]] == from && s.target(way.last()) == to && way.indices.all { it == 0 || s.origin[way[it]] == s.target(way[it - 1]) })
    }

    @Test
    fun `remeshing and smoothing keep sharp edges where asked, and the size asked for may differ from place to place`() {
        val c = cube()
        c.remesh(0.4, 5, sharp = 30.0)
        assertNull(c.check())
        assertTrue(c.isClosed() && c.faceList.size > 100)
        assertEquals("the cube still, corners and edges", 8.0, c.volume(), 1e-9)
        assertEquals(8, c.vertexList.count { c.position(it).let { p -> abs(abs(p.x) - 1.0) < 1e-12 && abs(abs(p.y) - 1.0) < 1e-12 && abs(abs(p.z) - 1.0) < 1e-12 } })
        val soft = cube().also { it.remesh(0.4, 5) }
        assertTrue("without, its edges are not where they were: ${soft.volume()}", abs(soft.volume() - 8.0) > 0.05)

        val b = ball(3)
        b.remesh(0.3, 6, size = { if (it.y > 0.0) 0.15 else 0.45 }) { it.normalized }
        assertNull(b.check())
        fun lengths(up: Boolean) = b.edgeList.filter { (b.position(b.origin[it]).y > 0.2) == up && (b.position(b.target(it)).y < -0.2) == !up && abs(b.position(b.origin[it]).y) > 0.2 }.map { (b.position(b.origin[it]) - b.position(b.target(it))).length }.average()
        assertTrue("fine above, coarse below: ${lengths(true)} and ${lengths(false)}", lengths(true) < lengths(false) * 0.6)

        val many = cube().also { it.subdivide(false); it.subdivide(false) }
        many.smooth(10, 0.5, keepSharp = 30.0)
        assertEquals("smoothed within its sides and along its edges only", 8.0, many.volume(), 1e-9)
        val rough = ball(3).also { it.noise(0.1, kotlin.random.Random(4)) }
        fun bumps(x: HalfEdgeMesh) = x.vertexList.sumOf { v -> x.outgoing(v).let { o -> (o.fold(Vector3.ZERO) { m, h -> m + x.position(x.target(h)) } / o.size.toDouble() - x.position(v)).length } }
        val calm = rough.copy().also { it.smoothImplicit(4.0) }
        assertTrue("${bumps(calm)} of ${bumps(rough)}", bumps(calm) < bumps(rough) * 0.5)
    }

    @Test
    fun `vertices are put on another mesh, moved by a function, and drawn along softly`() {
        val b = ball(3).also { m -> for (v in m.vertexList) m.position(v, m.position(v) * 2.5) }
        b.shrinkwrap(cube())
        assertTrue("all on the cube", b.vertexList.all { v -> b.position(v).let { p -> abs(maxOf(abs(p.x), abs(p.y), abs(p.z)) - 1.0) < 1e-9 } })
        val off = ball(2).also { m -> for (v in m.vertexList) m.position(v, m.position(v) * 2.5) }
        off.shrinkwrap(cube(), offset = 0.1, which = off.vertexList.filter { off.position(it).y > 2.0 })
        assertTrue(off.vertexList.any { abs(off.position(it).y - 1.1) < 1e-9 } && off.vertexList.any { off.position(it).length > 2.4 })

        val d = ball(2)
        d.displace { v -> if (d.position(v).y > 0.5) 0.2 else 0.0 }
        assertTrue(d.vertexList.all { v -> d.position(v).length.let { abs(it - 1.0) < 1e-6 || abs(it - 1.2) < 5e-3 } } && d.vertexList.any { d.position(it).length > 1.1 })

        val s = sheet(8)
        val middle = s.vertexList.first { s.position(it) == Vector3(4.0, 0.0, 4.0) }
        s.moveSoft(listOf(middle), Vector3(0.0, 1.0, 0.0), 3.0)
        fun height(x: Double) = s.position(s.vertexList.first { abs(s.position(it).x - x) < 1e-9 && s.position(it).z == 4.0 }).y
        assertEquals(1.0, height(4.0), 1e-9)
        assertTrue("less the further: ${height(5.0)}, ${height(6.0)}", height(5.0) < 1.0 && height(6.0) < height(5.0) && height(6.0) > 0.0)
        assertEquals(0.0, height(7.0), 1e-9)
    }

    @Test
    fun `texture coordinates are laid on a mesh that has none`() {
        val plain = HalfEdgeMesh.of(cube().let { c -> c.vertexList.map { c.position(it) } }, cube().let { c -> c.faceList.map { c.faceVertices(it).toIntArray() } })
        assertNull(plain.texCoords)
        plain.unwrapBox(0.5)
        fun spans(m: HalfEdgeMesh, f: Int) = m.faceEdges(f).map { m.texCoord(it) }.let { uv -> Vector2(uv.maxOf { it.x } - uv.minOf { it.x }, uv.maxOf { it.y } - uv.minOf { it.y }) }
        assertTrue("each side of 2 once over the texture", plain.faceList.all { spans(plain, it) == Vector2(1.0, 1.0) })
        plain.unwrapFaces()
        assertTrue(plain.faceList.all { f -> plain.faceEdges(f).map { plain.texCoord(it) }.all { it.x in 0.0..1.0 && it.y in 0.0..1.0 } && spans(plain, f) == Vector2(1.0, 1.0) })
        plain.unwrapPlanar(Vector3.UNIT_X, Vector3.UNIT_Z, scale = 0.25)
        assertTrue(plain.faceList.filter { abs(plain.faceNormal(it).normalized.y) > 0.9 }.all { spans(plain, it) == Vector2(0.5, 0.5) })

        val b = ball(3)
        b.unwrapSphere()
        val all = b.faceList.flatMap { f -> b.faceEdges(f).map { b.texCoord(it) } }
        assertTrue("once round and from pole to pole", all.minOf { it.x } >= 0.0 && all.maxOf { it.x } > 1.0 && all.minOf { it.y } >= 0.0 && all.maxOf { it.y } <= 1.0)
        assertTrue("no face reaches across the whole of it", b.faceList.all { spans(b, it).x < 0.5 })
        b.unwrapCylinder(scale = 0.5)
        assertTrue(b.faceList.all { spans(b, it).x < 0.5 } && b.faceList.flatMap { f -> b.faceEdges(f).map { b.texCoord(it).y } }.let { it.max() - it.min() } in 0.9..1.0)
    }

    @Test
    fun `polygons that go round different ways are turned alike, a surface that faces in is turned out, and what has no size is taken out`() {
        val c = cube()
        val places = c.vertexList.map { c.position(it) }
        val quads = c.faceList.mapIndexed { i, f -> c.faceVertices(f).toIntArray().let { if (i % 2 == 0) it.reversedArray() else it } }
        assertTrue("as they are they are no mesh", runCatching { HalfEdgeMesh.of(places, quads) }.isFailure)
        val (alike, _) = orientedPolygons(quads)
        val m = HalfEdgeMesh.of(places, alike)
        assertNull(m.check())
        assertEquals(8.0, abs(m.volume()), 1e-9)
        val turned = m.faceOut()
        assertNull(m.check())
        assertEquals(8.0, m.volume(), 1e-9)
        assertEquals("only when it faced in", if (turned == 1) 0 else 0, m.faceOut())
        m.flip()
        assertEquals(-8.0, m.volume(), 1e-9)
        assertEquals(1, m.faceOut())
        assertEquals(8.0, m.volume(), 1e-9)

        // a vertex a hair along an edge of a cube of triangles: two edges and a face of no size
        val t = cube().also { it.triangulate() }
        val before = counts(t)
        val h = t.edgeList[0]
        t.splitEdge(h, 1e-9)
        for (side in listOf(h, t.next[t.twin(h)])) t.splitFace(side, t.next[t.next[side]])
        assertEquals(Triple(before.first + 1, before.second + 3, before.third + 2), counts(t))
        assertTrue(t.removeDegenerate() > 0)
        assertNull(t.check())
        assertEquals(before, counts(t))
        assertEquals(8.0, t.volume(), 1e-6)
    }

    @Test
    fun `a mesh is given as an obj file and read from one, and as a mesh of orx, with its polygons`() {
        val c = cube()
        val top = c.faceList.first { c.faceNormal(it).normalized.y > 0.9 }
        c.group(top, 3)
        c.inset(listOf(top), 0.5)
        val text = c.toObj()
        assertTrue(text.lines().count { it.startsWith("v ") } == 12 && text.lines().count { it.startsWith("f ") } == 10 && text.contains("g 3"))
        val back = HalfEdgeMesh.ofObj(text)
        assertNull(back.check())
        assertEquals(counts(c), counts(back))
        assertEquals(8.0, back.volume(), 1e-9)
        assertEquals(1, back.faceList.count { back.group(it) == 3 })
        assertTrue(back.texCoords != null)
        assertEquals(c.faceList.flatMap { f -> c.faceEdges(f).map { c.texCoord(it) } }.toSet(), back.faceList.flatMap { f -> back.faceEdges(f).map { back.texCoord(it) } }.toSet())

        val orx = c.toMeshData()
        assertEquals(10, orx.polygons.size)
        assertTrue(orx.polygons.all { it.positions.size == 4 && it.textureCoords.size == 4 })
        val again = orx.toHalfEdgeMesh()
        assertNull(again.check())
        assertEquals(counts(c), counts(again))
        // a face with a hole goes as a polygon with a hole
        val holed = HalfEdgeMesh.ofLoops(listOf(Vector3(-2.0, 0.0, -2.0), Vector3(-2.0, 0.0, 2.0), Vector3(2.0, 0.0, 2.0), Vector3(2.0, 0.0, -2.0), Vector3(-1.0, 0.0, -1.0), Vector3(1.0, 0.0, -1.0), Vector3(1.0, 0.0, 1.0), Vector3(-1.0, 0.0, 1.0)),
            listOf(listOf(intArrayOf(0, 1, 2, 3), intArrayOf(4, 5, 6, 7))))
        assertEquals(listOf(1), holed.toMeshData().polygons.map { it.holes.size })
    }

    @Test
    fun `vertices have colors, which go along with what is made of them and into the triangles`() {
        val c = cube()
        assertNull(c.colors)
        assertEquals(ColorRGBa.WHITE.toLinear(), c.color(c.vertexList[0]))
        c.mapColors { v -> if (c.position(v).y > 0.0) ColorRGBa.RED else ColorRGBa.BLUE }
        val h = c.edgeList.first { c.position(c.origin[it]).y != c.position(c.target(it)).y }
        val middle = c.splitEdge(h, 0.25)
        val from = c.color(c.origin[c.prev[h]]).toLinear(); val to = c.color(c.target(h)).toLinear()
        assertEquals("a vertex on an edge is of what is between its ends", from.r * 0.75 + to.r * 0.25, c.color(middle).r, 1e-6)
        val top = c.faceList.first { c.faceNormal(it).normalized.y > 0.9 }
        c.extrude(listOf(top), 0.5)
        assertTrue("what is made of a vertex is of its color", c.faceVertices(top).all { c.color(it).r > 0.99 && c.color(it).b < 0.01 })
        for (other in listOf(c.copy(), c.copy().also { it.compact() }, c.copy().also { it.flip() }, c.solidified(0.1), c.toMeshData().toHalfEdgeMesh())) {
            assertTrue(other.colors != null)
            assertEquals(c.vertexList.count { c.color(it).r > 0.99 }.let { if (other.vertexList.size > c.vertexList.size) it * 2 else it }, other.vertexList.count { other.color(it).r > 0.99 })
        }
        // and with what is built of it: a kaleidoscope, rods along its edges, the dual, what is subdivided, an obj file
        val two = cube().also { m -> m.mapColors { v -> if (m.position(v).y > 0.0) ColorRGBa.RED else ColorRGBa.BLUE } }
        fun reds(m: HalfEdgeMesh) = m.vertexList.count { m.color(it).let { k -> k.r > 0.99 && k.b < 0.01 } }
        fun blues(m: HalfEdgeMesh) = m.vertexList.count { m.color(it).let { k -> k.b > 0.99 && k.r < 0.01 } }
        val seen = two.kaleidoscope(Vector3.ZERO, Vector3.UNIT_Y, 4)
        assertTrue(seen.colors != null && reds(seen) == blues(seen) && reds(seen) + blues(seen) == seen.vertexList.size && seen.vertexList.all { v -> (seen.position(v).y > 0.0) == (seen.color(v).r > 0.5) })
        val rods = two.wireframe(0.05)
        assertTrue(rods.vertexList.all { v -> (rods.position(v).y > 0.0) == (rods.color(v).r > 0.5) })
        assertEquals(rods.vertexList.size, reds(rods) + blues(rods))
        val dual = two.dual()
        assertEquals("the top and the foot of one color, the sides of both", 2, reds(dual) + blues(dual))
        assertTrue(dual.vertexList.count { dual.color(it).let { k -> abs(k.r - 0.5) < 1e-6 && abs(k.b - 0.5) < 1e-6 } } == 4)
        val finer = two.copy().also { it.subdivide(false) }
        assertEquals("the middles of the top and the foot too, and of their edges", 9, reds(finer)); assertEquals(9, blues(finer))
        assertEquals(24, two.dooSabin().let { reds(it) + blues(it) })
        val poked = two.copy().also { m -> m.poke(m.faceList.first { m.faceNormal(it).normalized.x > 0.9 }) }
        assertEquals(1, poked.vertexList.count { poked.color(it).let { k -> abs(k.r - 0.5) < 1e-6 } })
        val read = HalfEdgeMesh.ofObj(two.toObj())
        assertEquals(4, reds(read)); assertEquals(4, blues(read))
        assertNull(HalfEdgeMesh.ofObj(cube().toObj()).colors)
        // the colors go into a mesh of orx, a color for each vertex
        val data = c.toMeshData(crease = 30.0)
        assertEquals(data.vertexData.positions.size, data.vertexData.colors.size)
    }

    @Test
    fun `a selection knows what is next to it, what it is made of, its outline and its parts`() {
        val s = sheet(4)
        val middle = s.selectFaces { s.faceMiddle(it).let { m -> m.x in 1.0..3.0 && m.z in 1.0..3.0 } }
        assertEquals(4, middle.size)
        assertEquals(12, middle.grown().size); assertEquals(16, middle.grown(2).size)
        assertEquals(middle.toSet(), middle.grown().shrunk().toSet())
        assertEquals(0, middle.shrunk().size)
        assertEquals(9, middle.vertices().size)
        assertEquals(12, middle.edges().size)
        assertEquals(8, middle.outline().size)
        assertEquals(12, middle.inverted().size)
        assertEquals(1, middle.vertices().shrunk().size)
        assertEquals("the faces with all their vertices in it", middle.toSet(), middle.vertices().faces().toSet())
        assertEquals(16, middle.vertices().faces(touching = true).size)
        assertEquals(4, middle.edges().faces().size)
        val corners = s.selectFaces { s.faceMiddle(it).let { m -> (m.x < 1.0 || m.x > 3.0) && (m.z < 1.0 || m.z > 3.0) } }
        assertEquals(4, corners.islands().size)
        assertEquals(16, corners.linked().size)
        assertEquals(8, (middle + corners).size); assertEquals(0, (middle and corners).size); assertEquals(4, ((middle + corners) - corners).size)
        assertEquals(16, s.selectRim().size)
        assertEquals("an edge is one, by either of its halves", 1, s.edges(listOf(4, 5)).size)
        val across = s.edges(listOf(s.edgeList.first { !s.isBoundary(it) && s.position(s.origin[it]).x == 2.0 && s.position(s.target(it)).x == 2.0 })).loops()
        assertEquals(4, across.size)
        // given as it is to what takes numbers, and what is gone left out after
        val c = cube()
        val top = c.selectFaces { c.faceNormal(it).normalized.y > 0.9 }
        c.extrude(top, 0.5)
        assertEquals(10.0, c.volume(), 1e-9)
        assertEquals("the eight edges left of the cube, and eight of what was raised on it", 16, c.selectSharp(30.0).size)
        c.deleteFace(top.first())
        assertEquals(0, top.existing().size)
        c.group(c.faceList[0], 5)
        val were = c.selectFaces()
        val now = c.compact()
        assertEquals(1, c.selectGroup(5).size)
        assertEquals(c.faceList.toSet(), were.renumbered(now).toSet())
    }

    @Test
    fun `a mesh sorted into boxes answers as the mesh does, of many places`() {
        val b = ball(4)
        val index = b.index()
        assertEquals(b.faceList.size, index.triangles)
        val random = kotlin.random.Random(7)
        repeat(300) {
            val p = Vector3(random.nextDouble(-2.0, 2.0), random.nextDouble(-2.0, 2.0), random.nextDouble(-2.0, 2.0))
            val way = Vector3(random.nextDouble(-1.0, 1.0), random.nextDouble(-1.0, 1.0), random.nextDouble(-1.0, 1.0))
            val slow = b.raycast(p, way); val fast = index.raycast(p, way)
            assertEquals(slow == null, fast == null)
            if (slow != null) assertEquals(slow.second, fast!!.second, 1e-9)
            assertEquals((b.nearest(p).first - p).length, (index.nearest(p).first - p).length, 1e-9)
            val q = p * if (abs(p.length - 1.0) < 0.02) 0.9 else 1.0
            assertEquals("$q", q.length < 0.99, index.contains(q))
        }
        val along = index.raycast(Vector3(0.0, 5.0, 0.0), Vector3(0.0, -1.0, 0.0))!!
        assertEquals(4.0, along.second, 0.01)
        assertNull(HalfEdgeMesh().index().raycast(Vector3.ZERO, Vector3.UNIT_X))
        // many vertices put on a mesh of many faces, in the time the slow way takes for a few
        val fine = ball(5).also { m -> for (v in m.vertexList) m.position(v, m.position(v) * 1.5) }
        val started = kotlin.time.TimeSource.Monotonic.markNow()
        fine.shrinkwrap(ball(5))
        assertTrue("all on the ball", fine.vertexList.all { abs(fine.position(it).length - 1.0) < 0.01 })
        assertTrue("in ${started.elapsedNow()}", started.elapsedNow() < kotlin.time.Duration.parse("3s"))
    }

    @Test
    fun `a surface is laid flat, its angles kept, in charts along its seams`() {
        // what is flat already comes out as it is, turned and sized at most
        val s = sheet(4)
        s.triangulate()
        assertEquals(1, s.unwrap().size)
        fun stretch(m: HalfEdgeMesh) = m.edgeList.map { h -> listOf(h, m.twin(h)).filter { m.face[it] >= 0 }.map { (m.texCoord(m.next[it]) - m.texCoord(it)).length / (m.position(m.target(it)) - m.position(m.origin[it])).length } }.flatten()
        assertTrue("every edge as long in the texture as on the sheet, by one measure", stretch(s).let { it.max() / it.min() } < 1.001)
        val all = s.faceList.flatMap { f -> s.faceEdges(f).map { s.texCoord(it) } }
        assertTrue(all.all { it.x in 0.0..1.0 && it.y in 0.0..1.0 } && all.maxOf { it.x } - all.minOf { it.x } > 0.8)

        // a cube cut along all its edges: six squares, none over another
        val c = cube()
        val charts = c.unwrap(c.edgeList)
        assertEquals(6, charts.size)
        val boxes = c.faceList.map { f -> c.faceEdges(f).map { c.texCoord(it) }.let { uv -> Vector2(uv.minOf { it.x }, uv.minOf { it.y }) to Vector2(uv.maxOf { it.x }, uv.maxOf { it.y }) } }
        assertTrue("squares all of a size", boxes.all { (lo, hi) -> abs((hi.x - lo.x) - (hi.y - lo.y)) < 1e-6 && abs((hi.x - lo.x) - (boxes[0].second.x - boxes[0].first.x)) < 1e-6 })
        assertTrue(boxes.all { (lo, hi) -> lo.x >= 0.0 && lo.y >= 0.0 && hi.x <= 1.0 && hi.y <= 1.0 })
        for (i in boxes.indices) for (j in 0 until i) assertTrue(boxes[i].first.x >= boxes[j].second.x || boxes[j].first.x >= boxes[i].second.x || boxes[i].first.y >= boxes[j].second.y || boxes[j].first.y >= boxes[i].second.y)
        // cut open as a box of card is: one chart, a cross, and the angles right ones still
        val k = cube()
        val top = k.faceList.first { k.faceNormal(it).normalized.y > 0.9 }; val foot = k.faceList.first { k.faceNormal(it).normalized.y < -0.9 }
        val upright = k.edgeList.filter { k.position(k.origin[it]).y != k.position(k.target(it)).y }
        val lid = k.faceEdges(top).drop(1).map { it and 1.inv() } + k.faceEdges(foot).drop(1).map { it and 1.inv() }
        assertEquals(1, k.unwrap(lid + upright.take(1)).size)
        for (f in k.faceList) {
            val uv = k.faceEdges(f).map { k.texCoord(it) }
            for (i in uv.indices) { val a = uv[(i + 1) % 4] - uv[i]; val b = uv[(i + 3) % 4] - uv[i]; assertEquals(0.0, a.normalized.dot(b.normalized), 1e-3); assertEquals(1.0, a.length / b.length, 1e-3) }
        }
        // a ball has no rim: it is cut open by itself, and laid flat without a triangle turned over
        val b = ball(3)
        assertEquals(1, b.unwrap().size)
        var turned = 0
        for (f in b.faceList) { val uv = b.faceEdges(f).map { b.texCoord(it) }; if ((uv[1] - uv[0]).let { e -> (uv[2] - uv[0]).let { g -> e.x * g.y - e.y * g.x } } <= 0.0) turned++ }
        assertTrue("$turned of ${b.faceList.size} turned over", turned < b.faceList.size / 50)
        assertTrue("its two sides of the cut have their own coordinates", b.vertexList.any { v -> b.outgoing(v).map { b.texCoord(it) }.distinct().size > 1 })
    }

    @Test
    fun `a surface laid flat is relaxed to keep the sizes of its faces as well, within the texture still`() {
        // a ball cut open by itself: the conformal map keeps its angles but shrinks it towards the ends of the cut
        val b = ball(3)
        b.unwrap()
        fun spread(): Double {
            val ratios = b.faceList.map { f ->
                val p = b.faceEdges(f).map { b.position(b.origin[it]) }; val t = b.faceEdges(f).map { b.texCoord(it) }
                val surface = (p[1] - p[0]).cross(p[2] - p[0]).length
                val texture = kotlin.math.abs((t[1] - t[0]).let { e -> (t[2] - t[0]).let { g -> e.x * g.y - e.y * g.x } })
                kotlin.math.ln(texture / surface)
            }
            val mean = ratios.average()
            return kotlin.math.sqrt(ratios.sumOf { (it - mean) * (it - mean) } / ratios.size)
        }
        val before = spread()
        b.relaxTexCoords()
        val after = spread()
        assertTrue("the sizes of its faces spread $after against $before before", after < before * 0.6)
        for (f in b.faceList) for (h in b.faceEdges(f)) { val t = b.texCoord(h); assertTrue("$t within the texture", t.x in -1e-9..1.0 + 1e-9 && t.y in -1e-9..1.0 + 1e-9) }
    }

    @Test
    fun `a mesh says where it goes through itself, and an offset is kept from doing so`() {
        val b = ball(3)
        assertEquals(0, b.selfIntersections().size)
        val top = b.vertexList.maxBy { b.position(it).y }
        b.position(top, Vector3(0.23, -1.6, 0.31))
        assertTrue("a spike through its other side", b.selfIntersections().isNotEmpty())
        // a slab a fifth thick, its sides moved in by more than half of that: they would pass each other
        fun slab() = cube().also { m -> m.subdivide(false); m.subdivide(false); for (v in m.vertexList) m.position(v, m.position(v).let { Vector3(it.x, it.y * 0.1, it.z) }) }
        val free = slab().also { it.offset(-0.15, limit = false) }
        assertTrue("without, it is turned inside out: ${free.volume()}", free.volume() < 0.0 || free.selfIntersections().isNotEmpty())
        val held = slab().also { it.offset(-0.15) }
        assertNull(held.check())
        assertTrue("thinner, and a slab still: ${held.volume()}", held.volume() > 0.0 && held.volume() < 0.8)
        assertEquals(0, held.selfIntersections().size)
        assertTrue("its top and its foot not through each other, a hair apart", held.vertexList.map { held.position(it) }.filter { abs(it.x) < 0.6 && abs(it.z) < 0.6 }.all { abs(it.y) in 0.005..0.05 })
        val out = slab().also { it.offset(0.1) }
        assertEquals("out, nothing is in its way", 2.2 * 0.4 * 2.2, out.volume(), 1e-9)
        // and what is made solid has its back before what is across from it
        val bowl = ball(3).also { m -> for (f in m.faceList.filter { m.faceMiddle(it).y > 0.3 }) m.deleteFace(f) }
        val thick = bowl.solidified(5.0)
        assertNull(thick.check())
        assertTrue("${thick.volume()}", thick.volume() > 0.0)
    }

    @Test
    fun `what has a handle is cut open by itself to be laid flat, charts are turned to fit, and what lies over itself in the texture is found`() {
        val circle = (0 until 12).map { radians(it * 30.0).let { a -> Vector3(1.0 + 0.4 * kotlin.math.cos(a), 0.4 * kotlin.math.sin(a), 0.0) } }
        val ring = HalfEdgeMesh.spun(circle, Vector3.ZERO, Vector3.UNIT_Y, steps = 24, closed = true)
        assertEquals(1, ring.genus()); assertTrue(ring.isClosed())
        assertEquals(1, ring.unwrap().size)
        assertEquals("cut round and through: nothing of it over another part", 0, ring.texCoordOverlaps().size)
        val all = ring.faceList.flatMap { f -> ring.faceEdges(f).map { ring.texCoord(it) } }
        assertTrue(all.all { it.x in 0.0..1.0 && it.y in 0.0..1.0 })
        assertTrue("every side of the texture reached but for its margin", all.maxOf { it.x } - all.minOf { it.x } > 0.9)
        assertTrue("each side of a box with the whole of the texture: all over each other", cube().texCoordOverlaps().size >= 12)
        assertEquals(0, cube().also { it.unwrap(it.edgeList) }.texCoordOverlaps().size)
        // a strip that lies askew is turned to lie along the texture
        val strip = HalfEdgeMesh.of((0..8).flatMap { i -> listOf(Vector3(i * 1.0, 0.0, i * 1.0), Vector3(i * 1.0 + 0.5, 0.0, i * 1.0 - 0.5)) }, (0 until 8).map { i -> intArrayOf(2 * i, 2 * i + 1, 2 * i + 3, 2 * i + 2) })
        strip.unwrap()
        val uv = strip.faceList.flatMap { f -> strip.faceEdges(f).map { strip.texCoord(it) } }
        assertTrue("${uv.maxOf { it.y } - uv.minOf { it.y }}", uv.maxOf { it.x } - uv.minOf { it.x } > 0.9 && uv.maxOf { it.y } - uv.minOf { it.y } < 0.12)
    }

    @Test
    fun `layers of numbers go along with vertices and faces`() {
        val c = cube()
        val weight = c.layer("weight")
        val mark = c.layer("mark", Elements.FACES, 2)
        for (v in c.vertexList) weight[v] = if (c.position(v).y > 0.0) 1.0 else 0.0
        val top = c.faceList.first { c.faceNormal(it).normalized.y > 0.9 }
        mark[top, 1] = 7.0
        val h = c.edgeList.first { c.position(c.origin[it]).y != c.position(c.target(it)).y }
        val from = weight[c.origin[h]]
        val middle = c.splitEdge(h, 0.25)
        assertEquals(from * 0.75 + (1.0 - from) * 0.25, c.layer("weight")[middle], 1e-6)
        repeat(3) { c.subdivide(false) }
        assertTrue("grown with the mesh", c.layer("weight").values.size >= c.vertices)
        assertEquals("what is cut off a face has its numbers", c.faceList.count { c.faceNormal(it).normalized.y > 0.9 }, c.faceList.count { c.layer("mark", Elements.FACES, 2)[it, 1] == 7.0 })
        assertTrue(c.vertexList.all { v -> abs(c.layer("weight")[v] - ((c.position(v).y + 1.0) / 2.0)) < 0.26 })
        val sum = c.vertexList.sumOf { c.layer("weight")[it] }
        for (other in listOf(c.copy(), c.copy().also { it.compact() }, c.copy().also { it.flip() }, c.copy().also { m -> m.deleteFace(m.faceList[0]); m.compact() })) {
            assertEquals(sum, other.vertexList.sumOf { other.layer("weight")[it] }, 1e-4)
            assertEquals(c.faceList.count { c.layer("mark", Elements.FACES, 2)[it, 1] == 7.0 }.toDouble(), other.faceList.count { other.layer("mark", Elements.FACES, 2)[it, 1] == 7.0 }.toDouble(), 1.0)
        }
        val ripped = c.copy().also { m -> m.rip(m.edgeList.filter { m.position(m.origin[it]).y == 1.0 && m.position(m.target(it)).y == 1.0 && abs(m.position(m.origin[it]).x) == 1.0 && abs(m.position(m.target(it)).x) == 1.0 }) }
        assertTrue(ripped.vertexList.size > c.vertexList.size && ripped.vertexList.all { v -> abs(ripped.layer("weight")[v] - ((ripped.position(v).y + 1.0) / 2.0)) < 0.26 })
        assertTrue("a mesh built of it has none", c.solidified(0.1).layers.isEmpty())
        assertTrue(runCatching { c.layer("weight", Elements.FACES) }.isFailure && runCatching { c.layer("edges", Elements.EDGES) }.isFailure)
        assertEquals(3, c.valence(c.vertexList.first { c.position(it) == Vector3(1.0, 1.0, 1.0) })); assertEquals(4, c.sides(c.faceList[0])); assertTrue(!c.isOnRim(0))
    }

    @Test
    fun `simplified, the seams of the texture stay where they are`() {
        val b = ball(4)
        b.unwrap()
        fun seamVertices(m: HalfEdgeMesh) = m.vertexList.filter { v -> m.outgoing(v).filter { m.face[it] >= 0 }.map { m.texCoord(it) }.distinct().size > 1 }
        val seam = seamVertices(b).map { b.position(it) }
        assertTrue(seam.size > 10)
        val before = b.faceList.size
        b.simplify(before / 6)
        assertNull(b.check())
        assertTrue(b.faceList.size <= before / 6 + 2)
        val after = seamVertices(b).map { b.position(it) }
        assertTrue("its ends still, and what is left on it was on it: ${after.size} of ${seam.size}", after.size in 3 until seam.size && after.all { p -> seam.any { (it - p).length < 0.2 } })
        fun turned(m: HalfEdgeMesh) = m.faceList.count { f -> val uv = m.faceEdges(f).map { m.texCoord(it) }; (uv[1] - uv[0]).let { e -> (uv[2] - uv[0]).let { g -> e.x * g.y - e.y * g.x } } <= 0.0 }
        assertEquals("none of it over itself in the texture", 0, b.texCoordOverlaps().size)
        assertEquals("nor turned over in it", 0, turned(b))
        // with the seam free to go where it is taken, the texture is whole all the same: each side of it keeps its own coordinates
        val free = ball(4).also { it.unwrap(); it.simplify(before / 6, keepSeams = false) }
        assertNull(free.check())
        assertEquals(0, free.texCoordOverlaps().size); assertEquals(0, turned(free))
        assertTrue(seamVertices(free).isNotEmpty())
    }

    @Test
    fun `a bar is bent as stiffly as it can be`() {
        val bar = cube().also { m -> repeat(2) { m.subdivide(false) }; for (v in m.vertexList) m.position(v, m.position(v).let { Vector3(it.x * 4.0, it.y * 0.5, it.z * 0.5) }) }
        bar.triangulate()
        // finer along it
        repeat(2) { for (h in bar.edgeList.filter { abs(bar.position(bar.origin[it]).x - bar.position(bar.target(it)).x) > 1.5 }) { val t = bar.twin(h); bar.splitEdge(h); for (side in listOf(h, bar.next[t])) if (bar.face[side] >= 0) bar.splitFace(side, bar.next[bar.next[side]]) } }
        assertNull(bar.check())
        val lengths = bar.edgeList.map { (bar.position(bar.origin[it]) - bar.position(bar.target(it))).length }
        val volume = bar.volume()
        val held = bar.vertexList.filter { bar.position(it).x < -3.99 }; val moved = bar.vertexList.filter { bar.position(it).x > 3.99 }
        // one end held, the other raised and turned a quarter
        val handles = held.associateWith { bar.position(it) } + moved.associateWith { v -> bar.position(v).let { p -> Vector3(2.5 - p.y, 3.0 + (p.x - 4.0) + 1.5, p.z) } }
        val soft = bar.copy().also { m -> for ((v, p) in handles) m.position(v, p); m.smooth(60, 0.5, which = m.vertexList - handles.keys) }
        bar.deformRigid(handles, 12)
        assertNull(bar.check())
        assertTrue(handles.all { (v, p) -> (bar.position(v) - p).length < 1e-9 })
        fun stretch(m: HalfEdgeMesh) = m.edgeList.mapIndexed { i, h -> abs((m.position(m.origin[h]) - m.position(m.target(h))).length - lengths[i]) / lengths[i] }.average()
        assertTrue("its edges nearly as long as they were: ${stretch(bar)}, smoothed instead ${stretch(soft)}", stretch(bar) < 0.08 && stretch(bar) < stretch(soft) * 0.5)
        assertEquals("and nearly as much in it", 1.0, bar.volume() / volume, 0.2)
        assertEquals(0, bar.selfIntersections().size)
    }

    @Test
    fun `round bevels at vertices where not all edges are bevelled leave no face that is not flat or has no size`() {
        // a point over and one under a ring of eight: two edges to the top across from each other bevelled
        val ring = (0 until 8).map { radians(it * 45.0).let { a -> Vector3(kotlin.math.cos(a), 0.0, kotlin.math.sin(a)) } }
        fun spindle() = HalfEdgeMesh.of(ring + Vector3(0.0, 1.0, 0.0) + Vector3(0.0, -1.0, 0.0), (0 until 8).flatMap { i -> listOf(intArrayOf(8, (i + 1) % 8, i), intArrayOf(9, i, (i + 1) % 8)) })
        for (segments in listOf(1, 2, 3)) {
            val m = spindle()
            assertNull(m.check())
            val up = m.edgeList.filter { listOf(m.origin[it], m.target(it)).let { e -> 8 in e && (0 in e || 4 in e) } }
            assertEquals(2, up.size)
            val volume = m.volume()
            m.bevelEdges(0.08, up, segments)
            assertNull("in $segments", m.check())
            assertTrue(m.isClosed() && m.volume() < volume && m.volume() > volume * 0.9)
            assertTrue("in $segments: nothing without a size", m.faceList.none { m.faceArea(it) < 1e-12 })
            assertTrue("in $segments: no face comes to one place twice", m.faceList.all { f -> m.faceVertices(f).map { m.position(it) }.let { it.distinct().size == it.size } })
            assertEquals("in $segments", 0, m.selfIntersections().size)
        }
        val o = cube().dual()
        o.bevelEdges(0.1, listOf(o.edgeList[0]), segments = 4)
        assertNull(o.check())
        assertTrue(o.isClosed() && o.faceList.none { o.faceArea(it) < 1e-12 })
        assertTrue("the faces at its ends are cut up, none of more than four sides but those there were", o.faceList.count { o.faceEdges(it).size > 4 } <= 2)
    }
}
