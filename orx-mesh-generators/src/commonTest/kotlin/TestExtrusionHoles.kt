import org.openrndr.extra.mesh.MeshData
import org.openrndr.extra.meshgenerators.buildMeshData
import org.openrndr.extra.meshgenerators.TriangleMeshBuilder
import org.openrndr.extra.meshgenerators.extrudeShape
import org.openrndr.extra.meshgenerators.extrudeShapeSteps
import org.openrndr.math.Vector3
import org.openrndr.shape.Path3D
import org.openrndr.shape.Rectangle
import org.openrndr.shape.Shape
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TestExtrusionHoles {
    /** a square of 4 with a square hole of 2 in its middle */
    private val frame = Shape(listOf(Rectangle(0.0, 0.0, 4.0, 4.0).contour, Rectangle(1.0, 1.0, 2.0, 2.0).contour.reversed))

    private fun MeshData.volume(): Double {
        val p = vertexData.positions
        return triangulate().polygons.sumOf { t -> p[t.positions[0]].dot(p[t.positions[1]].cross(p[t.positions[2]])) / 6.0 }
    }

    /** the faces with holes, and that none of their triangles lies in a hole */
    private fun MeshData.capsWithHoles(): List<org.openrndr.extra.mesh.IndexedPolygon> = polygons.filter { it.holes.isNotEmpty() }

    @Test
    fun theCapsOfAStraightExtrusionAreFacesWithHoles() {
        val mesh = buildMeshData { extrudeShape(frame, 2.0, distanceTolerance = 0.01) }
        val caps = mesh.capsWithHoles()
        assertEquals(2, caps.size)
        assertTrue(caps.all { it.holes.size == 1 && it.positions.size == 4 && it.holes.single().positions.size == 4 })
        // the frame of area 12, 2 long: closed and facing out
        assertEquals(24.0, mesh.volume(), 1E-6)
        val p = mesh.vertexData.positions
        assertTrue(mesh.triangulate().polygons.none { t ->
            val c = t.positions.map { p[it] }.reduce { a, b -> a + b } / 3.0
            abs(c.z) > 0.99 && c.x in 1.0..3.0 && c.y in 1.0..3.0
        })
        // the triangles written for a vertex buffer close the same volume
        val data = TriangleMeshBuilder().apply { extrudeShape(frame, 2.0, distanceTolerance = 0.01) }.data
        val written = data.chunked(3).sumOf { (a, b, c) -> a.position.dot(b.position.cross(c.position)) / 6.0 }
        assertEquals(written, mesh.volume(), 1E-9)
    }

    @Test
    fun theCapsOfAnExtrusionAlongAPathAreFacesWithHoles() {
        val path = Path3D.fromPoints(listOf(Vector3.ZERO, Vector3(0.0, 0.0, 3.0)), false)
        val mesh = buildMeshData { extrudeShapeSteps(frame, path, 4, Vector3.UNIT_Y, 0.01) }
        val caps = mesh.capsWithHoles()
        assertEquals(2, caps.size)
        assertTrue(caps.all { it.holes.size == 1 })
        assertEquals(36.0, abs(mesh.volume()), 1E-6)
    }

    @Test
    fun shapesWithSeveralOutlinesAndHolesMakeAFacePerOutline() {
        // two frames side by side, and a square without a hole
        val two = Shape(frame.contours + frame.contours.map { it.transform(org.openrndr.math.transforms.buildTransform { translate(5.0, 0.0) }) } +
            Rectangle(10.0, 0.0, 1.0, 1.0).contour)
        val mesh = buildMeshData { extrudeShape(two, 1.0, distanceTolerance = 0.01) }
        assertEquals(4, mesh.capsWithHoles().size)
        assertEquals(2 * 12.0 + 1.0, mesh.volume(), 1E-6)
    }
}
