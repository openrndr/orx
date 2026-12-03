import org.openrndr.extra.mesh.MeshData
import org.openrndr.extra.meshgenerators.TriangleMeshBuilder
import org.openrndr.extra.meshgenerators.box
import org.openrndr.extra.meshgenerators.buildMeshData
import org.openrndr.extra.meshgenerators.cap
import org.openrndr.extra.meshgenerators.cylinder
import org.openrndr.extra.meshgenerators.dodecahedron
import org.openrndr.extra.meshgenerators.extrudeShape
import org.openrndr.extra.meshgenerators.hemisphere
import org.openrndr.extra.meshgenerators.plane
import org.openrndr.extra.meshgenerators.revolve
import org.openrndr.extra.meshgenerators.sphere
import org.openrndr.extra.meshgenerators.taperedCylinder
import org.openrndr.math.Vector2
import org.openrndr.math.Vector3
import org.openrndr.shape.Circle
import org.openrndr.shape.Rectangle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TestGeneratorWinding {
    private fun g(volume: Double?, builder: TriangleMeshBuilder.() -> Unit) = builder to volume

    /** the generators, each with the volume it closes, null for open surfaces */
    private val generators: Map<String, Pair<TriangleMeshBuilder.() -> Unit, Double?>> = mapOf(
        "box" to g(24.0) { box(2.0, 3.0, 4.0) },
        "sphere" to g(null) { sphere(32, 16, 1.0) },
        "hemisphere" to g(null) { hemisphere(32, 16, 1.0) },
        "cylinder" to g(null) { cylinder(32, 4, 1.0, 2.0) },
        "taperedCylinder" to g(null) { taperedCylinder(32, 4, 1.0, 0.5, 2.0) },
        "cap" to g(null) { cap(32, 1.0, listOf(Vector2(0.0, 0.0), Vector2(1.0, 0.0))) },
        "revolve" to g(null) { revolve(32, 2.0, listOf(Vector2(1.0, 0.0), Vector2(1.0, 1.0))) },
        "dodecahedron" to g(null) { dodecahedron(1.0) },
        "plane" to g(null) { plane(Vector3.ZERO, Vector3.UNIT_X, Vector3.UNIT_Z, Vector3.UNIT_Y, 2.0, 2.0) },
        "extrudeShape rectangle" to g(24.0) { extrudeShape(Rectangle(0.0, 0.0, 2.0, 3.0).shape, 4.0) },
        "extrudeShape circle" to g(null) { extrudeShape(Circle(0.0, 0.0, 1.0).shape, 1.0, distanceTolerance = 0.001) },
    )

    /** the triangles whose winding disagrees with the normals at their corners */
    private fun MeshData.misWound(): Int = triangulate().polygons.count { t ->
        val p = t.positions.map { vertexData.positions[it] }
        val face = (p[1] - p[0]).cross(p[2] - p[0])
        val normal = t.normals.map { vertexData.normals[it] }.reduce { a, b -> a + b }
        face.dot(normal) < 0.0
    }

    private fun MeshData.volume(): Double = triangulate().polygons.sumOf { t ->
        val p = t.positions.map { vertexData.positions[it] }
        p[0].dot(p[1].cross(p[2])) / 6.0
    }

    @Test
    fun theMeshDataBoxIsClosed() {
        val mesh = org.openrndr.extra.mesh.generators.box(2.0, 3.0, 4.0)
        assertEquals(24.0, mesh.volume(), 1e-9)
        assertEquals(0, mesh.misWound())
    }

    @Test
    fun theHemisphereIsTheUpperHalf() {
        val mesh = buildMeshData { hemisphere(32, 16, 1.0) }
        assertTrue(mesh.vertexData.positions.all { it.y >= -1e-9 })
        assertEquals(1.0, mesh.vertexData.positions.maxOf { it.y }, 1e-9)
    }

    @Test
    fun meshDataSharesEqualAttributes() {
        val mesh = buildMeshData { box(1.0, 1.0, 1.0) }
        assertEquals(8, mesh.vertexData.positions.size)
        assertEquals(6, mesh.vertexData.normals.size)
        assertEquals(6, mesh.polygons.size)
    }

    @Test
    fun flippedGeneratorsWindTheirTrianglesAboutTheirInwardNormals() {
        val flipped: Map<String, TriangleMeshBuilder.() -> Unit> = mapOf(
            "box" to { box(2.0, 3.0, 4.0, flipNormals = true) },
            "sphere" to { sphere(32, 16, 1.0, flipNormals = true) },
            "hemisphere" to { hemisphere(32, 16, 1.0, flipNormals = true) },
            "cylinder" to { cylinder(32, 4, 1.0, 2.0, flipNormals = true) },
        )
        for ((name, generator) in flipped) {
            val mesh = buildMeshData(generator)
            assertEquals(0, mesh.misWound(), "$name: triangles wound against their normals")
            assertTrue(mesh.volume() <= 1e-9, "$name: wound outward")
        }
    }

    @Test
    fun everyGeneratorWindsItsTrianglesCounterclockwiseAboutTheirNormals() {
        for ((name, generator) in generators) {
            val mesh = buildMeshData(generator.first)
            assertTrue(mesh.polygons.isNotEmpty(), name)
            assertEquals(0, mesh.misWound(), "$name: triangles wound against their normals")
            // facing outward, the volume about the origin is not negative
            assertTrue(mesh.volume() >= -1e-9, "$name: wound inward")
            generator.second?.let { assertEquals(it, mesh.volume(), 1e-6, "$name: volume") }
        }
    }
}
