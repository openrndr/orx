import org.openrndr.color.ColorRGBa
import org.openrndr.extra.mesh.IMeshData
import org.openrndr.extra.mesh.IndexedPolygon
import org.openrndr.extra.mesh.MeshData
import org.openrndr.extra.mesh.VertexData
import org.openrndr.extra.mesh.csg.solidOf
import org.openrndr.extra.mesh.csg.toClosedMeshData
import org.openrndr.extra.mesh.transform
import org.openrndr.extra.mesh.halfedge.*
import org.openrndr.extra.meshgenerators.box
import org.openrndr.extra.meshgenerators.buildIndexedMesh
import org.openrndr.math.Vector2
import org.openrndr.math.Vector3
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TestHalfEdgeMesh {
    // a cube of 2, of eight vertices and six quads
    private fun cube() = buildIndexedMesh { box(2.0, 2.0, 2.0) }.toHalfEdgeMesh()

    // a sheet of n by n quads in the xz plane, a unit each, open all around, facing up
    private fun sheet(n: Int): HalfEdgeMesh {
        val positions = (0..n).flatMap { j -> (0..n).map { i -> Vector3(i.toDouble(), 0.0, j.toDouble()) } }
        val quads = (0 until n).flatMap { j -> (0 until n).map { i -> (j * (n + 1) + i).let { a -> intArrayOf(a, a + n + 1, a + n + 2, a + 1) } } }
        return HalfEdgeMesh.of(positions, quads)
    }

    private fun counts(m: HalfEdgeMesh) = Triple(m.vertexList.size, m.edgeList.size, m.faceList.size)

    // the area of a mesh's faces that face up
    private fun area(m: HalfEdgeMesh) = m.faceList.sumOf { m.faceNormal(it).y / 2.0 }
    private fun area(mesh: IMeshData): Double {
        val p = mesh.vertexData.positions
        return mesh.triangulate().polygons.sumOf { t ->
            (p[t.positions[1]] - p[t.positions[0]]).cross(p[t.positions[2]] - p[t.positions[0]]).y / 2.0
        }
    }

    // the volume an orx mesh closes in
    private fun volume(mesh: IMeshData): Double {
        val p = mesh.vertexData.positions
        return mesh.triangulate().polygons.sumOf { t -> p[t.positions[0]].dot(p[t.positions[1]].cross(p[t.positions[2]])) / 6.0 }
    }

    @Test
    fun aCubeIsEightVerticesTwelveEdgesAndSixFaces() {
        val m = cube()
        assertNull(m.check())
        assertEquals(Triple(8, 12, 6), counts(m))
        assertTrue(m.vertexList.all { m.outgoing(it).size == 3 }, "three edges at every vertex")
        assertTrue(m.faceList.all { m.faceEdges(it).size == 4 && m.faceNormal(it).dot(m.faceMiddle(it)) > 0.0 }, "four sides to every face, facing out")
        assertTrue(m.isClosed())
        assertEquals(8.0, m.volume(), 1e-9)
        assertEquals(8.0, volume(m.toMeshData()), 1e-9)
        assertEquals(2, m.eulerCharacteristic())
        assertEquals(0, m.genus())
    }

    @Test
    fun eachOperatorIsUndoneByItsInverse() {
        val m = cube()
        val h = m.edgeList[0]
        val v = m.splitEdge(h)
        assertNull(m.check())
        assertEquals(Triple(9, 13, 6), counts(m))
        assertEquals(2, m.outgoing(v).size, "two edges at the new vertex")
        m.collapseEdge(m.twin(m.outgoing(v)[0]))
        assertNull(m.check())
        assertEquals(Triple(8, 12, 6), counts(m))
        val f = m.faceList[0]
        val a = m.edge[f]
        val across = m.splitFace(a, m.next[m.next[a]])
        assertNull(m.check())
        assertEquals(Triple(8, 13, 7), counts(m))
        assertTrue(m.loop(across).size == 3 && m.loop(m.twin(across)).size == 3, "into two triangles")
        m.joinFaces(across)
        assertNull(m.check())
        assertEquals(Triple(8, 12, 6), counts(m))
        assertEquals(8.0, m.volume(), 1e-9)
    }

    @Test
    fun collapsingAnEdgeOfATriangleTakesTheTriangleAway() {
        val m = cube().also { it.triangulate() }
        assertEquals(Triple(8, 18, 12), counts(m))
        m.collapseEdge(m.edgeList[0])
        assertNull(m.check())
        assertEquals(Triple(7, 15, 10), counts(m))
        assertTrue(m.faceList.all { m.faceEdges(it).size == 3 })
    }

    @Test
    fun anEdgeFromRimToRimCannotBeCollapsedOneToTheMiddleCan() {
        val one = sheet(1).also { it.triangulate() }
        assertTrue(!one.canCollapse(one.edgeList.single { !one.isBoundary(it) }))
        val m = sheet(2).also { it.triangulate() }
        val middle = m.vertexList.single { v -> m.outgoing(v).none { m.isBoundary(it) } }
        assertTrue(m.outgoing(middle).all { m.canCollapse(it) })
        m.collapseEdge(m.twin(m.outgoing(middle)[0]))
        assertNull(m.check())
        assertTrue(m.faceList.all { m.faceNormal(it).y > 0.0 })
        assertEquals(4.0, area(m), 1e-9)
        val c = cube()
        val a = c.edge[c.faceList[0]]
        assertTrue(runCatching { c.splitFace(a, c.next[a]) }.isFailure, "no face split along its own edge")
        assertNull(c.check())
    }

    // a square of 4 in the xz plane facing up, with square holes of 1 in it at [at], going round the way [turned] or the other
    private fun holed(at: List<Vector3>, turned: Boolean = false): HalfEdgeMesh {
        fun square(m: Vector3, r: Double) = listOf(Vector3(m.x - r, 0.0, m.z - r), Vector3(m.x - r, 0.0, m.z + r), Vector3(m.x + r, 0.0, m.z + r), Vector3(m.x + r, 0.0, m.z - r))
        val positions = square(Vector3.ZERO, 2.0) + at.flatMap { square(it, 0.5) }
        val loops = listOf(intArrayOf(0, 1, 2, 3)) + at.indices.map { k -> IntArray(4) { 4 + k * 4 + it }.let { if (turned) it.reversedArray() else it } }
        return HalfEdgeMesh.ofLoops(positions, listOf(loops))
    }

    @Test
    fun aFaceWithAHoleIsOneLoopAndAPolygonWithAHoleAgain() {
        for (turned in listOf(false, true)) {
            val m = holed(listOf(Vector3.ZERO), turned)
            assertNull(m.check())
            assertEquals(Triple(8, 9, 1), counts(m), "eight vertices, their eight edges and a bridge, one face")
            val loop = m.faceEdges(m.faceList[0])
            assertEquals(10, loop.size)
            assertEquals(2, loop.count { m.isBridge(it) })
            assertEquals(15.0, area(m), 1e-9)
            assertEquals(2, m.rims().size)
            val loops = m.faceLoops(m.faceList[0])
            assertEquals(listOf(4, 4), loops.map { it.size })
            val orx = m.toMeshData()
            assertEquals(1, orx.polygons.size)
            assertEquals(listOf(4), orx.polygons[0].holes.map { it.positions.size })
            assertEquals(15.0, area(orx), 1e-9)
            m.triangulate()
            assertNull(m.check())
            assertEquals(Triple(8, 16, 8), counts(m))
            assertTrue(m.faceList.all { m.faceEdges(it).size == 3 && m.faceNormal(it).y > 0.0 })
            assertEquals(15.0, area(m), 1e-9)
        }
    }

    @Test
    fun aFaceWithSeveralHolesHasABridgeToEach() {
        val m = holed(listOf(Vector3(-1.0, 0.0, -1.0), Vector3(1.0, 0.0, -1.0), Vector3(0.0, 0.0, 1.0)))
        assertNull(m.check())
        assertEquals(Triple(16, 19, 1), counts(m))
        assertEquals(13.0, area(m), 1e-9)
        val orx = m.toMeshData()
        assertEquals(3, orx.polygons[0].holes.size)
        assertEquals(13.0, area(orx), 1e-9)
        // and back: the polygon of orx with its holes is the face it was
        val again = orx.toHalfEdgeMesh()
        assertNull(again.check())
        assertEquals(Triple(16, 19, 1), counts(again))
        assertEquals(13.0, area(again), 1e-9)
        m.triangulate()
        assertNull(m.check())
        assertEquals(20, m.faceList.size)
        assertEquals(13.0, area(m), 1e-9)
    }

    @Test
    fun aPolygonOfOrxComesWithItsHolesAndTextureCoordinates() {
        val orx = buildIndexedMesh {
            val outer = listOf(Vector3(-2.0, 0.0, -2.0), Vector3(-2.0, 0.0, 2.0), Vector3(2.0, 0.0, 2.0), Vector3(2.0, 0.0, -2.0)).map { vertex(it, Vector3.UNIT_Y, Vector2(it.x, it.z)) }
            val hole = listOf(Vector3(-0.5, 0.0, -0.5), Vector3(0.5, 0.0, -0.5), Vector3(0.5, 0.0, 0.5), Vector3(-0.5, 0.0, 0.5)).map { vertex(it, Vector3.UNIT_Y, Vector2(it.x, it.z)) }
            polygon(outer, listOf(hole))
        }.toHalfEdgeMesh()
        assertNull(orx.check())
        assertEquals(Triple(8, 9, 1), counts(orx))
        assertEquals(15.0, area(orx), 1e-9)
        assertTrue(orx.faceEdges(orx.faceList[0]).all { h -> orx.texCoord(h) == orx.position(orx.origin[h]).let { Vector2(it.x, it.z) } })
    }

    @Test
    fun aCubeAsAMeshHasSmoothOrCreasedNormals() {
        val m = cube()
        val smooth = m.toMeshData()
        assertEquals(8, smooth.vertexData.normals.size)
        assertTrue(smooth.vertexData.normals.all { n -> listOf(n.x, n.y, n.z).all { abs(abs(it) - 0.57735) < 1e-4 } })
        val creased = m.toMeshData(crease = 40.0)
        assertEquals(6, creased.vertexData.normals.size, "one for each face")
        assertTrue(creased.polygons.all { p -> p.normals.map { creased.vertexData.normals[it] }.distinct().size == 1 })
        assertTrue(creased.vertexData.textureCoords.isNotEmpty())
        assertEquals(0, m.toMeshData(normals = false).vertexData.normals.size)
    }

    @Test
    fun weldingMakesPlacesOneWithinADistanceAndMinusZeroIsZero() {
        // two squares side by side, the second written with -0.0 and a little off where they meet
        fun mesh(off: Double) = MeshData(
            VertexData(listOf(
                Vector3(0.0, 0.0, 0.0), Vector3(0.0, 0.0, 1.0), Vector3(1.0, 0.0, 1.0), Vector3(1.0, 0.0, 0.0),
                Vector3(1.0 + off, -0.0, 0.0), Vector3(1.0 + off, -0.0, 1.0), Vector3(2.0, 0.0, 1.0), Vector3(2.0, 0.0, 0.0)
            )),
            listOf(
                IndexedPolygon(listOf(0, 1, 2, 3), emptyList(), emptyList(), emptyList(), emptyList(), emptyList()),
                IndexedPolygon(listOf(4, 5, 6, 7), emptyList(), emptyList(), emptyList(), emptyList(), emptyList())
            )
        )
        val exact = mesh(0.0).toHalfEdgeMesh()
        assertNull(exact.check())
        assertEquals(Triple(6, 7, 2), counts(exact), "joined along their shared edge")
        val apart = mesh(1e-7).toHalfEdgeMesh()
        assertEquals(Triple(8, 8, 2), counts(apart), "a little off they stay apart")
        val near = mesh(1e-7).toHalfEdgeMesh(distance = 1e-6)
        assertNull(near.check())
        assertEquals(Triple(6, 7, 2), counts(near), "within the distance they are one")
        val unwelded = mesh(0.0).toHalfEdgeMesh(weld = false)
        assertEquals(8, unwelded.vertexList.size)
    }

    @Test
    fun polygonsThatGoRoundTheOtherWayAreTurned() {
        // the second square of a sheet given the other way round
        val positions = listOf(Vector3(0.0, 0.0, 0.0), Vector3(0.0, 0.0, 1.0), Vector3(1.0, 0.0, 1.0), Vector3(1.0, 0.0, 0.0), Vector3(2.0, 0.0, 1.0), Vector3(2.0, 0.0, 0.0))
        val mesh = MeshData(VertexData(positions), listOf(
            IndexedPolygon(listOf(0, 1, 2, 3), emptyList(), emptyList(), emptyList(), emptyList(), emptyList()),
            IndexedPolygon(listOf(3, 5, 4, 2), emptyList(), emptyList(), emptyList(), emptyList(), emptyList())
        ))
        val m = mesh.toHalfEdgeMesh()
        assertNull(m.check())
        assertEquals(Triple(6, 7, 2), counts(m))
        assertTrue(m.faceList.all { m.faceNormal(it).y > 0.0 }, "both facing the way the first does")
    }

    @Test
    fun groupsAndLayersGoToAMeshOfOrxAndBack() {
        val m = cube()
        val uv = m.layer("uv", size = 2)
        val mark = m.layer("mark", Elements.FACES)
        for (v in m.vertexList) { uv[v, 0] = m.position(v).x; uv[v, 1] = m.position(v).z }
        for (f in m.faceList) { m.group(f, f % 3); mark[f] = 10.0 + f }
        // a hole in one face, so that a polygon with holes carries them too
        val holed = HalfEdgeMesh.ofLoops(
            listOf(Vector3(0.0, 0.0, 0.0), Vector3(4.0, 0.0, 0.0), Vector3(4.0, 4.0, 0.0), Vector3(0.0, 4.0, 0.0), Vector3(1.0, 1.0, 0.0), Vector3(3.0, 1.0, 0.0), Vector3(3.0, 3.0, 0.0), Vector3(1.0, 3.0, 0.0)),
            listOf(listOf(intArrayOf(0, 1, 2, 3), intArrayOf(4, 5, 6, 7))), groups = listOf(7)
        ).also { h -> h.layer("uv", size = 2).let { l -> for (v in h.vertexList) { l[v, 0] = h.position(v).x; l[v, 1] = h.position(v).z } }; h.layer("mark", Elements.FACES)[h.faceList[0]] = 99.0 }

        for (mesh in listOf(m, holed)) {
            val orx = mesh.toMeshData()
            val values = orx.vertexData.attributes.getValue("uv")
            for ((p, f) in orx.polygons.zip(mesh.faceList)) {
                assertEquals(mesh.group(f), p.group)
                assertEquals(listOf(mesh.layers.getValue("mark")[f]), p.polygonAttributes["mark"])
                for (loop in listOf(p) + p.holes) for ((k, i) in loop.positions.withIndex()) {
                    val at = orx.vertexData.positions[i]
                    assertEquals(listOf(at.x, at.z), values[loop.attributes.getValue("uv")[k]])
                }
            }
            // and back, through the triangles and the weld of orx-mesh as well
            for (again in listOf(orx.toHalfEdgeMesh(), orx.triangulate().toHalfEdgeMesh())) {
                assertNull(again.check())
                assertEquals(mesh.faceList.map { mesh.group(it) }.toSet(), again.faceList.map { again.group(it) }.toSet())
                val l = again.layers.getValue("uv")
                assertEquals(2, l.size)
                for (v in again.vertexList) { assertEquals(again.position(v).x, l[v, 0], 1e-6); assertEquals(again.position(v).z, l[v, 1], 1e-6) }
                // each face of the group and the mark of the face it is of, or of a triangle of it
                val marks = again.layers.getValue("mark")
                assertEquals(mesh.faceList.map { mesh.group(it) to mesh.layers.getValue("mark")[it] }.toSet(), again.faceList.map { again.group(it) to marks[it] }.toSet())
            }
        }
        // a mesh without layers or groups makes polygons without attributes, of group 0
        val plain = cube().toMeshData()
        assertTrue(plain.vertexData.attributes.isEmpty() && plain.polygons.all { it.attributes.isEmpty() && it.polygonAttributes.isEmpty() && it.group == 0 })
    }

    @Test
    fun colorsGoAlongToTheVerticesOfPinchesSplit() {
        // two triangles that touch at a corner only, the corner red
        val positions = listOf(Vector3(0.0, 0.0, 0.0), Vector3(-1.0, 0.0, 1.0), Vector3(1.0, 0.0, 1.0), Vector3(-1.0, 0.0, -1.0), Vector3(1.0, 0.0, -1.0))
        val colors = listOf(ColorRGBa.RED, ColorRGBa.WHITE, ColorRGBa.WHITE, ColorRGBa.WHITE, ColorRGBa.WHITE)
        val mesh = MeshData(VertexData(positions, colors = colors), listOf(
            IndexedPolygon(listOf(0, 1, 2), emptyList(), listOf(0, 1, 2), emptyList(), emptyList(), emptyList()),
            IndexedPolygon(listOf(0, 4, 3), emptyList(), listOf(0, 4, 3), emptyList(), emptyList(), emptyList())
        ))
        val m = mesh.toHalfEdgeMesh()
        assertNull(m.check())
        assertEquals(6, m.vertexList.size, "the corner split in two")
        assertEquals(2, m.vertexList.count { m.color(it).toSRGB().r > 0.99 && m.color(it).toSRGB().g < 0.01 }, "both red")
    }

    @Test
    fun aVertexWithNoEdgesHasNoneAround() {
        val m = cube()
        val lone = m.addVertex(Vector3(5.0, 5.0, 5.0))
        assertEquals(0, m.valence(lone))
        assertEquals(emptyList(), m.outgoing(lone))
        assertTrue(!m.isOnRim(lone))
    }

    @Test
    fun anEdgeFlippedGoesBetweenTheOtherTwoCorners() {
        val m = sheet(1).also { it.triangulate() }
        val diagonal = m.edgeList.single { !m.isBoundary(it) }
        val ends = setOf(m.origin[diagonal], m.target(diagonal))
        val flipped = m.flipEdge(diagonal)
        assertNull(m.check())
        assertEquals(Triple(4, 5, 2), counts(m))
        assertTrue(setOf(m.origin[flipped], m.target(flipped)).intersect(ends).isEmpty())
        assertTrue(m.faceList.all { m.faceEdges(it).size == 3 && m.faceNormal(it).y > 0.0 })
        assertEquals(1.0, area(m), 1e-9)
        assertTrue(runCatching { m.flipEdge(m.edgeList.first { m.isBoundary(it) }) }.isFailure)
    }

    @Test
    fun edgeLoopsGoEndToEndAndRingsSideBySide() {
        val c = cube()
        val h = c.edgeList.first { c.position(c.origin[it]).y != c.position(c.target(it)).y }
        val ring = c.edgeRing(h)
        assertEquals(4, ring.size, "the four upright edges")
        assertEquals(4, c.faceLoop(h).size)
        assertTrue(c.faceLoop(h).all { abs(c.faceNormal(it).y) < 1e-9 })
        assertEquals(1, c.edgeLoop(h).size, "at a corner of three edges a loop ends")
        val sheet = sheet(3)
        val inner = sheet.edgeList.first { !sheet.isBoundary(it) && sheet.position(sheet.origin[it]).x != sheet.position(sheet.target(it)).x }
        assertEquals(3, sheet.edgeLoop(inner).size)
        assertEquals(4, sheet.edgeRing(inner).size)
        assertEquals(3, sheet.faceLoop(inner).size)
    }

    @Test
    fun verticesMergedAreOne() {
        val along = cube()
        val h = along.edgeList[0]
        val kept = along.mergeVertices(listOf(along.origin[h], along.target(h)))
        assertNull(along.check())
        assertEquals(Triple(7, 11, 6), counts(along))
        assertEquals(1, along.position(kept).let { p -> listOf(p.x, p.y, p.z).count { it == 0.0 } }, "at the middle of the edge")
        val across = cube()
        val corners = across.faceVertices(across.faceList[0])
        across.mergeVertices(listOf(corners[0], corners[2]), across.position(corners[0]))
        assertNull(across.check())
        assertEquals(Triple(7, 10, 5), counts(across))
        assertTrue(across.isClosed())
        // by distance: the short edges of a sheet with a sliver row
        val s = sheet(2)
        for (v in s.vertexList) s.position(v).let { p -> if (p.z == 1.0) s.position(v, Vector3(p.x, 0.0, 0.999999)) }
        for (v in s.vertexList) s.position(v).let { p -> if (p.z == 0.999999) s.position(v, Vector3(p.x, 0.0, 1.0)) }
        assertEquals(0, s.mergeByDistance(1e-3), "nothing that short")
    }

    @Test
    fun trianglesAreMadeQuadsAgainAndAFanOfSliversIsMadeEven() {
        val s = sheet(3).also { it.triangulate() }
        assertEquals(18, s.faceList.size)
        assertEquals(9, s.quadrangulate().size)
        assertNull(s.check())
        assertEquals(Triple(16, 24, 9), counts(s))
        val round = (0 until 12).map { k -> (2.0 * PI * k / 12).let { Vector3(3.0 * sin(it), 0.0, cos(it)) } }
        val fan = HalfEdgeMesh.of(round, listOf(IntArray(12) { it })).also { it.triangulate() }
        fun narrowest(m: HalfEdgeMesh) = m.faceList.minOf { f -> m.faceEdges(f).minOf { h ->
            val at = m.position(m.origin[h])
            acos((m.position(m.target(h)) - at).normalized.dot((m.position(m.origin[m.prev[h]]) - at).normalized).coerceIn(-1.0, 1.0))
        } }
        val before = narrowest(fan)
        val area = area(fan)
        val flips = fan.beautify()
        assertNull(fan.check())
        assertEquals(10, fan.faceList.size)
        assertEquals(area, area(fan), 1e-9)
        assertTrue(flips > 0 && narrowest(fan) > before * 1.5)
        assertEquals(0, fan.beautify(), "and stays so")
    }

    @Test
    fun theShortestWayAlongEdgesIsFound() {
        val s = sheet(3)
        val from = s.vertexList.first { s.position(it) == Vector3(0.0, 0.0, 0.0) }
        val to = s.vertexList.first { s.position(it) == Vector3(3.0, 0.0, 3.0) }
        val distances = s.distances(listOf(from))
        assertEquals(6.0, distances[to], 1e-9)
        val way = s.path(from, to)
        assertEquals(6, way.size)
        assertEquals(from, s.origin[way.first()])
        assertEquals(to, s.target(way.last()))
    }

    @Test
    fun aCubeThatFacesInIsTurnedOut() {
        val m = cube()
        m.flip()
        assertNull(m.check())
        assertEquals(-8.0, m.volume(), 1e-9)
        assertEquals(1, m.faceOut())
        assertEquals(8.0, m.volume(), 1e-9)
    }

    @Test
    fun selectionsGrowAndShrink() {
        val s = sheet(4)
        val middle = s.selectFaces { s.faceMiddle(it).let { p -> abs(p.x - 2.0) < 1.0 && abs(p.z - 2.0) < 1.0 } }
        assertEquals(4, middle.size)
        assertEquals(12, middle.grown().size, "across their edges")
        assertEquals(4, middle.grown().shrunk().size)
        assertEquals(8, middle.outline().size)
        assertEquals(16, s.selectRim().size)
    }

    @Test
    fun whatCsgLeavesIsAClosedHalfEdgeMesh() {
        val box = buildIndexedMesh { box(2.0, 2.0, 2.0) }
        val corner = box.transform(org.openrndr.math.transforms.buildTransform { translate(1.0, 1.0, 1.0) })
        val cut = (solidOf(box) - solidOf(corner)).toClosedMeshData()
        val m = cut.toHalfEdgeMesh()
        assertNull(m.check())
        assertTrue(m.isClosed())
        assertEquals(7.0, m.volume(), 1e-9)
        assertEquals(0, m.genus())
    }
}
