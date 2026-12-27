package org.openrndr.extra.mesh.halfedge

import kotlin.test.Test
import org.openrndr.extra.meshgenerators.box
import org.openrndr.extra.meshgenerators.buildIndexedMesh
import org.openrndr.math.Vector3
import kotlin.math.abs

class HalfEdgeMeshTest {
    // a cube of 2, of eight vertices and six quads
    private fun cube() = buildIndexedMesh { box(2.0, 2.0, 2.0) }.toHalfEdgeMesh()

    // a sheet of n by n quads in the xz plane, a meter each, open all around
    private fun sheet(n: Int): HalfEdgeMesh {
        val positions = (0..n).flatMap { j -> (0..n).map { i -> Vector3(i.toDouble(), 0.0, j.toDouble()) } }
        val quads = (0 until n).flatMap { j -> (0 until n).map { i -> (j * (n + 1) + i).let { a -> intArrayOf(a, a + n + 1, a + n + 2, a + 1) } } }
        return HalfEdgeMesh.of(positions, quads)
    }

    private fun counts(m: HalfEdgeMesh) = Triple(m.vertexList.size, m.edgeList.size, m.faceList.size)






    @Test
    fun `subdividing makes every face quads about its middle, and smooth rounds it`() {
        val m = cube()
        m.subdivide(smooth = false)
        assertNull(m.check())
        assertEquals("a vertex more for every edge and every face", Triple(26, 48, 24), counts(m))
        assertTrue("all quads", m.faceList.all { m.faceEdges(it).size == 4 })
        assertEquals("the same cube", 8.0, m.volume(), 1e-6)
        // each face's texture still once over it: the new corners at halves
        val uv = m.texCoords!!
        assertTrue("texture coordinates at halves", (0 until m.halfEdges).filter { m.face[it] >= 0 }.all { h -> (0..1).all { abs(uv[h * 2 + it] * 2 - kotlin.math.round(uv[h * 2 + it] * 2)) < 1e-6 } })
        assertEquals("a middle in every face", 24, (0 until m.halfEdges).count { m.face[it] >= 0 && uv[it * 2] == 0.5f && uv[it * 2 + 1] == 0.5f })

        // after one step, by hand: the corners at 5/9 on each axis, the edges' vertices at 3/4 on two, the faces' at 1
        val once = cube().also { it.subdivide() }
        assertEquals(listOf(0.9623, 1.0, 1.0607), once.vertexList.map { kotlin.math.round(once.position(it).length * 1e4) / 1e4 }.distinct().sorted())
        val round = cube()
        repeat(3) { round.subdivide() }
        assertNull(round.check())
        assertEquals(6 * 64, round.faceList.size)
        val radii = round.vertexList.map { round.position(it).length }
        assertTrue("nearly a ball: ${radii.min()} to ${radii.max()}", radii.max() - radii.min() < 0.12 && radii.max() < 1.3)
        // the limit of a cube of 2 under Catmull and Clark's rules closes in less than the cube
        val closed = round.volume()
        assertTrue("closes in $closed", closed in 2.0..4.2)
    }

    @Test
    fun `an open sheet subdivides to a sheet with the same outline`() {
        val m = sheet(2)
        assertEquals(Triple(9, 12, 4), counts(m))
        m.subdivide()
        assertNull(m.check())
        assertEquals(Triple(25, 40, 16), counts(m))
        assertTrue("flat", m.vertexList.all { abs(m.position(it).y) < 1e-6 })
        val xs = m.vertexList.map { m.position(it).x }; val zs = m.vertexList.map { m.position(it).z }
        // its corners are rounded towards their neighbours, its sides stay straight
        assertTrue(xs.min() >= -1e-6 && xs.max() <= 2.0 + 1e-6 && zs.min() >= -1e-6 && zs.max() <= 2.0 + 1e-6)
        assertEquals("the middles of its sides where they were", 0.0, m.vertexList.minOf { abs(m.position(it).x) + abs(m.position(it).z - 1.0) }, 1e-6)
    }

    @Test
    fun `smoothing draws a cube in, Taubin's steps much less, and a kept rim stays`() {
        val shrunk = cube().also { it.subdivide(false); it.smooth(10, 0.5) }
        val kept = cube().also { it.subdivide(false); it.smooth(10, 0.5, -0.53) }
        val before = 8.0
        val a = shrunk.volume(); val b = kept.volume()
        assertTrue("shrunk to $a, with Taubin to $b", a < 0.6 * before && b > 0.8 * before)
        val s = sheet(4)
        val middle = s.vertexList.first { s.position(it) == Vector3(2.0, 0.0, 2.0) }
        s.position(middle, Vector3(2.0, 1.0, 2.0))
        s.smooth(5, 0.5, keepBoundary = true)
        assertTrue("the bump spread out", s.position(middle).y < 0.5 && s.vertexList.count { s.position(it).y > 0.01 } > 1)
        assertTrue("the rim where it was", s.vertexList.filter { v -> s.outgoing(v).any { s.isBoundary(it) } }.all { s.position(it).y == 0.0 })
    }

    @Test
    fun `a face extruded is moved out with a wall for each of its edges`() {
        val m = cube()
        val top = m.faceList.first { m.faceNormal(it).normalized.y > 0.9 }
        val walls = m.extrude(listOf(top), 0.5)
        assertNull(m.check())
        assertEquals(4, walls.size)
        assertEquals(Triple(12, 20, 10), counts(m))
        assertTrue("walls of four sides, facing out", walls.all { m.faceEdges(it).size == 4 && abs(m.faceNormal(it).normalized.y) < 1e-6 && m.faceNormal(it).dot(m.faceMiddle(it)) > 0.0 })
        assertEquals("the top half a meter up", 1.5, m.faceMiddle(top).y, 1e-6)
        assertEquals("the cube and a slab on it", 8.0 + 2.0, m.volume(), 1e-6)
    }

    @Test
    fun `faces extruded together stay joined, with walls only round their outline`() {
        val m = cube().also { it.subdivide(false) }
        // the four quads of the top
        val top = m.faceList.filter { m.faceNormal(it).normalized.y > 0.9 }
        assertEquals(4, top.size)
        val walls = m.extrude(top, 1.0)
        assertNull(m.check())
        assertEquals("a wall for each of the eight edges about them", 8, walls.size)
        assertEquals(Triple(26 + 8, 48 + 16, 24 + 8), counts(m))
        assertEquals(8.0 + 4.0, m.volume(), 1e-6)
        // two of them, next to each other: six edges about them, and the vertex between them on the rim of the top moves with them
        val two = cube().also { it.subdivide(false) }
        val pair = two.faceList.filter { two.faceNormal(it).normalized.y > 0.9 }.filter { two.faceMiddle(it).x < 0.0 }
        assertEquals(6, two.extrude(pair, 1.0).size)
        assertNull(two.check())
        assertEquals(8.0 + 2.0, two.volume(), 1e-6)
    }

    @Test
    fun `a region that reaches the rim of an open sheet, and one that leaves a single face at a vertex, extrude too`() {
        val m = sheet(3)
        // the corner face and the one beside it: three of their edges are on the rim
        val region = m.faceList.filter { m.faceMiddle(it).z < 1.0 && m.faceMiddle(it).x < 2.0 }
        assertEquals(2, region.size)
        val walls = m.extrude(region, 1.0, Vector3.UNIT_Y)
        assertNull(m.check())
        assertEquals("a wall for every edge about them, those on the rim too", 6, walls.size)
        assertTrue(region.all { abs(m.faceMiddle(it).y - 1.0) < 1e-6 })
        assertEquals("nothing else moved", 6, m.vertexList.count { m.position(it).y > 0.5 })
        // all of a cube's faces but one: at each vertex of that one, the region goes all round but for it
        val c = cube()
        val bottom = c.faceList.first { c.faceNormal(c.faceList.first()).length > 0.0 && c.faceNormal(it).normalized.y < -0.9 }
        val walls2 = c.extrude(c.faceList - bottom, 0.5, Vector3.UNIT_Y)
        assertNull(c.check())
        assertEquals(4, walls2.size)
        assertEquals(Triple(12, 20, 10), counts(c))
        assertEquals("the bottom where it was", -1.0, c.faceMiddle(bottom).y, 1e-6)
        assertEquals(8.0 + 2.0, c.volume(), 1e-6)
    }


    // a square of 4 in the xz plane facing up, with square holes of 1 in it at [at], going round the way [turned] or the other
    private fun holed(at: List<Vector3>, turned: Boolean = false): HalfEdgeMesh {
        fun square(m: Vector3, r: Double) = listOf(Vector3(m.x - r, 0.0, m.z - r), Vector3(m.x - r, 0.0, m.z + r), Vector3(m.x + r, 0.0, m.z + r), Vector3(m.x + r, 0.0, m.z - r))
        val positions = square(Vector3.ZERO, 2.0) + at.flatMap { square(it, 0.5) }
        val loops = listOf(intArrayOf(0, 1, 2, 3)) + at.indices.map { k -> IntArray(4) { 4 + k * 4 + it }.let { if (turned) it.reversedArray() else it } }
        return HalfEdgeMesh.ofLoops(positions, listOf(loops))
    }

    // the area of a mesh's faces that face up, and of its triangles as a MeshData
    private fun area(m: HalfEdgeMesh) = m.faceList.sumOf { m.faceNormal(it).y / 2.0 }
    private fun area(mesh: org.openrndr.extra.mesh.IMeshData): Double {
        val p = mesh.vertexData.positions
        return mesh.triangulate().polygons.sumOf { t -> (p[t.positions[1]] - p[t.positions[0]]).cross(p[t.positions[2]] - p[t.positions[0]]).y / 2.0 }
    }



    @Test
    fun `a face with a hole subdivides, and extrudes with walls about it and in its hole`() {
        val m = holed(listOf(Vector3.ZERO))
        m.subdivide(smooth = false)
        assertNull(m.check())
        assertTrue("all quads", m.faceList.all { m.faceEdges(it).size == 4 })
        assertEquals(15.0, area(m), 1e-6)

        val e = holed(listOf(Vector3.ZERO))
        val walls = e.extrude(e.faceList, 1.0)
        assertNull(e.check())
        assertEquals(8, walls.size)
        assertTrue(walls.all { e.faceEdges(it).size == 4 && abs(e.faceNormal(it).y) < 1e-9 })
        assertEquals("its walls: 16 about it and 4 in the hole", 20.0, walls.sumOf { e.faceNormal(it).length / 2.0 }, 1e-6)
        assertTrue("those in the hole face into it", walls.filter { e.faceMiddle(it).let { p -> abs(p.x) < 1.0 && abs(p.z) < 1.0 } }.all { e.faceNormal(it).dot(e.faceMiddle(it)) < 0.0 })
        assertEquals(15.0, area(e), 1e-6)
        assertEquals(1.0, e.faceMiddle(e.faceList[0]).y, 1e-6)
    }


    @Test
    fun `the triangles of a face with a hole as half-edges are those of the face, each corner its own, and cover it`() {
        val m = holed(listOf(Vector3.ZERO))
        val f = m.faceList.single()
        val edges = m.faceTriangleEdges(f)
        assertEquals(m.faceTriangles(f), edges.map { (a, b, c) -> Triple(m.origin[a], m.origin[b], m.origin[c]) })
        val used = edges.flatMap { it.toList() }.toSet()
        assertTrue("half-edges of the face", used.all { m.face[it] == f })
        assertEquals("every corner of it, those at the bridge too", m.faceEdges(f).toSet(), used)
        val area = edges.sumOf { (a, b, c) ->
            val p = m.position(m.origin[a])
            (m.position(m.origin[b]) - p).cross(m.position(m.origin[c]) - p).y / 2.0
        }
        assertEquals(15.0, area, 1e-6)
    }

    private fun rims(m: HalfEdgeMesh) =(0 until m.halfEdges).filter { m.origin[it] >= 0 && m.face[it] < 0 }.map { h -> m.loop(h).min() }.distinct().size

    @Test
    fun `a face deleted leaves a hole, and takes the edges and vertices only it had`() {
        val c = cube()
        val top = c.faceList.first { c.faceNormal(it).normalized.y > 0.9 }
        c.deleteFace(top)
        assertNull(c.check())
        assertEquals(Triple(8, 12, 5), counts(c))
        assertEquals(1, rims(c))
        assertEquals(4, c.edgeList.count { c.isBoundary(it) })
        // one next to it: the edge between them goes
        c.deleteFace(c.faceList.first { c.faceNormal(it).normalized.x > 0.9 })
        assertNull(c.check())
        assertEquals(Triple(8, 11, 4), counts(c))
        assertEquals(1, rims(c))
        for (f in c.faceList) c.deleteFace(f)
        assertEquals("nothing left", Triple(0, 0, 0), counts(c))

        val s = sheet(3)
        s.deleteFace(s.faceList.single { s.faceMiddle(it) == Vector3(1.5, 0.0, 1.5) })
        assertNull(s.check())
        assertEquals(Triple(16, 24, 8), counts(s))
        assertEquals("the rim about it and that of the hole", 2, rims(s))
        s.deleteFace(s.faceList.single { s.faceMiddle(it) == Vector3(0.5, 0.0, 0.5) })
        assertNull(s.check())
        assertEquals("a corner less: a vertex and two edges", Triple(15, 22, 7), counts(s))
        // two that touch at a vertex only: it stays, with all four of its edges
        val p = sheet(2)
        for (f in p.faceList.filter { p.faceMiddle(it).let { m -> (m.x < 1.0) == (m.z < 1.0) } }) p.deleteFace(f)
        assertNull(p.check())
        assertEquals(Triple(7, 8, 2), counts(p))
        assertEquals(4, p.outgoing(p.vertexList.single { p.position(it) == Vector3(1.0, 0.0, 1.0) }).size)

        val h = holed(listOf(Vector3.ZERO))
        h.deleteFace(h.faceList[0])
        assertEquals("a face with a hole goes with its bridge", Triple(0, 0, 0), counts(h))
    }

    @Test
    fun `the faces of a region are joined into one, the vertices only they met at gone`() {
        val s = sheet(2)
        assertEquals(1, s.joinFaces(s.faceList).size)
        assertNull(s.check())
        assertEquals("the middle vertex and its four edges gone", Triple(8, 8, 1), counts(s))
        assertEquals(4.0, area(s), 1e-6)
        assertEquals(4.0, area(s.toMeshData()), 1e-6)

        val c = cube().also { it.subdivide(false) }
        val top = c.faceList.filter { c.faceNormal(it).normalized.y > 0.9 }
        val joined = c.joinFaces(top)
        assertNull(c.check())
        assertEquals(Triple(26 - 1, 48 - 4, 24 - 3), counts(c))
        assertEquals(8, c.faceEdges(joined.single()).size)
        assertEquals(8.0, c.volume(), 1e-6)
        // a region in two parts: the top and the bottom
        val two = cube().also { it.subdivide(false) }
        assertEquals(2, two.joinFaces(two.faceList.filter { abs(two.faceNormal(it).normalized.y) > 0.9 }).size)
        assertNull(two.check())
        assertEquals(24 - 6, two.faceList.size)

        // all round the middle: a bridge stays, and with the middle deleted it is a face with a hole
        val r = sheet(3)
        val middle = r.faceList.single { r.faceMiddle(it) == Vector3(1.5, 0.0, 1.5) }
        val ring = r.joinFaces(r.faceList - middle).single()
        assertNull(r.check())
        assertEquals(Triple(16, 12 + 4 + 1, 2), counts(r))
        assertEquals(2, r.faceEdges(ring).count { r.isBridge(it) })
        r.deleteFace(middle)
        assertNull(r.check())
        assertEquals(Triple(16, 17, 1), counts(r))
        assertEquals(2, rims(r))
        assertEquals(8.0, area(r), 1e-6)
        assertEquals(8.0, area(r.toMeshData()), 1e-6)
        // all of them: nothing stays inside
        val all = sheet(3)
        all.joinFaces(all.faceList)
        assertNull(all.check())
        assertEquals(Triple(12, 12, 1), counts(all))
        assertEquals(9.0, area(all.toMeshData()), 1e-6)
    }

    @Test
    fun `the corners of a cube cut off leave six octagons and eight triangles`() {
        val c = cube()
        val corners = c.chamferVertices(0.5)
        assertNull(c.check())
        assertEquals(8, corners.size)
        assertEquals(Triple(24, 36, 14), counts(c))
        assertTrue(corners.all { c.faceEdges(it).size == 3 && c.faceNormal(it).dot(c.faceMiddle(it)) > 0.0 })
        assertEquals(6, c.faceList.count { c.faceEdges(it).size == 8 })
        assertTrue(c.faceList.all { c.isConvex(it) })
        assertEquals("the cube less eight corners of an eighth of a half cubed over six each", 8.0 - 8 * 0.125 / 6.0, c.volume(), 1e-6)
    }

    @Test
    fun `faces inset keep their place and get a frame, and a frame solidified is closed`() {
        val c = cube()
        val inner = c.faceList
        val walls = c.inset(inner, 0.25)
        assertNull(c.check())
        assertEquals(24, walls.size)
        assertEquals(Triple(8 + 24, 12 + 48, 6 + 24), counts(c))
        assertTrue("each a square of one and a half", inner.all { abs(c.faceNormal(it).length / 2.0 - 2.25) < 1e-6 })
        assertEquals(8.0, c.volume(), 1e-6)
        assertTrue(!HalfEdgeMesh.of(listOf(Vector3.ZERO, Vector3(2.0, 0.0, 0.0), Vector3(1.0, 0.0, -1.0), Vector3(1.0, 0.0, -3.0)), listOf(intArrayOf(0, 1, 2, 3))).let { it.isConvex(it.faceList[0]) })
        // the insides taken out and what is left given a thickness: a cage of twelve bars
        for (f in inner) c.deleteFace(f)
        assertNull(c.check())
        assertEquals(6, rims(c))
        val cage = c.solidified(0.25)
        assertNull(cage.check())
        assertTrue("closed", cage.edgeList.none { cage.isBoundary(it) })
        assertEquals("24 faces and their backs and a quad for each edge of the six windows", 24 + 24 + 24, cage.faceList.size)
        // the cube less the cube inside it and less six windows through its wall
        val inside = 2.0 - 2 * 0.25 / kotlin.math.sqrt(3.0)
        val closed = cage.volume()
        assertTrue("closes in $closed", closed > 0.5 && closed < 8.0 - inside * inside * inside)
        // and rounded
        cage.subdivide()
        assertNull(cage.check())
        assertTrue(cage.faceList.all { cage.faceEdges(it).size == 4 })
    }

    @Test
    fun `a cube sliced keeps what is before the plane, capped, and closed`() {
        val c = cube()
        val caps = c.slice(Vector3(0.0, 0.5, 0.0), Vector3(0.0, -1.0, 0.0))
        assertNull(c.check())
        assertEquals(1, caps.size)
        assertEquals(Triple(8, 12, 6), counts(c))
        assertEquals("the cap faces up", 1.0, c.faceNormal(caps[0]).normalized.y, 1e-9)
        assertEquals(2.0 * 2.0 * 1.5, c.volume(), 1e-6)
        assertEquals("the cap alone", 2, c.faceTriangles(caps[0]).size)
        // aslant, through three of its edges at a corner: a corner cut off
        val k = cube()
        val cap = k.slice(Vector3(0.5, 0.5, 0.5), Vector3(-1.0, -1.0, -1.0)).single()
        assertNull(k.check())
        assertEquals(3, k.faceEdges(cap).size)
        assertEquals(Triple(10, 15, 7), counts(k))
        assertTrue(k.edgeList.none { k.isBoundary(it) })
        // uncapped it is open
        val open = cube()
        assertTrue(open.slice(Vector3.ZERO, Vector3.UNIT_X, cap = false).isEmpty())
        assertNull(open.check())
        assertEquals(Triple(8, 12, 5), counts(open))
        assertEquals(1, rims(open))
    }

    @Test
    fun `the hull of points is closed and faces out, and the edges of a cube as rods are a closed mesh`() {
        val random = kotlin.random.Random(3)
        val points = (0 until 60).map { Vector3(random.nextDouble() - 0.5, random.nextDouble() - 0.5, random.nextDouble() - 0.5) } + (0 until 8).map { Vector3(if (it and 1 == 0) -1.0 else 1.0, if (it and 2 == 0) -1.0 else 1.0, if (it and 4 == 0) -1.0 else 1.0) }
        val hull = HalfEdgeMesh.of(points, convexHull(points))
        assertNull(hull.check())
        assertTrue(hull.edgeList.none { hull.isBoundary(it) })
        assertEquals("the cube about them", 8.0, hull.volume(), 1e-9)

        val frame = cube().wireframe(0.1, 6, 0.5)
        assertNull(frame.check())
        assertTrue("closed", frame.edgeList.none { frame.isBoundary(it) })
        assertTrue("twelve rods of six sides, and the joints", frame.faceList.count { frame.faceEdges(it).size == 4 } >= 72 && frame.faceList.size > 72)
        val volume = frame.volume()
        // twelve rods of two less their ends, six sided, and eight joints
        assertTrue("closes in $volume", volume > 12 * 1.6 * 0.0259 && volume < 12 * 2.0 * 0.0315 + 8 * 0.02)
        frame.subdivide()
        assertNull(frame.check())
    }

    @Test
    fun `rods of some edges only are closed, of lengths, about balls and with a texture, and struts and joints are each their own`() {
        val c = cube()
        fun closed(m: HalfEdgeMesh) = m.check() == null && m.edgeList.none { m.isBoundary(it) }
        // the four edges of the top and one down from it, which ends alone; and one edge alone
        val top = c.faceList.first { c.faceNormal(it).normalized.y > 0.9 }
        val down = c.edgeList.first { h -> (c.position(c.origin[h]).y > 0.0) != (c.position(c.target(h)).y > 0.0) }
        val some = c.wireframe(0.1, 6, edges = c.faceEdges(top) + down)
        assertTrue("closed", closed(some))
        assertEquals("one piece", 1, some.islands().size)
        assertEquals("five rods of six sides", 30, some.selectGroup(0).size)
        assertTrue("joints and the closed end", some.selectGroup(1).any { some.sides(it) == 6 })
        assertTrue("nothing below the one that goes down", some.vertexList.all { some.position(it).y > -1.0 - 1e-9 })
        val one = c.wireframe(0.1, 6, edges = listOf(down))
        assertTrue(closed(one)); assertEquals(8, one.faceList.size)
        assertEquals("a rod of two, six sided", 2.0 * 1.5 * kotlin.math.sqrt(3.0) * 0.01, one.volume(), 1e-6)
        // two in one line have a joint between them
        val line = sheet(2).let { m -> m.wireframe(0.05, 6, edges = m.edgeList.filter { h -> m.position(m.origin[h]).z == 1.0 && m.position(m.target(h)).z == 1.0 }) }
        assertTrue(closed(line)); assertEquals(1, line.islands().size)

        val lengths = c.wireframe(0.1, 6, segments = 3)
        assertTrue(closed(lengths)); assertEquals(12 * 6 * 3, lengths.selectGroup(0).size)
        assertEquals("as much as of one length", c.wireframe(0.1, 6).volume(), lengths.volume(), 1e-6)

        val balls = c.wireframe(0.05, 6, joint = 0.25)
        assertTrue(closed(balls)); assertEquals(1, balls.islands().size)
        val more = balls.volume() - c.wireframe(0.05, 6).volume()
        assertTrue("eight balls of a quarter, of 42 points, and their collars: $more", more > 8 * 0.9 * 4.0 / 3.0 * kotlin.math.PI * 0.25 * 0.25 * 0.25 * 0.8 && more < 8 * 4.0 / 3.0 * kotlin.math.PI * 0.3 * 0.3 * 0.3)
        assertTrue("the rods end outside them", balls.selectGroup(0).vertices().all { v -> c.vertexList.all { (balls.position(v) - c.position(it)).length > 0.25 } })

        for (joint in listOf(0.0, 0.2)) {
            val own = c.wireframe(0.1, 6, segments = 2, joint = joint, coords = WireCoords.OWN)
            assertTrue(closed(own) && own.texCoords != null)
            assertTrue("once round each rod, and along it by its length", own.selectGroup(0).all { f -> own.faceEdges(f).map { own.texCoord(it) }.let { t -> t.maxOf { it.x } - t.minOf { it.x } in 0.16..0.17 && t.all { it.x in 0.0..1.0 && it.y >= 0.0 } } })
            // a hull of the ends of rods alone can have a face over the top of it, which is all round; a ball has a point there
            assertTrue("no face of a ball across where round begins anew", own.selectGroup(1).all { f -> own.faceEdges(f).map { own.texCoord(it) }.let { t -> (joint == 0.0 || t.maxOf { it.x } - t.minOf { it.x } <= 0.5) && t.all { it.y in 0.0..1.0 } } })
        }
        val mapped = cube().also { it.unwrapSphere() }
        val has = mapped.faceList.flatMap { f -> mapped.faceEdges(f).map { mapped.texCoord(it) } }.toSet()
        val kept = mapped.wireframe(0.1, 6, coords = WireCoords.KEPT)
        assertTrue(closed(kept))
        assertTrue("each joint and each end of a rod of a point the cube has", kept.faceList.all { f -> kept.faceEdges(f).all { kept.texCoord(it) in has } })
        assertNull("none to keep", sheet(1).wireframe(0.1, coords = WireCoords.KEPT).texCoords)

        val struts = c.struts(0.1, 6, segments = 2, coords = WireCoords.OWN)
        assertTrue(closed(struts)); assertEquals(12, struts.islands().size)
        assertEquals(12 * 2.0 * 1.5 * kotlin.math.sqrt(3.0) * 0.01, struts.volume(), 1e-6)
        assertEquals("open without caps", 24, rims(c.struts(0.1, 6, caps = false)))
        assertEquals(2, c.struts(0.1, edges = c.edgeList.take(2)).islands().size)

        for ((base, faces) in listOf(JointBase.TETRA to 4, JointBase.OCTA to 8, JointBase.ICOSA to 20)) for (n in 1..3) {
            val (points, triangles) = geodesic(base, n)
            assertEquals(faces * n * n, triangles.size); assertEquals(faces * n * n / 2 + 2, points.size)
            assertTrue(points.all { abs(it.length - 1.0) < 1e-12 })
            val sphere = HalfEdgeMesh.of(points, triangles)
            assertTrue(closed(sphere) && sphere.faceList.all { sphere.faceNormal(it).dot(sphere.faceMiddle(it)) > 0.0 })
        }
        val joints = c.joints(0.2, JointBase.ICOSA, 2, coords = WireCoords.OWN)
        assertTrue(closed(joints)); assertEquals(8, joints.islands().size); assertEquals(8 * 80, joints.faceList.size)
        assertTrue(joints.vertexList.all { v -> c.vertexList.any { abs((joints.position(v) - c.position(it)).length - 0.2) < 1e-9 } })
        assertEquals(3, c.joints(0.2, vertices = c.vertexList.take(3)).islands().size)
        val two = cube().also { m -> m.mapColors { v -> if (m.position(v).y > 0.0) org.openrndr.color.ColorRGBa.RED else org.openrndr.color.ColorRGBa.BLUE } }
        assertTrue(two.joints(0.2).let { j -> j.vertexList.all { v -> (j.position(v).y > 0.0) == (j.color(v).r > 0.5) } })
    }

    @Test
    fun `a face poked is triangles about a vertex, and an inset too wide for a face does not fit`() {
        val c = cube()
        val top = c.faceList.first { c.faceNormal(it).normalized.y > 0.9 }
        val peak = c.poke(top, Vector3(0.0, 2.0, 0.0))
        assertNull(c.check())
        assertEquals(Triple(9, 16, 9), counts(c))
        assertEquals(4, c.outgoing(peak).size)
        assertTrue(c.outgoing(peak).all { c.faceEdges(c.face[it]).size == 3 && c.faceNormal(c.face[it]).y > 0.0 })
        assertEquals("the cube and a pyramid on it", 8.0 + 4.0 / 3.0, c.volume(), 1e-6)
        val t = cube().also { it.triangulate() }
        t.poke(t.faceList[0])
        assertNull(t.check())
        assertEquals(Triple(9, 21, 14), counts(t))

        val k = cube()
        val f = k.faceList[0]
        assertTrue(k.insetFits(f, k.insetCorners(f) { 0.5 }))
        assertTrue(!k.insetFits(f, k.insetCorners(f) { 1.5 }))
        // one edge further in than the others
        val first = k.edge[f]
        val corners = k.insetCorners(f) { if (it == first) 1.0 else 0.25 }
        assertTrue(k.insetFits(f, corners))
        k.inset(f, corners)
        assertNull(k.check())
        assertEquals("1.5 by 0.75", 1.125, k.faceNormal(f).length / 2.0, 1e-6)
        assertEquals(8.0, k.volume(), 1e-6)
    }

    @Test
    fun `the edges of a cube chamfered leave twelve strips, and only its corners bulge out when it has more faces`() {
        val c = cube()
        assertTrue(c.vertexList.all { c.isConvexVertex(it) })
        val strips = c.chamferEdges(0.25)
        assertNull(c.check())
        assertTrue(c.edgeList.none { c.isBoundary(it) })
        assertEquals(12, strips.size)
        assertEquals("six sides and twelve strips, three meeting in a point at each corner", Triple(32, 48, 18), counts(c))
        val volume = c.volume()
        assertTrue("closes in $volume", volume < 8.0 && volume > 6.0)

        val s = cube().also { it.subdivide(false) }
        assertEquals(8, s.vertexList.count { s.isConvexVertex(it) })
        assertEquals(24, s.edgeList.count { s.isConvexVertex(s.origin[it]) || s.isConvexVertex(s.target(it)) })
        val strips2 = s.chamferEdges(0.25)
        assertNull(s.check())
        assertTrue(s.edgeList.none { s.isBoundary(it) })
        assertEquals("the same solid", volume, s.volume(), 1e-5)
        assertTrue(strips2.size >= 12)
    }

    @Test
    fun `an edge flipped goes between the other two corners, and a cube with spikes has one at each corner`() {
        val m = sheet(1).also { it.triangulate() }
        val diagonal = m.edgeList.single { !m.isBoundary(it) }
        val ends = setOf(m.origin[diagonal], m.target(diagonal))
        val flipped = m.flipEdge(diagonal)
        assertNull(m.check())
        assertEquals(Triple(4, 5, 2), counts(m))
        assertTrue("between the two it was not", setOf(m.origin[flipped], m.target(flipped)).intersect(ends).isEmpty())
        assertTrue(m.faceList.all { m.faceEdges(it).size == 3 && m.faceNormal(it).y > 0.0 })
        assertEquals(1.0, area(m), 1e-9)
        assertTrue("not one along the rim", runCatching { m.flipEdge(m.edgeList.first { m.isBoundary(it) }) }.isFailure)

        val c = cube()
        val spikes = c.crocodile(1.0)
        assertNull(c.check())
        assertEquals("three to a corner", 24, spikes.size)
        assertEquals(Triple(8 + 12, 12 + 12 + 24, 6 + 24), counts(c))
        assertTrue(spikes.all { c.faceEdges(it).size == 3 })
        assertEquals("the corners out along the diagonals", 8, c.vertexList.count { abs(c.position(it).length - (kotlin.math.sqrt(3.0) + 1.0)) < 1e-6 })
        assertTrue(c.volume() > 8.0)
        // a quarter of the way: a vertex on each edge for each end
        val q = cube()
        assertEquals(24, q.crocodile(0.5, 0.25).size)
        assertNull(q.check())
        assertEquals(8 + 24, q.vertexList.size)
        assertEquals(24, q.vertexList.count { v -> q.position(v).let { p -> listOf(p.x, p.y, p.z).count { abs(abs(it) - 0.5) < 1e-6 } == 1 } })
    }

    @Test
    fun `the dual of a cube is an octahedron, facing out, and that of that a cube again`() {
        val o = cube().dual()
        assertNull(o.check())
        assertEquals(Triple(6, 12, 8), counts(o))
        assertTrue(o.faceList.all { o.faceEdges(it).size == 3 && o.faceNormal(it).dot(o.faceMiddle(it)) > 0.0 })
        assertEquals(4.0 / 3.0, o.volume(), 1e-6)
        val c = o.dual()
        assertNull(c.check())
        assertEquals(Triple(8, 12, 6), counts(c))
        assertTrue(c.faceList.all { c.faceEdges(it).size == 4 && c.faceNormal(it).dot(c.faceMiddle(it)) > 0.0 })
    }

    @Test
    fun `a cube off the axis in a kaleidoscope is a closed star of as many points, and the cube stays`() {
        val c = cube()
        for (v in c.vertexList) c.position(v, c.position(v) + Vector3(0.7, 0.0, 0.3))
        val copy = c.copy()
        copy.poke(copy.faceList[0])
        assertEquals("a copy is its own", Triple(8, 12, 6), counts(c))
        val k = c.kaleidoscope(Vector3.ZERO, Vector3.UNIT_Y, 5, 0.3)
        assertNull(k.check())
        assertEquals("the cube stays", Triple(8, 12, 6), counts(c))
        assertTrue("closed", k.edgeList.none { k.isBoundary(it) })
        assertEquals("ten of each face of the wedge", 0, k.faceList.size % 10)
        assertTrue("facing out", k.volume() > 0.0)
        // the same turned a fifth, and mirrored: every vertex has one there
        val places = k.vertexList.map { k.position(it) }
        val turn = 2.0 * kotlin.math.PI / 5
        assertTrue(places.all { p ->
            val q = Vector3(p.x * kotlin.math.cos(turn) + p.z * kotlin.math.sin(turn), p.y, -p.x * kotlin.math.sin(turn) + p.z * kotlin.math.cos(turn))
            places.any { (it - q).length < 1e-5 }
        })
        // two mirrors at a right angle through the middle of a cube: the cube again
        val whole = cube().kaleidoscope(Vector3.ZERO, Vector3.UNIT_Y, 2)
        assertNull(whole.check())
        assertEquals(8.0, whole.volume(), 1e-5)
    }

    @Test
    fun `noise moves every vertex out by no more than asked, and smoothing some vertices leaves the others`() {
        val c = cube().also { it.subdivide(false) }
        val before = c.vertexList.map { c.position(it) }
        assertEquals(1.0, c.vertexNormal(c.vertexList.first { c.position(it) == Vector3(0.0, 1.0, 0.0) }).y, 1e-9)
        c.noise(0.3, kotlin.random.Random(125))
        val moved = c.vertexList.mapIndexed { i, v -> (c.position(v) - before[i]) }
        assertTrue(moved.all { it.length <= 0.3 + 1e-6 } && moved.any { it.length > 0.1 })
        assertTrue("outwards", moved.withIndex().all { (i, m) -> m.dot(before[i]) >= 0.0 })
        // the outline of an inset face alone, with a vertex on each edge: it is rounded, the rest stays
        val k = cube()
        val f = k.faceList[0]
        k.inset(listOf(f), 0.25)
        for (h in k.faceEdges(f)) k.splitEdge(h)
        val outline = k.faceVertices(f)
        val others = k.vertexList - outline.toSet()
        val there = others.map { k.position(it) }
        val area = k.faceNormal(f).length / 2.0
        k.smooth(1, 0.5, which = outline)
        assertNull(k.check())
        assertEquals(there, others.map { k.position(it) })
        assertTrue("its corners drawn in", k.faceNormal(f).length / 2.0 < area)
        assertEquals("in its plane", 0.0, outline.maxOf { v -> abs(abs(k.position(v).dot(k.faceNormal(f).normalized)) - 1.0) }, 1e-6)
    }

    @Test
    fun `a ball of uneven triangles remeshed is of triangles all much alike`() {
        // a ball of 1 as an octahedron subdivided unevenly: three times on one side of it, not at all on the other
        val m = cube().dual()
        repeat(3) {
            for (h in m.edgeList) if (m.position(m.origin[h]).x + m.position(m.target(h)).x > 0.2) {
                m.splitEdge(h)
                for (side in listOf(h, m.next[m.twin(h)])) m.splitFace(side, m.next[m.next[side]])
            }
            for (v in m.vertexList) m.position(v, m.position(v).normalized)
        }
        assertNull(m.check())
        fun lengths(x: HalfEdgeMesh) = x.edgeList.map { (x.position(x.origin[it]) - x.position(x.target(it))).length }
        val before = lengths(m)
        assertTrue("uneven: ${before.min()} to ${before.max()}", before.max() / before.min() > 6.0)
        m.remesh(0.3, 8) { it.normalized }
        assertNull(m.check())
        assertTrue("closed, of triangles", m.edgeList.none { m.isBoundary(it) } && m.faceList.all { m.faceEdges(it).size == 3 })
        val after = lengths(m)
        assertTrue("alike: ${after.min()} to ${after.max()}", after.min() > 0.3 * 0.55 && after.max() < 0.3 * 1.6)
        val valences = m.vertexList.groupingBy { m.outgoing(it).size }.eachCount()
        assertTrue("mostly six edges at a vertex: $valences", valences.keys.all { it in 4..8 } && (valences[6] ?: 0) > m.vertexList.size / 2)
        assertTrue("on the ball, facing out", m.vertexList.all { abs(m.position(it).length - 1.0) < 1e-5 } && m.faceList.all { m.faceNormal(it).dot(m.faceMiddle(it)) > 0.0 })
        assertEquals(4.0 / 3.0 * kotlin.math.PI, m.volume(), 0.25)
        // an open sheet keeps its rim
        val s = sheet(2)
        s.remesh(0.4, 5)
        assertNull(s.check())
        assertEquals(4.0, area(s), 1e-6)
        assertTrue(s.faceList.all { s.faceNormal(it).y > 0.0 })
        assertTrue(s.faceList.size > 20)
    }

    // a ball of 1, of 12 * 4^n triangles: a cube with each face made four n times, its vertices put on the ball
    private fun ball(n: Int): HalfEdgeMesh {
        val m = cube()
        repeat(n) { m.subdivide(false) }
        for (v in m.vertexList) m.position(v, m.position(v).normalized)
        m.triangulate()
        return m
    }

    @Test
    fun `relaxing keeps a ball a ball, smoothing by cotangents moves its vertices along their normals, and a lambda under nothing roughens`() {
        val m = ball(3)
        val random = kotlin.random.Random(1)
        // its vertices shoved about within the ball
        for (v in m.vertexList) m.position(v, (m.position(v) + Vector3(random.nextDouble() - 0.5, random.nextDouble() - 0.5, random.nextDouble() - 0.5) * 0.05).normalized)
        fun spread(x: HalfEdgeMesh) = x.edgeList.map { (x.position(x.origin[it]) - x.position(x.target(it))).length }.let { it.max() / it.min() }
        val before = spread(m)
        val relaxed = m.copy().also { it.relax(10) }
        assertTrue("its edges more alike: $before to ${spread(relaxed)}", spread(relaxed) < before * 0.9)
        assertTrue("still nearly the ball", relaxed.vertexList.all { abs(relaxed.position(it).length - 1.0) < 0.03 })
        // by cotangents a vertex of the ball moves in along its radius, uniformly it also slides
        fun slide(x: HalfEdgeMesh) = x.vertexList.sumOf { v -> m.position(v).let { p -> (x.position(v) - p).let { d -> (d - p * d.dot(p)).length } } }
        val even = m.copy().also { it.smooth(1, 0.5) }
        val curved = m.copy().also { it.smooth(1, 0.5, cotangent = true) }
        assertTrue("slides ${slide(even)} against ${slide(curved)}", slide(curved) < slide(even) * 0.5)
        assertTrue(curved.vertexList.all { curved.position(it).length < 1.0 + 1e-9 })
        val rough = ball(3).also { it.noise(0.05, kotlin.random.Random(2)) }
        // how far its vertices are from the middle of those next to them
        fun bumps(x: HalfEdgeMesh) = x.vertexList.sumOf { v -> x.outgoing(v).let { o -> (o.fold(Vector3.ZERO) { m, h -> m + x.position(x.target(h)) } / o.size.toDouble() - x.position(v)).length } }
        val more = rough.copy().also { it.smooth(1, -0.5) }
        val less = rough.copy().also { it.smooth(10, 0.5, -0.53) }
        assertTrue("${bumps(less)} < ${bumps(rough)} < ${bumps(more)}", bumps(less) < bumps(rough) * 0.75 && bumps(more) > bumps(rough) * 1.2)
    }

    @Test
    fun `simplified, a ball stays a ball of fewer triangles, a flat sheet keeps its outline, and a cube its corners`() {
        val m = ball(4)
        assertEquals(3072, m.faceList.size)
        m.simplify(200)
        assertNull(m.check())
        assertEquals(200, m.faceList.size)
        assertTrue(m.edgeList.none { m.isBoundary(it) } && m.faceList.all { m.faceEdges(it).size == 3 && m.faceNormal(it).dot(m.faceMiddle(it)) > 0.0 })
        assertTrue("near the ball: ${m.vertexList.minOf { m.position(it).length }} to ${m.vertexList.maxOf { m.position(it).length }}", m.vertexList.all { abs(m.position(it).length - 1.0) < 0.05 })
        assertEquals(4.0 / 3.0 * kotlin.math.PI, m.volume(), 0.2)
        val s = sheet(8)
        s.simplify(8)
        assertNull(s.check())
        assertTrue("${s.faceList.size} triangles", s.faceList.size <= 8)
        assertEquals("all of it still", 64.0, area(s), 1e-6)
        assertTrue(s.faceList.all { s.faceNormal(it).y > 0.0 })
        // flat sides cost nothing: a cube of many faces comes back to twelve triangles on its eight corners
        val c = cube().also { it.subdivide(false); it.subdivide(false) }
        c.simplify(12)
        assertNull(c.check())
        assertEquals(Triple(8, 18, 12), counts(c))
        assertEquals(8.0, c.volume(), 1e-6)
    }

    @Test
    fun `faces cut out of a face leave it with holes, and what is cut out can be raised`() {
        val c = cube()
        val top = c.faceList.first { c.faceNormal(it).normalized.y > 0.9 }
        // a square of a half, going round as the top does, seen from above
        fun square(x: Double, z: Double, r: Double) = listOf(Vector3(x - r, 1.0, z - r), Vector3(x - r, 1.0, z + r), Vector3(x + r, 1.0, z + r), Vector3(x + r, 1.0, z - r))
        val turned = c.faceNormal(top).y * square(0.0, 0.0, 1.0).let { q -> (q[1] - q[0]).cross(q[2] - q[1]).y } < 0.0
        fun outline(x: Double, z: Double, r: Double) = square(x, z, r).let { if (turned) it.reversed() else it }
        val one = c.cutFace(top, outline(-0.5, -0.5, 0.25))
        assertNull(c.check())
        assertEquals(Triple(12, 17, 7), counts(c))
        assertEquals(0.25, c.faceNormal(one).y / 2.0, 1e-6)
        assertEquals("the top less it", 3.75, c.faceNormal(top).y / 2.0, 1e-6)
        assertEquals(2, c.faceEdges(top).count { c.isBridge(it) })
        // another, and a third between them, each joined to what sees it
        val two = c.cutFace(top, outline(0.5, 0.5, 0.25))
        val three = c.cutFace(top, outline(0.0, 0.0, 0.1))
        assertNull(c.check())
        assertEquals(6, c.faceEdges(top).count { c.isBridge(it) })
        assertEquals(4.0 - 0.25 - 0.25 - 0.04, c.faceNormal(top).y / 2.0, 1e-6)
        assertEquals(8.0, c.volume(), 1e-6)
        c.extrude(listOf(one), 0.5); c.extrude(listOf(two), 1.0); c.extrude(listOf(three), -0.5)
        assertNull(c.check())
        assertTrue(c.edgeList.none { c.isBoundary(it) })
        assertEquals("a block on it, a taller one, and a well in it", 8.0 + 0.125 + 0.25 - 0.02, c.volume(), 1e-6)
    }

    @Test
    fun `the edges of a cube bevelled leave a face for each edge and each corner, some of them only those, and by nothing the cube`() {
        val c = cube()
        val (along, at) = c.bevelEdges(0.2)
        assertNull(c.check())
        assertEquals(Triple(24, 48, 26), counts(c))
        assertEquals(12, along.size); assertEquals(8, at.size)
        assertTrue(along.all { c.faceEdges(it).size == 4 } && at.all { c.faceEdges(it).size == 3 })
        assertTrue(c.edgeList.none { c.isBoundary(it) } && c.faceList.all { c.faceNormal(it).dot(c.faceMiddle(it)) > 0.0 })
        // twelve wedges of 0.2 by 0.2 along edges of 2 off, less what they share at the corners
        val volume = c.volume()
        assertTrue("closes in $volume", volume > 8.0 - 12 * 0.04 && volume < 8.0 - 12 * 0.04 * 0.8)

        val nothing = cube().also { it.bevelEdges(0.0) }
        assertNull(nothing.check())
        assertEquals(Triple(8, 12, 6), counts(nothing))
        assertEquals(8.0, nothing.volume(), 1e-6)

        val k = cube()
        val top = k.edgeList.filter { k.position(k.origin[it]).y > 0.0 && k.position(k.target(it)).y > 0.0 }
        assertEquals(4, top.size)
        val (strips, corners) = k.bevelEdges(0.25, top)
        assertNull(k.check())
        assertEquals(4, strips.size)
        assertTrue(k.edgeList.none { k.isBoundary(it) })
        assertTrue("its foot as it was", k.vertexList.count { k.position(it).y == -1.0 } == 4)
        val less = k.volume()
        assertTrue("closes in $less, with ${corners.size} faces at corners", less < 8.0 && less > 7.5)
        val single = cube()
        single.bevelEdges(0.25, listOf(single.edgeList[0]))
        assertNull(single.check())
        assertTrue(single.edgeList.none { single.isBoundary(it) })
        assertEquals("a wedge off along one edge", 8.0 - 0.25 * 0.25 / 2.0 * 2.0, single.volume(), 1e-6)
    }

    @Test
    fun `two faces bridged are a tunnel through a cube, or a bar between two`() {
        val c = cube()
        val top = c.faceList.first { c.faceNormal(it).normalized.y > 0.9 }; val foot = c.faceList.first { c.faceNormal(it).normalized.y < -0.9 }
        c.inset(listOf(top, foot), 0.5)
        val tube = c.bridgeFaces(top, foot)
        assertNull(c.check())
        assertEquals(4, tube.size)
        assertTrue(c.edgeList.none { c.isBoundary(it) })
        assertEquals("a handle: vertices less edges plus faces is nothing", 0, c.vertexList.size - c.edgeList.size + c.faceList.size)
        assertTrue("its walls straight, facing into it", tube.all { c.faceEdges(it).size == 4 && abs(c.faceNormal(it).y) < 1e-9 && c.faceNormal(it).dot(c.faceMiddle(it)) < 0.0 })
        assertEquals("the cube less a hole of 1 by 1", 8.0 - 2.0, c.volume(), 1e-6)

        // two cubes side by side in one mesh, and a bar from the one to the other
        val one = cube()
        val places = one.vertexList.map { one.position(it) }
        val quads = one.faceList.map { one.faceVertices(it).toIntArray() }
        val two = HalfEdgeMesh.of(places.map { it - Vector3(2.0, 0.0, 0.0) } + places.map { it + Vector3(2.0, 0.0, 0.0) }, quads + quads.map { q -> IntArray(4) { q[it] + 8 } })
        assertEquals(4, two.vertexList.size - two.edgeList.size + two.faceList.size)
        val right = two.faceList.first { two.faceNormal(it).normalized.x > 0.9 && two.faceMiddle(it).x < 0.0 }
        val left = two.faceList.first { two.faceNormal(it).normalized.x < -0.9 && two.faceMiddle(it).x > 0.0 }
        two.inset(listOf(right, left), 0.5)
        val bar = two.bridgeFaces(right, left)
        assertNull(two.check())
        assertEquals("one thing now", 2, two.vertexList.size - two.edgeList.size + two.faceList.size)
        assertTrue(bar.all { two.faceNormal(it).dot(two.faceMiddle(it)) > 0.0 })
        assertEquals(16.0 + 2.0, two.volume(), 1e-6)
    }

    @Test
    fun `edge loops go end to end and edge rings side by side, and a loop cut goes across a ring`() {
        val c = cube()
        val h = c.edgeList.first { c.position(c.origin[it]).y != c.position(c.target(it)).y }
        val ring = c.edgeRing(h)
        assertEquals("the four upright edges", 4, ring.size)
        assertTrue(ring.all { c.position(c.origin[it]).y == c.position(c.origin[h]).y && c.position(c.target(it)).y == c.position(c.target(h)).y })
        assertEquals(4, c.faceLoop(h).size)
        assertTrue("the sides", c.faceLoop(h).all { abs(c.faceNormal(it).y) < 1e-9 })
        assertEquals("at a corner of three edges a loop ends", 1, c.edgeLoop(h).size)
        val cut = c.loopCut(h, 0.25)
        assertNull(c.check())
        assertEquals(Triple(12, 20, 10), counts(c))
        assertTrue(c.faceList.all { c.faceEdges(it).size == 4 })
        assertEquals(4, cut.size)
        val level = c.position(c.origin[h]).y
        assertTrue("a quarter of the way along, end to end", cut.indices.all { c.target(cut[it]) == c.origin[cut[(it + 1) % 4]] } && cut.all { abs(abs(c.position(c.origin[it]).y) - 0.5) < 1e-6 } && level != 0.0)
        assertEquals("the cut is an edge loop", cut.map { it and 1.inv() }.toSet(), c.edgeLoop(cut[0]).map { it and 1.inv() }.toSet())
        assertEquals(8.0, c.volume(), 1e-6)

        // on a cube of four faces a side a loop goes all round, through the middles of four sides
        val s = cube().also { it.subdivide(false) }
        val middle = s.vertexList.first { s.position(it) == Vector3(0.0, 1.0, 0.0) }
        val round = s.edgeLoop(s.outgoing(middle)[0])
        assertEquals(8, round.size)
        assertTrue(round.indices.all { s.target(round[it]) == s.origin[round[(it + 1) % 8]] })
        assertEquals(8, s.edgeRing(s.outgoing(middle)[0]).size)

        // on an open sheet they end at the rim
        val sheet = sheet(3)
        val inner = sheet.edgeList.first { !sheet.isBoundary(it) && sheet.position(sheet.origin[it]).x != sheet.position(sheet.target(it)).x }
        assertEquals(3, sheet.edgeLoop(inner).size)
        assertEquals(4, sheet.edgeRing(inner).size)
        assertEquals(3, sheet.faceLoop(inner).size)
        val across = sheet.loopCut(inner)
        assertNull(sheet.check())
        assertEquals(3, across.size)
        assertEquals(Triple(16 + 4, 24 + 4 + 3, 9 + 3), counts(sheet))
        assertEquals(9.0, area(sheet), 1e-6)
    }

    @Test
    fun `a knife cuts the faces under its line, turns and ends within a face, and an outline cut can be raised`() {
        // the sheet faces up; the knife is held from above
        val down = Vector3(0.0, -1.0, 0.0)
        val across = sheet(3)
        val cut = across.knife(listOf(Vector3(-1.0, 1.0, 0.25), Vector3(4.0, 1.0, 1.9)), down)
        assertNull(across.check())
        assertTrue("an edge across each face it goes over: ${cut.size}", cut.size in 4..5)
        assertEquals(9 + cut.size, across.faceList.size)
        assertEquals(9.0, area(across), 1e-6)
        assertEquals(9.0, area(across.toMeshData()), 1e-6)

        // into a face and no further: an edge in to where it ends, the face still one
        val one = sheet(1)
        one.knife(listOf(Vector3(-0.5, 1.0, 0.5), Vector3(0.5, 1.0, 0.5)), down)
        assertNull(one.check())
        assertEquals(Triple(6, 6, 1), counts(one))
        assertEquals(1.0, area(one.toMeshData()), 1e-6)
        // and on from there, turned, out of it: now it is two
        one.knife(listOf(Vector3(0.5, 1.0, 0.5), Vector3(0.75, 1.0, 1.5)), down)
        assertNull(one.check())
        assertEquals(Triple(7, 8, 2), counts(one))
        assertEquals(1.0, area(one), 1e-6)
        assertEquals(1.0, area(one.toMeshData()), 1e-6)

        // an outline all round, over many faces, and what is within it raised
        val s = sheet(3)
        val outline = listOf(Vector3(1.5, 1.0, 0.3), Vector3(2.7, 1.0, 1.5), Vector3(1.5, 1.0, 2.7), Vector3(0.3, 1.0, 1.5))
        s.knife(outline + outline[0], down)
        assertNull(s.check())
        assertEquals(9.0, area(s), 1e-6)
        val within = s.faceList.filter { f -> s.faceVertices(f).all { v -> s.position(v).let { abs(it.x - 1.5) + abs(it.z - 1.5) < 1.2 + 1e-5 } } }
        assertEquals("the diamond", 2.0 * 1.2 * 1.2, within.sumOf { s.faceNormal(it).y / 2.0 }, 1e-5)
        s.extrude(within, 0.5)
        assertNull(s.check())
        assertEquals(2.0 * 1.2 * 1.2, s.faceList.filter { s.faceMiddle(it).y > 0.4 }.sumOf { s.faceNormal(it).y / 2.0 }, 1e-5)
        // only the faces that face the knife
        val c = cube()
        c.knife(listOf(Vector3(-2.0, 2.0, 0.3), Vector3(2.0, 2.0, 0.5)), down)
        assertNull(c.check())
        assertEquals("its top in two", Triple(10, 15, 7), counts(c))
    }

    @Test
    fun `an edge loop slides along the edges off it, either way`() {
        val c = cube()
        val h = c.edgeList.first { c.position(c.origin[it]).y != c.position(c.target(it)).y }
        val loop = c.loopCut(h)
        assertTrue(loop.all { c.position(c.origin[it]).y == 0.0 })
        val before = loop.map { c.origin[it] }
        c.slide(loop, 0.5)
        val up = c.position(before[0]).y
        assertTrue("all half way to one side: $up", abs(abs(up) - 0.5) < 1e-6 && before.all { c.position(it).y == up })
        c.slide(loop, -0.5)
        assertTrue("and half of the way back past the middle", before.all { abs(c.position(it).y - (up - 0.5 * (up + (if (up > 0) 1.0 else -1.0)))) < 1e-6 })
        assertNull(c.check())
        assertEquals(8.0, c.volume(), 1e-6)
        // a loop that ends: on a sheet, its ends on the rim slide along the rim
        val s = sheet(2)
        val inner = s.edgeLoop(s.edgeList.first { !s.isBoundary(it) })
        assertEquals(2, inner.size)
        s.slide(inner, 0.25)
        assertNull(s.check())
        assertEquals(4.0, area(s), 1e-6)
        assertEquals("three vertices moved a quarter", 3, s.vertexList.count { v -> s.position(v).let { p -> listOf(p.x, p.z).any { abs(it - 0.75) < 1e-6 || abs(it - 1.25) < 1e-6 } } })
    }

    @Test
    fun `edges and vertices dissolved leave the faces about them one, and vertices merged are one`() {
        // a cube of four faces a side: the four edges at the middle of its top, or that middle itself
        fun top(m: HalfEdgeMesh) = m.vertexList.first { m.position(it) == Vector3(0.0, 1.0, 0.0) }
        val e = cube().also { it.subdivide(false) }
        val made = e.dissolveEdges(e.outgoing(top(e)))
        assertNull(e.check())
        assertEquals("the middle and its four edges gone, three faces less", Triple(25, 44, 21), counts(e))
        assertEquals(8, e.faceEdges(made.single()).size)
        assertEquals(8.0, e.volume(), 1e-6)
        val v = cube().also { it.subdivide(false) }
        val face = v.dissolveVertices(listOf(top(v))).single()
        assertNull(v.check())
        assertEquals(Triple(25, 44, 21), counts(v))
        assertEquals(4.0, v.faceNormal(face).y / 2.0, 1e-6)

        // on a sheet an edge in from the rim: the two faces one, and the vertex it left on the rim with two edges gone
        val s = sheet(2)
        val inner = s.edgeList.first { !s.isBoundary(it) }
        s.dissolveEdges(listOf(inner))
        assertNull(s.check())
        assertEquals(Triple(8, 10, 3), counts(s))
        assertEquals(4.0, area(s), 1e-6)
        assertEquals(4.0, area(s.toMeshData()), 1e-6)

        // two vertices of a cube along an edge, and two across a face from each other
        val along = cube()
        val h = along.edgeList[0]
        val kept = along.mergeVertices(listOf(along.origin[h], along.target(h)))
        assertNull(along.check())
        assertEquals(Triple(7, 11, 6), counts(along))
        assertEquals("at the middle of the edge", 1, listOf(along.position(kept).x, along.position(kept).y, along.position(kept).z).count { it == 0.0 })
        val across = cube()
        val f = across.faceList[0]
        val corners = across.faceVertices(f)
        across.mergeVertices(listOf(corners[0], corners[2]), across.position(corners[0]))
        assertNull(across.check())
        assertEquals("the face between them gone", Triple(7, 10, 5), counts(across))
        assertTrue(across.edgeList.none { across.isBoundary(it) })

        // by distance: a ball of small triangles to one of fewer
        val b = ball(3)
        val before = b.vertexList.size
        val gone = b.mergeByDistance(0.3)
        assertNull(b.check())
        assertEquals(before - gone, b.vertexList.size)
        assertTrue("fewer: $before to ${b.vertexList.size}", b.vertexList.size < before / 2 && b.edgeList.none { b.isBoundary(it) })
        assertTrue("none shorter left that could go", b.edgeList.all { (b.position(b.origin[it]) - b.position(b.target(it))).length >= 0.3 || !b.canCollapse(it) })
        assertTrue(b.volume() > 3.0)
    }


    @Test
    fun `two cubes that go through each other as one, the one less the other, and what is in both`() {
        // a cube of 2 and one of 2 turned a little, its middle at a corner region of the first
        val a = cube()
        val b = cube()
        val turn = org.openrndr.math.transforms.buildTransform { translate(0.9, 0.7, 0.8); rotate(Vector3(0.3, 1.0, 0.2).normalized, 25.0) }
        for (v in b.vertexList) b.position(v, (turn * b.position(v).xyz1).xyz)
        val both = a.intersect(b)
        val either = a.union(b)
        val less = a.subtract(b)
        for (m in listOf(both, either, less)) {
            assertNull(m.check())
            assertTrue("closed", m.edgeList.none { m.isBoundary(it) })
            assertEquals("one closed surface with no handles", 2, m.vertexList.size - m.edgeList.size + m.faceList.size)
        }
        val shared = both.volume()
        assertTrue("some of each: $shared", shared > 0.3 && shared < 7.0)
        assertEquals("either is both less what they share", 16.0 - shared, either.volume(), 1e-3)
        assertEquals(8.0 - shared, less.volume(), 1e-3)
        assertEquals("the cubes stay", Triple(8, 12, 6), counts(a))
        // a small cube through the middle of a side of a large one: cut out of that side, touching none of its edges
        val small = cube()
        for (v in small.vertexList) small.position(v, small.position(v) * 0.3 + Vector3(0.05, 1.0, 0.1))
        val bump = a.union(small)
        assertNull(bump.check())
        assertTrue(bump.edgeList.none { bump.isBoundary(it) })
        assertEquals(8.0 + 0.6 * 0.6 * 0.3, bump.volume(), 1e-4)
        val dent = a.subtract(small)
        assertNull(dent.check())
        assertEquals(8.0 - 0.6 * 0.6 * 0.3, dent.volume(), 1e-4)
        assertEquals(2, dent.vertexList.size - dent.edgeList.size + dent.faceList.size)
        // a bar all the way through: a tunnel
        val bar = cube()
        for (v in bar.vertexList) bar.position(v, bar.position(v) * Vector3(0.3, 2.0, 0.3) + Vector3(0.1, 0.0, 0.05))
        val tunnel = a.subtract(bar)
        assertNull(tunnel.check())
        assertTrue(tunnel.edgeList.none { tunnel.isBoundary(it) })
        assertEquals("a handle", 0, tunnel.vertexList.size - tunnel.edgeList.size + tunnel.faceList.size)
        assertEquals(8.0 - 0.6 * 0.6 * 2.0, tunnel.volume(), 1e-4)
    }

    @Test
    fun `a mesh and its mirror image are one, joined where it is in the mirror, and symmetrized it is the same on both sides`() {
        val plane = Vector3.ZERO; val along = Vector3.UNIT_X
        // a cube of 2 well to one side: two cubes
        val off = cube().also { c -> for (v in c.vertexList) c.position(v, c.position(v) + Vector3(3.0, 0.0, 0.0)) }
        val two = off.mirrored(plane, along)
        assertNull(two.check())
        assertEquals(Triple(16, 24, 12), counts(two))
        assertEquals("both facing out", 16.0, two.volume(), 1e-6)
        // with a side in the mirror: one box of twice the length, the side between gone
        val touching = cube().also { c -> for (v in c.vertexList) c.position(v, c.position(v) + Vector3(1.0, 0.0, 0.0)) }
        val box = touching.mirrored(plane, along)
        assertNull(box.check())
        assertEquals(Triple(12, 20, 10), counts(box))
        assertTrue(box.edgeList.none { box.isBoundary(it) })
        assertEquals(16.0, box.volume(), 1e-6)
        // an open half with its rim in the mirror is closed by its image
        val half = cube().also { it.slice(plane, along, cap = false) }
        assertTrue(half.edgeList.any { half.isBoundary(it) })
        val whole = half.mirrored(plane, along)
        assertNull(whole.check())
        assertTrue(whole.edgeList.none { whole.isBoundary(it) })
        assertEquals(8.0, whole.volume(), 1e-6)

        // a cube a little to one side, turned: symmetrized either way it is closed and the same on both sides
        val c = cube()
        val turn = org.openrndr.math.transforms.buildTransform { translate(0.4, 0.1, 0.0); rotate(Vector3(0.2, 1.0, 0.4).normalized, 30.0) }
        for (v in c.vertexList) c.position(v, (turn * c.position(v).xyz1).xyz)
        val kept = c.copy().also { it.slice(plane, along) }
        for ((way, part) in listOf(along to kept.volume(), -along to 8.0 - kept.volume())) {
            val s = c.symmetrized(plane, way)
            assertNull(s.check())
            assertTrue(s.edgeList.none { s.isBoundary(it) })
            assertEquals("twice what is on that side", 2.0 * part, s.volume(), 1e-5)
            val places = s.vertexList.map { s.position(it) }
            assertTrue("each vertex has its image", places.all { p -> places.any { (it - Vector3(-p.x, p.y, p.z)).length < 1e-5 } })
            assertEquals("as many faces of the one as of its image", 0, s.faceList.size % 2)
        }
        assertEquals("the cube stays", Triple(8, 12, 6), counts(c))
    }

    @Test
    fun `a surface offset evenly keeps its faces that far out, and an open box made solid evenly has walls that thick`() {
        val c = cube()
        c.offset(0.5)
        assertNull(c.check())
        assertEquals("a cube of 3", 27.0, c.volume(), 1e-6)
        val plain = cube().also { it.offset(0.5, even = false) }
        val side = 2.0 + 2.0 * 0.5 / kotlin.math.sqrt(3.0)
        assertEquals("its corners half a meter out along the diagonals only", side * side * side, plain.volume(), 1e-4)
        val inward = cube().also { it.offset(-0.25) }
        assertEquals(1.5 * 1.5 * 1.5, inward.volume(), 1e-6)
        // with more faces a side: the vertices within a side and along an edge go as their faces do
        val many = cube().also { it.subdivide(false); it.offset(0.5) }
        assertEquals(27.0, many.volume(), 1e-6)
        // a ball stays a ball, about that much larger
        val b = ball(3).also { it.offset(0.2) }
        assertTrue(b.vertexList.all { abs(b.position(it).length - 1.2) < 0.02 })

        // a box of 2 without its top, a quarter thick
        val open = cube()
        open.deleteFace(open.faceList.first { open.faceNormal(it).normalized.y > 0.9 })
        val even = open.solidified(0.25, even = true)
        assertNull(even.check())
        assertTrue(even.edgeList.none { even.isBoundary(it) })
        assertEquals("the box less the room in it of 1.5 by 1.5 by 1.75", 8.0 - 1.5 * 1.5 * 1.75, even.volume(), 1e-6)
        val thin = open.solidified(0.25)
        assertNull(thin.check())
        assertTrue("less of it where its back is only as far behind its corners: ${thin.volume()}", thin.volume() < 8.0 - 1.5 * 1.5 * 1.75 - 0.3)
        assertEquals("as many faces either way: five and their backs and four along the rim", 14, even.faceList.size)
        assertEquals(14, thin.faceList.size)
    }

    @Test
    fun `a line spun about an axis is a surface round it, with a rise a screw, and faces spun are walled in`() {
        val axis = Vector3.UNIT_Y
        // a line of 1 beside the axis: a tube open at both ends
        val tube = HalfEdgeMesh.spun(listOf(Vector3(1.0, 0.0, 0.0), Vector3(1.0, 1.0, 0.0)), Vector3.ZERO, axis, steps = 16)
        assertNull(tube.check())
        assertEquals(Triple(32, 48, 16), counts(tube))
        assertEquals(2, rims(tube))
        assertTrue("facing away from the axis", tube.faceList.all { f -> tube.faceNormal(f).dot(tube.faceMiddle(f).let { Vector3(it.x, 0.0, it.z) }) > 0.0 })
        // from the axis out, up and back to it: closed, a drum, with triangles about the axis
        val drum = HalfEdgeMesh.spun(listOf(Vector3.ZERO, Vector3(1.0, 0.0, 0.0), Vector3(1.0, 1.0, 0.0), Vector3(0.0, 1.0, 0.0)), Vector3.ZERO, axis, steps = 16)
        assertNull(drum.check())
        assertTrue(drum.edgeList.none { drum.isBoundary(it) })
        assertEquals(Triple(34, 80, 48), counts(drum))
        assertEquals("a polygon of 16 sides, 1 high", 0.5 * 16 * kotlin.math.sin(2 * kotlin.math.PI / 16), drum.volume(), 1e-6)
        // part of the way round: open along its two ends
        val part = HalfEdgeMesh.spun(listOf(Vector3(1.0, 0.0, 0.0), Vector3(1.0, 1.0, 0.0)), Vector3.ZERO, axis, degrees = 90.0, steps = 4)
        assertNull(part.check())
        assertEquals(Triple(10, 13, 4), counts(part))
        assertEquals(1, rims(part))

        // a square round its outline, twice round and up: a coil, open at its ends, closed by a face on each
        val square = listOf(Vector3(1.0, 0.0, 0.0), Vector3(1.2, 0.0, 0.0), Vector3(1.2, 0.2, 0.0), Vector3(1.0, 0.2, 0.0))
        val coil = HalfEdgeMesh.spun(square, Vector3.ZERO, axis, degrees = 720.0, steps = 32, rise = 1.0, closed = true)
        assertNull(coil.check())
        assertEquals(32 * 4, coil.faceList.size)
        assertEquals(2, rims(coil))
        for (h in (0 until coil.halfEdges).filter { coil.face[it] < 0 }) if (coil.face[h] < 0) coil.fillHole(h)
        assertNull(coil.check())
        assertTrue(coil.edgeList.none { coil.isBoundary(it) })
        // about its section of 0.04 times the way its middle goes: twice round at 1.1, less for being of straight stretches
        val swept = coil.volume()
        assertTrue("closes in $swept", swept > 0.04 * 2 * 2 * kotlin.math.PI * 1.1 * 0.97 && swept < 0.04 * 2 * 2 * kotlin.math.PI * 1.1 * 1.02)

        // a side of a cube spun a quarter turn about a line beside it, away from the cube: to the right seen from above, so by less than nothing
        val c = cube()
        val side = c.faceList.first { c.faceNormal(it).normalized.x > 0.9 }
        val walls = c.spin(listOf(side), Vector3(1.0, 0.0, 3.0), Vector3.UNIT_Y, -90.0, 6)
        assertNull(c.check())
        assertEquals(24, walls.size)
        assertTrue(c.edgeList.none { c.isBoundary(it) })
        assertEquals("the side faces the other way now", 1.0, abs(c.faceNormal(side).normalized.z), 1e-6)
        // what it went through: its 4 times a quarter of the way round at 3, as six straight stretches
        val through = c.volume() - 8.0
        assertTrue("went through $through", through > 4.0 * kotlin.math.PI / 2 * 3.0 * 0.97 && through < 4.0 * kotlin.math.PI / 2 * 3.0 * 1.01)
    }

    @Test
    fun `a bar twisted keeps its volume and turns its end, bent it goes round an arc, tapered it narrows`() {
        // a bar of 1 by 4 by 1, upright from the origin, cut across into eight along its length
        fun bar(): HalfEdgeMesh {
            val m = cube()
            val upright = m.edgeList.first { e -> m.position(m.target(e)).y > m.position(m.origin[e]).y }
            for (k in 1..7) m.loopCut(upright, 1.0 / (9 - k))
            for (v in m.vertexList) m.position(v, m.position(v).let { Vector3(it.x * 0.5, (it.y + 1.0) * 2.0, it.z * 0.5) })
            return m
        }
        val straight = bar()
        assertNull(straight.check())
        assertEquals(4.0, straight.volume(), 1e-6)
        val levels = straight.vertexList.map { straight.position(it).y }.distinct().size
        assertEquals("cut along its length", 9, levels)

        val twisted = bar().also { it.twist(Vector3.ZERO, Vector3.UNIT_Y, 90.0, 0.0, 4.0) }
        assertNull(twisted.check())
        val top = twisted.vertexList.filter { abs(twisted.position(it).y - 4.0) < 1e-6 }.map { twisted.position(it) }
        assertEquals(4, top.size)
        assertTrue("its end a quarter turn round: still a square of 1 on the axes", top.all { abs(abs(it.x) - 0.5) < 1e-6 && abs(abs(it.z) - 0.5) < 1e-6 })
        val middle = twisted.vertexList.map { twisted.position(it) }.filter { abs(it.y - 2.0) < 1e-6 }
        assertTrue("half way an eighth: its four corners on the axes", middle.size == 4 && middle.all { kotlin.math.min(abs(it.x), abs(it.z)) < 1e-6 })
        assertTrue("its foot as it was", twisted.vertexList.filter { twisted.position(it).y == 0.0 }.all { v -> abs(abs(twisted.position(v).x) - 0.5) < 1e-9 })

        val bent = bar().also { it.bend(Vector3.ZERO, Vector3.UNIT_Y, Vector3.UNIT_X, 90.0, 0.0, 4.0) }
        assertNull(bent.check())
        // its end faces along x now, its middle where a quarter of a circle of 4 long ends: 8 / pi from where its middle is
        val radius = 8.0 / kotlin.math.PI
        val end = bent.vertexList.map { bent.position(it) }.filter { abs(it.x - radius) < 1e-5 }
        assertEquals("the four corners of its end, in one plane across x", 4, end.size)
        assertEquals(radius, end.map { it.y }.average(), 1e-5)
        assertTrue("the same from its side", bent.vertexList.all { abs(abs(bent.position(it).z) - 0.5) < 1e-9 })
        val swept = bent.volume()
        assertTrue("about the volume it had: $swept", swept > 3.9 && swept < 4.01)
        // beyond the stretch it goes on straight
        val elbow = bar().also { it.bend(Vector3.ZERO, Vector3.UNIT_Y, Vector3.UNIT_X, 90.0, 1.0, 2.0) }
        assertNull(elbow.check())
        assertEquals("two more along x from the end of the arc", 2.0 / kotlin.math.PI + 2.0 + 0.0, elbow.vertexList.maxOf { elbow.position(it).x }, 1e-5)

        val tapered = bar().also { it.taper(Vector3.ZERO, Vector3.UNIT_Y, 0.5, 0.0, 4.0) }
        assertNull(tapered.check())
        assertTrue(tapered.vertexList.filter { abs(tapered.position(it).y - 4.0) < 1e-6 }.all { v -> abs(abs(tapered.position(v).x) - 0.25) < 1e-6 })
        assertEquals("a pyramid cut off: 4 / 3 times (1 + 0.5 + 0.25)", 4.0 / 3.0 * 1.75, tapered.volume(), 1e-5)
    }

    @Test
    fun `a lattice leaves what is in it where it is until its points move, and then takes it along`() {
        val c = cube().also { it.subdivide(false) }
        val before = c.vertexList.map { c.position(it) }
        val lattice = Lattice(Vector3(-1.0, -1.0, -1.0), Vector3(1.0, 1.0, 1.0), 3, 4, 2)
        lattice.deform(c)
        assertTrue("nothing moved", c.vertexList.withIndex().all { (i, v) -> (c.position(v) - before[i]).length < 1e-6 })
        assertEquals(Vector3(0.0, -1.0 + 2.0 / 3.0, 1.0), lattice.rest(1, 1, 1))
        // all its points moved alike: all of it moved so
        for (k in 0 until 2) for (j in 0 until 4) for (i in 0 until 3) lattice.point(i, j, k, lattice.point(i, j, k) + Vector3(0.5, 0.25, 0.0))
        lattice.deform(c)
        assertTrue(c.vertexList.withIndex().all { (i, v) -> (c.position(v) - before[i] - Vector3(0.5, 0.25, 0.0)).length < 1e-6 })
        assertNull(c.check())

        // of two points each way, one corner moved: the vertex there goes all the way, the middle of the cube an eighth, the far corner not at all
        val one = Lattice(Vector3(-1.0, -1.0, -1.0), Vector3(1.0, 1.0, 1.0))
        one.point(1, 1, 1, Vector3(2.0, 2.0, 2.0))
        assertEquals(Vector3(2.0, 2.0, 2.0), one.deform(Vector3(1.0, 1.0, 1.0)))
        assertEquals(Vector3(0.125, 0.125, 0.125), one.deform(Vector3.ZERO))
        assertEquals(Vector3(-1.0, -1.0, -1.0), one.deform(Vector3(-1.0, -1.0, -1.0)))
        assertEquals("outside it nothing moves", Vector3(1.5, 0.0, 0.0), one.deform(Vector3(1.5, 0.0, 0.0)))
        // the top of a lattice twice as wide: a cube in it wider towards its top, by how far up
        val wide = Lattice(Vector3(-1.0, -1.0, -1.0), Vector3(1.0, 1.0, 1.0), 2, 3, 2)
        for (k in 0 until 2) for (i in 0 until 2) wide.point(i, 2, k, wide.point(i, 2, k) * Vector3(2.0, 1.0, 2.0))
        val k = cube().also { wide.deform(it) }
        assertTrue(k.vertexList.all { v -> k.position(v).let { p -> if (p.y > 0.0) abs(abs(p.x) - 2.0) < 1e-6 else abs(abs(p.x) - 1.0) < 1e-6 } })
        assertTrue("more room in it", k.volume() > 8.0)
    }
}
