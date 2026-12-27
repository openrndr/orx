import org.openrndr.extra.mesh.IndexedPolygon
import org.openrndr.extra.mesh.MeshData
import org.openrndr.extra.mesh.VertexData
import org.openrndr.extra.objloader.readObjMeshData
import org.openrndr.extra.objloader.toObj
import org.openrndr.math.Vector3
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class TestObjGroups {
    private val text = """
        v 0 0 0
        v 1 0 0
        v 1 1 0
        v 0 1 0
        f 1 2 3
        g roof
        f 1 3 4
        g walls
        f 1 2 4
        g roof
        f 2 3 4
    """.trimIndent()

    @Test
    fun facesHaveTheNumberOfTheirGroup() {
        val read = readObjMeshData(text.lines())
        assertEquals(listOf("no-name", "roof", "walls"), read.compounds.keys.toList())
        assertEquals(listOf(1, 1), read.compounds.getValue("roof").polygons.map { it.group }, "a group named again goes on")
        assertEquals(2, read.compounds.getValue("roof").polygons.size)
        for ((i, mesh) in read.compounds.values.withIndex()) assertEquals(setOf(i), mesh.polygons.map { it.group }.toSet())
        // one mesh, its polygons by their compounds, each still of its group
        assertEquals(listOf(0, 1, 1, 2), read.toMeshData().polygons.map { it.group })
    }

    @Test
    fun aMeshIsWrittenWithAGroupForEachGroupOfItsPolygons() {
        val positions = listOf(Vector3.ZERO, Vector3.UNIT_X, Vector3(1.0, 1.0, 0.0), Vector3.UNIT_Y)
        fun triangle(a: Int, b: Int, c: Int, group: Int) = IndexedPolygon(listOf(a, b, c), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), group = group)
        val mesh = MeshData(VertexData(positions), listOf(triangle(0, 1, 2, 1), triangle(0, 2, 3, 0), triangle(1, 2, 3, 1)))
        val obj = mesh.toObj()
        assertEquals(listOf("g group0", "g group1"), obj.lines().filter { it.startsWith("g ") })
        val again = readObjMeshData(obj.lines()).toMeshData()
        assertEquals(listOf(0, 1, 1), again.polygons.map { it.group })
        assertEquals(listOf(listOf(0, 2, 3), listOf(0, 1, 2), listOf(1, 2, 3)), again.polygons.map { it.positions })
        assertEquals(listOf("g roof", "g walls"), mesh.toObj { if (it == 0) "roof" else "walls" }.lines().filter { it.startsWith("g ") })
        assertFailsWith<IllegalArgumentException> { mesh.toObj { "same" } }
    }
}
