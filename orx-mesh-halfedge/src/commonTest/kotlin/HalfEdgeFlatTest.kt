package org.openrndr.extra.mesh.halfedge

import kotlin.test.Test
import org.openrndr.color.ColorRGBa
import org.openrndr.color.Linearity
import org.openrndr.math.Vector2
import org.openrndr.math.Vector3
import org.openrndr.shape.Circle
import org.openrndr.shape.Rectangle
import org.openrndr.shape.Shape
import org.openrndr.shape.ShapeContour
import kotlin.math.PI
import kotlin.math.abs

class HalfEdgeFlatTest {
    // a sheet of n by n squares of 1, from [at]
    private fun sheet(n: Int, at: Vector2 = Vector2.ZERO): HalfEdgeMesh {
        val points = (0..n).flatMap { j -> (0..n).map { i -> at + Vector2(i.toDouble(), j.toDouble()) } }
        return HalfEdgeMesh.ofFlat(points, (0 until n).flatMap { j -> (0 until n).map { i -> (j * (n + 1) + i).let { a -> intArrayOf(a, a + 1, a + n + 2, a + n + 1) } } })
    }
    private fun area(m: HalfEdgeMesh) = m.faceList.sumOf { m.flatArea(it) }
    private fun rims(m: HalfEdgeMesh) = m.rims().size
    private val holed = Shape(listOf(Rectangle(0.0, 0.0, 40.0, 30.0).contour, Rectangle(10.0, 10.0, 10.0, 10.0).contour.reversed))

    @Test
    fun `a shape is a flat mesh of triangles with its holes, and a mesh gives its faces, its rims and its edges back as shapes`() {
        val mesh = HalfEdgeMesh.ofShape(holed)
        assertNull(mesh.check())
        assertEquals(1200.0 - 100.0, area(mesh), 1e-9)
        assertTrue("triangles, none turned over", mesh.faceList.all { mesh.sides(it) == 3 } && mesh.flippedFaces().isEmpty())
        assertEquals("the eight corners, and no more", 8, mesh.vertexList.size)
        assertEquals("about it and about its hole", 2, rims(mesh))
        assertTrue("flat", mesh.vertexList.all { mesh.position(it).z == 0.0 })
        assertTrue("the texture over all of it", mesh.faceList.all { f -> mesh.faceEdges(f).all { h -> (mesh.texCoord(h) - mesh.position2(mesh.origin[h]) / Vector2(40.0, 30.0)).length < 1e-6 } })
        val rim = mesh.rimShape()
        assertEquals(2, rim.contours.size)
        assertEquals("its rims are the shape", 1100.0, rim.contours.sumOf { c -> c.segments.sumOf { it.start.x * it.end.y - it.start.y * it.end.x } / 2.0 }, 1e-9)
        assertEquals(mesh.faceList.size, mesh.faceContours().size)
        assertEquals(mesh.edgeList.size, mesh.edgeSegments().size)
        assertTrue(mesh.faceContours().all { it.closed && it.segments.size == 3 })

        // finer, to a size: more triangles, alike, the area as it was
        val fine = HalfEdgeMesh.ofShape(holed, size = 3.0)
        assertNull(fine.check())
        assertEquals(1100.0, area(fine), 1e-6)
        assertTrue("${fine.faceList.size} triangles", fine.faceList.size > 150 && fine.flippedFaces().isEmpty())
        val lengths = fine.edgeList.map { (fine.position2(fine.origin[it]) - fine.position2(fine.target(it))).length }
        assertTrue("edges about 3 long: ${lengths.min()} to ${lengths.max()}", lengths.average() in 2.2..3.8 && lengths.max() < 6.5)
        assertEquals(2, rims(fine))

        // a polygon of slanted sides, each longer than the size: no points nearly in line along them for the triangulation
        val slanted = Shape(listOf(ShapeContour.fromPoints((0 until 12).map { i -> (2.0 * PI * i / 12).let { a -> Vector2(kotlin.math.cos(a), kotlin.math.sin(a)) * (40.0 + 6.0 * kotlin.math.cos(3.0 * a)) } }, closed = true)))
        val even = HalfEdgeMesh.ofShape(slanted, size = 4.0)
        assertNull(even.check())
        assertEquals(HalfEdgeMesh.ofShape(slanted).let { area(it) }, area(even), 1e-6)
        assertTrue("${even.faceList.size} triangles", even.faceList.size > 200 && even.flippedFaces().isEmpty())
        assertEquals(1, rims(even))

        // a round shape, its curve as straight pieces; and points within it
        val round = HalfEdgeMesh.ofShape(Circle(0.0, 0.0, 10.0).shape, tolerance = 0.05, points = listOf(Vector2(1.0, 2.0), Vector2(-3.0, 0.5), Vector2(50.0, 0.0)))
        assertEquals(PI * 100.0, area(round), 1.5)
        assertTrue("the two within it are vertices, the one outside is not", round.vertexList.count { round.position2(it) in listOf(Vector2(1.0, 2.0), Vector2(-3.0, 0.5)) } == 2 && round.vertexList.none { round.position2(it).x > 11.0 })

        val random = kotlin.random.Random(4)
        val scattered = (0 until 60).map { Vector2(random.nextDouble(), random.nextDouble()) }
        val delaunay = HalfEdgeMesh.ofPoints(scattered)
        assertNull(delaunay.check())
        val hull = delaunay.selectRim().size
        assertEquals("of Delaunay: twice the points less the hull and two", 2 * 60 - hull - 2, delaunay.faceList.size)
        assertEquals("nothing to make better", 0, delaunay.beautify())
    }

    @Test
    fun `a place in a flat mesh is a face and three weights, found by the index as by looking through all of it, and the same place in a copy that is bent`() {
        val mesh = HalfEdgeMesh.ofShape(holed, size = 4.0)
        val index = mesh.flatIndex()
        val bent = mesh.copy().also { m -> for (v in m.vertexList) m.position2(v, m.position2(v).let { Vector2(it.x + 0.1 * it.y, it.y * 1.5 + 2.0) }) }
        val random = kotlin.random.Random(9)
        var inside = 0
        repeat(500) {
            val p = Vector2(random.nextDouble() * 44.0 - 2.0, random.nextDouble() * 34.0 - 2.0)
            val place = index.placeOf(p)
            val slow = mesh.placeOf(p)
            val within = p.x in 0.0..40.0 && p.y in 0.0..30.0 && !(p.x in 10.0..20.0 && p.y in 10.0..20.0)
            assertEquals("$p", within, place != null)
            assertEquals(place?.face, slow?.face)
            if (place != null) {
                inside++
                assertEquals(1.0, place.weights.sum(), 1e-12)
                assertTrue((mesh.position2(place) - p).length < 1e-9)
                assertTrue("the texture is the place over all of it", (mesh.texCoord(place) - p / Vector2(40.0, 30.0)).length < 1e-5)
                assertTrue("and sheared as the mesh is", (bent.position2(place) - Vector2(p.x + 0.1 * p.y, p.y * 1.5 + 2.0)).length < 1e-9)
                assertEquals(place.face, index.faceAt(p))
            }
        }
        assertTrue(inside > 300)
        // a face of four sides, and one that bulges inwards
        val square = sheet(1)
        assertEquals(0, square.placeOf(Vector2(0.9, 0.2))?.face); assertEquals(0, square.placeOf(Vector2(0.2, 0.9))?.face); assertNull(square.placeOf(Vector2(1.2, 0.5)))
        // turned over where a vertex is moved across
        val two = HalfEdgeMesh.ofFlat(listOf(Vector2(0.0, 0.0), Vector2(1.0, 0.0), Vector2(1.0, 1.0), Vector2(0.0, 1.0)), listOf(intArrayOf(0, 1, 2), intArrayOf(0, 2, 3)))
        assertTrue(two.flippedFaces().isEmpty())
        two.position2(1, Vector2(0.0, 2.0))
        assertEquals(1, two.flippedFaces().size)
    }

    @Test
    fun `a flat mesh is cut along lines and clipped to shapes, its area as it was or as much as the shape covers`() {
        val mesh = sheet(4)
        val made = mesh.cut(listOf(Vector2(-1.0, 0.5), Vector2(2.5, 2.25), Vector2(5.0, 2.25)))
        assertNull(mesh.check())
        assertEquals(16.0, area(mesh), 1e-9)
        assertEquals("four of the squares are cut in two: the line goes through corners of the others", 20, mesh.faceList.size)
        assertTrue(mesh.flippedFaces().isEmpty())
        assertTrue("the edges made lie on the line", made.isNotEmpty() && made.all { h -> listOf(mesh.origin[h], mesh.target(h)).all { v -> mesh.position2(v).let { p -> if (p.x <= 2.5 + 1e-9) abs(p.y - (0.5 + (p.x + 1.0) * 0.5)) < 1e-9 else abs(p.y - 2.25) < 1e-9 } } })
        // it ends within a face
        val part = sheet(2)
        part.cut(listOf(Vector2(-0.5, 0.5), Vector2(0.5, 0.5)))
        assertNull(part.check()); assertEquals(4.0, area(part), 1e-9)

        val round = sheet(6)
        val circle = Circle(3.0, 3.0, 2.2).shape
        round.clip(circle, tolerance = 0.01)
        assertNull(round.check())
        assertEquals(PI * 2.2 * 2.2, area(round), 0.05)
        assertEquals(1, rims(round))
        assertTrue("within it: ${round.vertexList.maxOf { (round.position2(it) - Vector2(3.0, 3.0)).length }}", round.vertexList.all { (round.position2(it) - Vector2(3.0, 3.0)).length < 2.2 + 2e-3 })
        assertTrue("none turned over: ${round.flippedFaces().map { round.flatArea(it) to round.faceVertices(it).map { v -> round.position2(v) } }}", round.flippedFaces().isEmpty())
        val without = sheet(6).also { it.clip(circle, inside = false, tolerance = 0.01) }
        assertNull(without.check())
        assertEquals(36.0 - PI * 2.2 * 2.2, area(without), 0.05)
        assertEquals("a hole in it", 2, rims(without))
        // a star, which bulges inwards, out of triangles
        val star = Shape(listOf(ShapeContour.fromPoints((0 until 10).map { i -> (PI * i / 5.0).let { Vector2(20.0 + kotlin.math.cos(it) * (if (i % 2 == 0) 14.0 else 6.0), 15.0 + kotlin.math.sin(it) * (if (i % 2 == 0) 14.0 else 6.0)) } }, closed = true)))
        val triangles = HalfEdgeMesh.ofShape(Shape(listOf(Rectangle(0.0, 0.0, 40.0, 30.0).contour)), size = 3.0)
        triangles.clip(star)
        assertNull(triangles.check())
        assertEquals(HalfEdgeMesh.ofShape(star).let { area(it) }, area(triangles), 1e-6)
        assertTrue(triangles.flippedFaces().isEmpty())
    }

    @Test
    fun `two flat meshes laid over each other are one, what one has without the other, and what both have`() {
        val a = sheet(2); val b = sheet(2, Vector2(1.0, 1.0))
        val union = a.flatUnion(b)
        assertNull(union.check())
        assertEquals(7.0, area(union), 1e-9)
        assertEquals(1, union.islands().size); assertEquals(1, rims(union))
        assertEquals("the faces of the one, and those of the other outside it", 4, union.selectGroup(0).size); assertEquals(3.0, union.selectGroup(1).sumOf { union.flatArea(it) }, 1e-9)
        val less = a.flatSubtract(b)
        assertNull(less.check()); assertEquals(3.0, area(less), 1e-9); assertEquals(1, rims(less))
        val both = a.flatIntersect(b)
        assertNull(both.check()); assertEquals(1.0, area(both), 1e-9)
        // the colors and the layers go along
        val painted = sheet(2).also { m -> m.layer("x"); m.layer("mark", Elements.FACES); for (v in m.vertexList) { m.color(v, ColorRGBa(m.position2(v).x / 2.0, 0.0, 0.0, 1.0, Linearity.LINEAR)); m.layers.getValue("x")[v] = m.position2(v).x }; for (f in m.faceList) m.layers.getValue("mark")[f] = 1.0 }
        for (made in listOf(painted.flatUnion(b), painted.flatSubtract(b), painted.flatIntersect(b))) {
            assertTrue(made.colors != null)
            for (v in made.vertexList) if (made.position2(v).x <= 2.0 && made.position2(v).y <= 2.0) {
                assertEquals(made.position2(v).x / 2.0, made.color(v).r, 1e-9); assertEquals(made.position2(v).x, made.layers.getValue("x")[v], 1e-9)
            }
            for (f in made.faceList) assertEquals("of this or of the other", if (made.group(f) == 0) 1.0 else 0.0, made.layers.getValue("mark")[f], 0.0)
        }
        // edges that cross anywhere: squares over triangles, off the grid and turned
        val squares = sheet(5)
        val turned = HalfEdgeMesh.ofShape(Circle(3.1, 2.7, 2.05).shape, tolerance = 0.02, size = 0.6)
        for (v in turned.vertexList) turned.position2(v, turned.position2(v) + Vector2(0.013, -0.007))
        val round = area(turned)
        val joined = squares.flatUnion(turned)
        assertNull(joined.check())
        assertTrue(joined.flippedFaces().isEmpty())
        val within = squares.flatIntersect(turned); val outside = squares.flatSubtract(turned)
        assertNull(within.check()); assertNull(outside.check())
        assertEquals("what is in and what is out are all of it", 25.0, area(within) + area(outside), 1e-6)
        assertEquals("one with the other less what both have", 25.0 + round - area(within), area(joined), 1e-6)
        assertEquals(1, joined.islands().size)
        assertEquals("no gap where they meet", rims(squares.flatSubtract(turned)) - 0, rims(outside))
        assertEquals(1, rims(joined))
        // laid over only: the one cut along the other, all of it still there
        val over = sheet(5).also { it.overlay(turned) }
        assertNull(over.check()); assertEquals(25.0, area(over), 1e-9)
        val index = turned.flatIndex()
        assertEquals("its faces under the other are as much as the other", area(within), over.faceList.filter { f -> index.placeOf(over.faceVertices(f).fold(Vector2.ZERO) { s, v -> s + over.position2(v) } / over.sides(f).toDouble()) != null }.sumOf { over.flatArea(it) }, 1e-6)
    }

    @Test
    fun `the dual of a flat mesh is a cell for each vertex that fill it, and a cage bends it by mean values`() {
        val mesh = HalfEdgeMesh.ofShape(holed, size = 4.0)
        for (centres in listOf(false, true)) {
            val dual = mesh.flatDual(centres)
            assertNull(dual.check())
            assertEquals(mesh.vertexList.size, dual.faceList.size)
            assertEquals(2, rims(dual))
            if (!centres) { assertEquals("by the middles of the faces the cells fill it", 1100.0, area(dual), 1e-6); assertTrue(dual.flippedFaces().isEmpty()) }
        }
        // of triangles that are not of Delaunay, long and thin between points close together along the rim, as remesh leaves them: the cells within it all the same, filling it
        val ring = Shape(listOf(Circle(0.0, 0.0, 130.0).contour, Circle(25.0, -15.0, 50.0).contour.reversed))
        val thin = HalfEdgeMesh.ofShape(ring, tolerance = 0.2).also { it.remesh(22.0) }
        val voronoi = thin.flatDual(true)
        assertNull(voronoi.check())
        assertEquals(thin.vertexList.size, voronoi.faceList.size)
        val inRing = thin.flatIndex()
        assertTrue("its corners within it", voronoi.vertexList.all { inRing.placeOf(voronoi.position2(it)) != null })
        assertEquals("as much as it", area(thin), area(voronoi), 1e-6 * area(thin))
        assertTrue(voronoi.flippedFaces().isEmpty())
        // of points of Delaunay, away from the rim: each cell what is nearest its point
        val random = kotlin.random.Random(2)
        val points = (0 until 200).map { Vector2(random.nextDouble(), random.nextDouble()) }
        val delaunay = HalfEdgeMesh.ofPoints(points)
        val cells = delaunay.flatDual(true)
        val index = cells.flatIndex()
        val order = delaunay.vertexList
        var asked = 0
        repeat(400) {
            val p = Vector2(0.25 + random.nextDouble() * 0.5, 0.25 + random.nextDouble() * 0.5)
            val nearest = order.indices.minBy { (delaunay.position2(order[it]) - p).length }
            val cell = index.faceAt(p)
            if (cell >= 0) { asked++; assertEquals(nearest, cells.faceList.indexOf(cell)) }
        }
        assertTrue(asked > 390)

        val cage = listOf(Vector2(-1.0, -1.0), Vector2(41.0, -1.0), Vector2(41.0, 31.0), Vector2(20.0, 31.0), Vector2(-1.0, 31.0))
        for (p in listOf(Vector2(3.0, 4.0), Vector2(30.0, 20.0), Vector2(20.0, 5.0), Vector2(41.0, 10.0), Vector2(-1.0, -1.0), Vector2(60.0, 60.0))) {
            val w = meanValueWeights(cage, p)
            assertEquals(1.0, w.sum(), 1e-9)
            assertTrue("$p", (cage.indices.fold(Vector2.ZERO) { s, i -> s + cage[i] * w[i] } - p).length < 1e-9)
        }
        assertEquals("at a corner all of it", 1.0, meanValueWeights(cage, cage[3])[3], 1e-12)
        val same = mesh.copy().also { it.warpByCage(cage, cage) }
        assertTrue(mesh.vertexList.all { (same.position2(it) - mesh.position2(it)).length < 1e-9 })
        val moved = mesh.copy().also { it.warpByCage(cage, cage.map { it * 2.0 + Vector2(5.0, 0.0) }) }
        assertTrue("a cage moved and made larger takes it along", mesh.vertexList.all { (moved.position2(it) - (mesh.position2(it) * 2.0 + Vector2(5.0, 0.0))).length < 1e-9 })
        val pulled = mesh.copy().also { it.warpByCage(cage, cage.mapIndexed { i, c -> if (i == 3) c + Vector2(0.0, 2.0) else c }) }
        assertNull(pulled.check())
        val by = mesh.vertexList.map { (pulled.position2(it) - mesh.position2(it)).length }
        assertTrue("one corner pulled: what is near it goes along, what is far hardly, nothing turned over: ${by.min()} to ${by.max()}, ${pulled.flippedFaces().map { f -> mesh.flatArea(f) to mesh.faceVertices(f).map { v -> mesh.position2(v) to pulled.position2(v) } }} turned", pulled.flippedFaces().isEmpty() && mesh.vertexList.maxOf { (pulled.position2(it) - mesh.position2(it)).length } in 0.5..2.0 && mesh.vertexList.minOf { (pulled.position2(it) - mesh.position2(it)).length } < 0.5)
    }

    @Test
    fun `the edges of a flat mesh as bars are one shape with a hole for each face, also of some edges only, and bars and joints each their own`() {
        fun area(loops: List<List<Vector2>>) = loops.sumOf { l -> l.indices.sumOf { l[it].x * l[(it + 1) % l.size].y - l[it].y * l[(it + 1) % l.size].x } / 2.0 }
        val mesh = sheet(2)
        val all = mesh.flatWireframeOutlines(0.1)
        assertEquals("about it, and a hole for each of the four squares", 5, all.size)
        assertEquals(2.2 * 2.2 - 4 * 0.8 * 0.8, area(all), 1e-9)
        assertEquals("none where the bars are as wide as the squares", 1, mesh.flatWireframeOutlines(0.5).size)
        // the four edges from the middle: a cross, its arms ending square beyond their vertices; as wide there as it should be but for what cannot be told apart
        val middle = mesh.vertexList.first { mesh.position2(it) == Vector2(1.0, 1.0) }
        val cross = mesh.flatWireframeOutlines(0.1, mesh.outgoing(middle))
        assertEquals(1, cross.size); assertEquals(12, cross[0].size)
        assertEquals(2 * 2.2 * 0.2 - 0.04, area(cross), 1e-5)
        // one edge alone, and two that do not touch
        val one = mesh.flatWireframeOutlines(0.1, listOf(mesh.outgoing(middle)[0]))
        assertEquals(1, one.size); assertEquals(1.2 * 0.2, area(one), 1e-5)
        val apart = mesh.flatWireframeOutlines(0.1, mesh.edgeList.filter { h -> listOf(mesh.origin[h], mesh.target(h)).map { mesh.position2(it) }.let { (a, b) -> a.x == b.x && a.x != 1.0 && (a.y + b.y) / 2.0 == 0.5 } })
        assertEquals(2, apart.size); assertEquals(2 * 1.2 * 0.2, area(apart), 1e-5)
        // the rim only: a frame
        val frame = mesh.flatWireframeOutlines(0.1, mesh.selectRim())
        assertEquals(2, frame.size); assertEquals(2.2 * 2.2 - 1.8 * 1.8, area(frame), 1e-9)
        // as a mesh: a quad for each bar, a face where three or four meet, none where two do; and a square end to each arm of the cross
        val made = mesh.flatWireframe(0.1)
        assertNull(made.check())
        assertEquals(2.28, area(made), 1e-9); assertEquals(5, made.rims().size)
        assertEquals(12, made.selectGroup(0).size); assertTrue(made.selectGroup(0).all { made.sides(it) == 4 })
        assertEquals("at the middle of each side and in the middle", 5, made.selectGroup(1).size)
        assertEquals(listOf(3, 3, 3, 3, 4), made.selectGroup(1).map { made.sides(it) }.sorted())
        assertEquals(12 * 3, mesh.flatWireframe(0.1, segments = 3).selectGroup(0).size)
        val arms = mesh.flatWireframe(0.1, mesh.outgoing(middle))
        assertNull(arms.check())
        assertEquals(4, arms.selectGroup(0).size); assertEquals(5, arms.selectGroup(1).size); assertEquals(0.84, area(arms), 1e-5)
        assertTrue(arms.faceList.all { arms.sides(it) == 4 } && arms.rims().size == 1)
        // too wide for the holes: triangles, of as much; and triangles when a size is asked for
        val wide = mesh.flatWireframe(0.5)
        assertNull(wide.check()); assertEquals(9.0, area(wide), 1e-9); assertTrue(wide.faceList.all { wide.sides(it) == 3 })
        assertTrue(mesh.flatWireframe(0.1, size = 0.1).let { m -> m.faceList.size > 100 && m.faceList.all { m.sides(it) == 3 } && abs(area(m) - 2.28) < 1e-6 })
        // of triangles in no order, as a mesh
        val triangles = HalfEdgeMesh.ofShape(holed, size = 5.0)
        val bars = triangles.flatWireframe(0.3)
        assertNull(bars.check())
        assertTrue(bars.flippedFaces().isEmpty())
        assertEquals("a hole for each triangle with room for one, and one for the hole it had", bars.rims().size, triangles.flatWireframeOutlines(0.3).size)
        assertTrue("less than all of it and its rim, more than a fifth: ${area(bars)}", area(bars) < 1100.0 + 140.0 * 0.3 + 1.0 && area(bars) > 220.0)
        assertEquals("as much as its outlines hold", area(triangles.flatWireframeOutlines(0.3)), area(bars), 1e-5)
        assertEquals("a quad for each edge", triangles.edgeList.size, bars.selectGroup(0).size); assertTrue(bars.selectGroup(0).all { bars.sides(it) == 4 })
        assertEquals("a joint at each vertex but those of two edges", triangles.vertexList.count { triangles.valence(it) > 2 }, bars.selectGroup(1).size)
        val random = kotlin.random.Random(6)
        var quads = 0
        repeat(30) {
            val some = triangles.edgeList.filter { random.nextDouble() < 0.4 }
            val r = 0.2 + random.nextDouble() * 0.5
            val part = triangles.flatWireframe(r, some)
            assertEquals("round $it", area(triangles.flatWireframeOutlines(r, some)), area(part), 1e-3)
            if (part.selectGroup(1).isNotEmpty()) quads++
            assertNull(part.check())
            assertTrue("round $it: ${part.flippedFaces().map { f -> part.flatArea(f) to part.faceVertices(f).map { v -> part.position2(v) } }.take(3)}", part.flippedFaces().isEmpty() && area(part) > 0.0)
        }

        assertTrue("some of bars and joints, some where the corners are in the way of triangles: $quads", quads in 1..30)

        val struts = mesh.flatStruts(0.1, segments = 3)
        assertNull(struts.check())
        assertEquals(12 * 3, struts.faceList.size); assertEquals(12, struts.islands().size)
        assertEquals(12 * 0.2, area(struts), 1e-9)
        assertEquals(2, mesh.flatStruts(0.1, mesh.edgeList.take(2)).faceList.size)
        val joints = mesh.flatJoints(0.2, 4)
        assertEquals(9, joints.faceList.size); assertEquals(9 * 0.08, area(joints), 1e-9)
        assertEquals(1, mesh.flatJoints(0.2, 12, listOf(middle)).faceList.size)
    }

    @Test
    fun `a flat strip is bent as stiffly as it can be, in its plane, none of its triangles turned over`() {
        // forty by six squares of 1
        val strip = HalfEdgeMesh.ofFlat((0..6).flatMap { j -> (0..40).map { i -> Vector2(i.toDouble(), j.toDouble()) } }, (0 until 6).flatMap { j -> (0 until 40).map { i -> (j * 41 + i).let { a -> intArrayOf(a, a + 1, a + 42, a + 41) } } })
        val lengths = strip.edgeList.map { (strip.position2(strip.origin[it]) - strip.position2(strip.target(it))).length }
        val held = strip.vertexList.filter { strip.position2(it).x < 1e-9 }; val pulled = strip.vertexList.filter { strip.position2(it).x > 40.0 - 1e-9 }
        // the far end turned a quarter, to where it is on a ring through both ends
        val radius = 40.0 / (PI / 2.0)
        val handles = held.associateWith { strip.position(it) } + pulled.associateWith { v -> strip.position2(v).let { p -> Vector3(radius - (p.y - 3.0), 3.0 + radius, 0.0) } }
        strip.deformRigid(handles, 30)
        assertNull(strip.check())
        assertTrue("flat", strip.vertexList.all { abs(strip.position(it).z) < 1e-9 })
        assertEquals("none turned over", 0, strip.flippedFaces().size)
        val stretch = strip.edgeList.mapIndexed { i, h -> abs((strip.position2(strip.origin[h]) - strip.position2(strip.target(h))).length - lengths[i]) / lengths[i] }.average()
        assertTrue("its edges nearly as long as they were: $stretch", stretch < 0.05)
    }
}
