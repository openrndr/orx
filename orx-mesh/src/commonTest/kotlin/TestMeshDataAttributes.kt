import org.openrndr.extra.mesh.IndexedPolygon
import org.openrndr.extra.mesh.MeshData
import org.openrndr.extra.mesh.VertexData
import org.openrndr.extra.mesh.get
import org.openrndr.extra.mesh.toFlatMeshData
import org.openrndr.extra.mesh.point
import org.openrndr.extra.mesh.toMeshData
import org.openrndr.extra.mesh.transform
import org.openrndr.extra.mesh.weld
import org.openrndr.math.Vector3
import org.openrndr.math.transforms.buildTransform
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TestMeshDataAttributes {
    /**
     * a hexagon of radius 1, a square ring round it and a concave arrow, each of its own group, with a named attribute
     * "height" at every position, its y, and a named value "mark" of two numbers for each polygon
     */
    private fun shapes(): MeshData {
        val hexagon = List(6) { val a = it * kotlin.math.PI / 3.0; Vector3(kotlin.math.cos(a), kotlin.math.sin(a), 0.0) }
        val outer = listOf(Vector3(3.0, -1.0, 0.0), Vector3(5.0, -1.0, 0.0), Vector3(5.0, 1.0, 0.0), Vector3(3.0, 1.0, 0.0))
        val inner = listOf(Vector3(3.5, -0.5, 0.0), Vector3(4.5, -0.5, 0.0), Vector3(4.5, 0.5, 0.0), Vector3(3.5, 0.5, 0.0))
        val arrow = listOf(Vector3(6.0, -1.0, 0.0), Vector3(8.0, 0.0, 0.0), Vector3(6.0, 1.0, 0.0), Vector3(6.5, 0.0, 0.0))
        val positions = hexagon + outer + inner + arrow
        fun polygon(indices: List<Int>, group: Int, holes: List<IndexedPolygon> = emptyList()) = IndexedPolygon(
            indices, emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), holes,
            group = group, attributes = mapOf("height" to indices), polygonAttributes = mapOf("mark" to listOf(group.toDouble(), -1.0))
        )
        return MeshData(
            VertexData(positions, attributes = mapOf("height" to positions.map { listOf(it.y) })),
            listOf(
                polygon((0 until 6).toList(), 1),
                polygon((6 until 10).toList(), 2, listOf(polygon((10 until 14).toList(), 0))),
                polygon((14 until 18).toList(), 3)
            )
        )
    }

    // every corner has the y of its position as its height, and every polygon the mark of its group
    private fun assertCarried(mesh: MeshData, groups: Set<Int>) {
        val heights = mesh.vertexData.attributes.getValue("height")
        for (p in mesh.polygons) {
            assertEquals(p.positions.size, p.attributes.getValue("height").size)
            for (k in p.positions.indices) assertEquals(mesh.vertexData.positions[p.positions[k]].y, heights[p.attributes.getValue("height")[k]][0], 1e-12)
            assertEquals(listOf(p.group.toDouble(), -1.0), p.polygonAttributes["mark"])
        }
        assertEquals(groups, mesh.polygons.map { it.group }.toSet())
    }

    @Test
    fun polygonsKeepTheirGroupsAndAttributesThroughTriangulation() {
        val triangles = shapes().triangulate()
        assertTrue(triangles.polygons.all { it.positions.size == 3 })
        assertEquals(4 + 8 + 2, triangles.polygons.size)
        assertCarried(triangles, setOf(1, 2, 3))
    }

    @Test
    fun polygonsKeepTheirGroupsAndAttributesThroughJoinWeldAndTransform() {
        val a = shapes()
        val b = shapes().transform(buildTransform { translate(0.0, 0.0, 1.0) })
        assertCarried(b, setOf(1, 2, 3))
        val joined = a.join(b).toMeshData()
        assertEquals(36, joined.vertexData.attributes.getValue("height").size)
        assertCarried(joined, setOf(1, 2, 3))
        // joined to a mesh without the attribute: its polygons have none
        val plain = MeshData(VertexData(listOf(Vector3.ZERO, Vector3.UNIT_X, Vector3.UNIT_Y)), listOf(IndexedPolygon(listOf(0, 1, 2), emptyList(), emptyList(), emptyList(), emptyList(), emptyList())))
        val mixed = a.join(plain).toMeshData()
        assertEquals(18, mixed.vertexData.attributes.getValue("height").size)
        assertTrue(mixed.polygons.last().attributes.isEmpty() && mixed.polygons.last().group == 0)
        assertCarried(MeshData(mixed.vertexData, mixed.polygons.dropLast(1)), setOf(1, 2, 3))
        // mirrored, which reverses the polygons
        assertCarried(a.transform(buildTransform { scale(-1.0, 1.0, 1.0) }), setOf(1, 2, 3))
        assertCarried(a.weld(16), setOf(1, 2, 3))
    }

    @Test
    fun polygonsKeepTheirGroupsAndAttributesAsPolygonsAndPoints() {
        val again = shapes().toPolygons().toMeshData()
        assertCarried(again, setOf(1, 2, 3))
        assertEquals(listOf(listOf(0.0), listOf(kotlin.math.sin(kotlin.math.PI / 3.0))), again.toPolygons()[0].attributes.getValue("height").take(2))
        val triangle = shapes().triangulate().polygons[0]
        val at = triangle.point(shapes().vertexData, Vector3(0.2, 0.3, 0.5))
        assertEquals(at.position.y, at.attributes.getValue("height")[0], 1e-12)
    }

    @Test
    fun polygonsKeepTheirGroupsAndAttributesAsFlatMeshData() {
        // the attributes indexed as the positions are, kept as they are
        val flat = shapes().toFlatMeshData()
        assertEquals(1, flat.attributeSize("height"))
        assertEquals(2, flat.polygonAttributeSize("mark"))
        assertEquals(flat.triangleCount, flat.groups!!.size)
        assertCarried(flat.toMeshData(), setOf(1, 2, 3))

        // indexed otherwise: the vertices split where the attributes differ, a corner with a height of its own
        val positions = listOf(Vector3.ZERO, Vector3.UNIT_X, Vector3(1.0, 1.0, 0.0), Vector3.UNIT_Y)
        fun triangle(p: List<Int>, h: List<Int>) = IndexedPolygon(p, emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), attributes = mapOf("h" to h))
        val mesh = MeshData(
            VertexData(positions, attributes = mapOf("h" to listOf(listOf(0.0, 1.0), listOf(2.0, 3.0), listOf(4.0, 5.0)))),
            listOf(triangle(listOf(0, 1, 2), listOf(0, 1, 1)), triangle(listOf(0, 2, 3), listOf(2, 1, 1)))
        )
        val split = mesh.toFlatMeshData()
        assertEquals(5, split.vertexCount)
        assertEquals(null, split.groups)
        val back = split.toMeshData()
        val corners = back.polygons.map { p -> p.attributes.getValue("h").map { back.vertexData.attributes.getValue("h")[it] } }
        assertEquals(listOf(listOf(listOf(0.0, 1.0), listOf(2.0, 3.0), listOf(2.0, 3.0)), listOf(listOf(4.0, 5.0), listOf(2.0, 3.0), listOf(2.0, 3.0))), corners)
    }

    @Test
    fun aPointOfTheVertexDataHasItsAttributes() {
        val data = shapes().vertexData
        assertEquals(listOf(data.positions[7].y), data[7].attributes.getValue("height"))
        assertEquals(listOf(data.positions[2].y), data.get(7, attributeIndices = mapOf("height" to 2)).attributes.getValue("height"))
    }
}
