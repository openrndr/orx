import org.openrndr.extra.mesh.MeshData
import org.openrndr.extra.meshgenerators.IndexedMeshBuilder
import org.openrndr.extra.meshgenerators.TriangleMeshBuilder
import org.openrndr.extra.meshgenerators.VertexWriter
import org.openrndr.extra.meshgenerators.box
import org.openrndr.extra.meshgenerators.buildMeshData
import org.openrndr.extra.meshgenerators.cap
import org.openrndr.extra.meshgenerators.dodecahedron
import org.openrndr.extra.meshgenerators.extrudeContourSteps
import org.openrndr.extra.meshgenerators.extrudeShape
import org.openrndr.extra.meshgenerators.generateDodecahedron
import org.openrndr.extra.meshgenerators.group
import org.openrndr.extra.meshgenerators.revolve
import org.openrndr.extra.meshgenerators.buildIndexedMesh
import org.openrndr.extra.meshgenerators.cylinder
import org.openrndr.extra.meshgenerators.hemisphere
import org.openrndr.extra.meshgenerators.plane
import org.openrndr.extra.meshgenerators.sphere
import org.openrndr.extra.meshgenerators.taperedCylinder
import org.openrndr.math.Vector2
import org.openrndr.math.Vector3
import kotlin.math.round
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TestIndexedPrimitives {
    private fun key(vararg v: Double) = v.joinToString(",") { round(it * 1E6).toInt().toString() }

    /** every triangle as the keys of its corners, started at its least corner so that rotations compare equal */
    private fun canonical(corners: List<String>): String {
        val start = corners.indices.minBy { corners[it] }
        return List(3) { corners[(start + it) % 3] }.joinToString(" | ")
    }

    private fun triangles(builder: TriangleMeshBuilder.() -> Unit, uv: Boolean): List<String> =
        triangles(TriangleMeshBuilder().apply(builder).data.map { Triple(it.position, it.normal, it.texCoord) }, uv)

    /** the triangles a generator writes to a [VertexWriter] */
    private fun written(generator: (VertexWriter) -> Unit, uv: Boolean): List<String> {
        val vertices = mutableListOf<Triple<Vector3, Vector3, Vector2>>()
        generator { p, n, t -> vertices += Triple(p, n, t) }
        return triangles(vertices, uv)
    }

    /** whether the triangle of [a], [b] and [c] has an area, which a triangle with two corners at one point has not */
    private fun area(a: Vector3, b: Vector3, c: Vector3) = (b - a).cross(c - a).length > 1E-12

    private fun triangles(vertices: List<Triple<Vector3, Vector3, Vector2>>, uv: Boolean): List<String> =
        vertices.chunked(3).filter { (a, b, c) -> area(a.first, b.first, c.first) }.map { t ->
            canonical(t.map { (p, n, c) ->
                key(p.x, p.y, p.z, n.x, n.y, n.z) + if (uv) ";" + key(c.x, c.y) else ""
            })
        }.sorted()

    private fun triangles(mesh: MeshData, uv: Boolean): List<String> {
        val d = mesh.vertexData
        return mesh.triangulate().polygons.filter { t ->
            area(d.positions[t.positions[0]], d.positions[t.positions[1]], d.positions[t.positions[2]])
        }.map { t ->
            canonical((0 until 3).map { k ->
                val p = d.positions[t.positions[k]]
                val n = d.normals[t.normals[k]]
                val c = d.textureCoords[t.textureCoords[k]]
                key(p.x, p.y, p.z, n.x, n.y, n.z) + if (uv) ";" + key(c.x, c.y) else ""
            })
        }.sorted()
    }

    private val rectangle = listOf(Vector2(0.0, 0.0), Vector2(1.0, 0.0))
    private val bowl = listOf(Vector2(0.0, 0.0), Vector2(0.5, 0.1), Vector2(1.0, 0.5))

    /** each shape as the generator wrote it before the indexed builder, and as it is written now */
    private val shapes: Map<String, Pair<(VertexWriter) -> Unit, IndexedMeshBuilder.() -> Unit>> = mapOf(
        "sphere" to Pair({ w -> legacySphere(16, 8, 1.5, false, w) }, { sphere(16, 8, 1.5) }),
        "flipped sphere" to Pair({ w -> legacySphere(12, 6, 1.0, true, w) }, { sphere(12, 6, 1.0, flipNormals = true) }),
        "hemisphere" to Pair({ w -> legacyHemisphere(16, 8, 2.0, false, w) }, { hemisphere(16, 8, 2.0) }),
        "cylinder" to Pair({ w -> legacyTaperedCylinder(16, 3, 1.0, 1.0, 2.0, false, false, w) }, { cylinder(16, 3, 1.0, 2.0) }),
        "flipped cylinder" to Pair({ w -> legacyTaperedCylinder(8, 2, 1.0, 1.0, 2.0, true, true, w) },
            { cylinder(8, 2, 1.0, 2.0, flipNormals = true, center = true) }),
        "tapered cylinder" to Pair({ w -> legacyTaperedCylinder(16, 4, 1.0, 0.25, 3.0, false, false, w) },
            { taperedCylinder(16, 4, 1.0, 0.25, 3.0) }),
        "box" to Pair({ w -> legacyBox(1.0, 2.0, 3.0, 1, 1, 1, false, w) }, { box(1.0, 2.0, 3.0) }),
        "flipped box" to Pair({ w -> legacyBox(1.0, 2.0, 3.0, 1, 1, 1, true, w) }, { box(1.0, 2.0, 3.0, flipNormals = true) }),
        "plane" to Pair({ w -> legacyPlane(Vector3.ZERO, Vector3.UNIT_X, Vector3.UNIT_Z, Vector3.UNIT_Y, 2.0, 1.0, 1, 1, w) },
            { plane(Vector3.ZERO, Vector3.UNIT_X, Vector3.UNIT_Z, Vector3.UNIT_Y, 2.0, 1.0) }),
        "cap" to Pair({ w -> legacyCap(16, 1.0, rectangle, w) }, { cap(16, 1.0, rectangle) }),
        "bowl" to Pair({ w -> legacyCap(16, 2.0, bowl, w) }, { cap(16, 2.0, bowl) }),
        "revolve" to Pair({ w -> legacyRevolve(16, 2.0, listOf(Vector2(1.0, 0.0), Vector2(0.5, 0.5), Vector2(1.0, 1.0)), w) },
            { revolve(16, 2.0, listOf(Vector2(1.0, 0.0), Vector2(0.5, 0.5), Vector2(1.0, 1.0))) }),
        "dodecahedron" to Pair({ w -> legacyDodecahedron(1.5, w) }, { dodecahedron(1.5) }),
    )

    @Test
    fun theIndexedPrimitivesHaveTheTrianglesOfTheLegacyGenerators() {
        for ((name, generators) in shapes) {
            val indexed = buildIndexedMesh(generators.second)
            if (name in newTextureCoords) {
                // the same surface, its quads perhaps split along the other diagonal, with new texture coordinates
                assertEquals(corners(written(generators.first, false)), corners(triangles(indexed, false)), "$name, indexed")
            } else {
                assertEquals(written(generators.first, true), triangles(indexed, true), "$name, indexed")
            }
        }
    }

    /** the shapes whose texture coordinates follow OpenRNDR's images now, unlike the legacy generators */
    private val newTextureCoords = setOf("box", "flipped box", "plane", "cylinder", "flipped cylinder", "tapered cylinder")

    /** the corners of [triangles] and the area they cover, which do not depend on how quads are split */
    private fun corners(triangles: List<String>): Pair<Set<String>, Long> {
        val corners = triangles.flatMap { it.split(" | ") }.toSet()
        val area = triangles.sumOf { t ->
            val p = t.split(" | ").map { c -> c.split(",").take(3).map { it.toDouble() / 1E6 }.let { Vector3(it[0], it[1], it[2]) } }
            (p[1] - p[0]).cross(p[2] - p[0]).length / 2.0
        }
        return corners to kotlin.math.round(area * 1E4).toLong()
    }

    @Test
    fun theTriangleBuilderStillWritesTheTrianglesOfTheLegacyGenerators() {
        assertEquals(written({ w -> legacySphere(16, 8, 1.0, false, w) }, true), triangles({ sphere(16, 8, 1.0) }, true))
        assertEquals(corners(written({ w -> legacyBox(1.0, 2.0, 3.0, 1, 1, 1, false, w) }, false)), corners(triangles({ box(1.0, 2.0, 3.0) }, false)))
        assertEquals(written({ w -> legacyDodecahedron(1.0, w) }, true), written({ w -> generateDodecahedron(1.0, w) }, true))
    }

    @Test
    fun buildMeshDataKeepsThePolygonsOfTheGenerators() {
        val ball = buildMeshData { sphere(16, 8, 1.0) }
        assertEquals(16 * 6, ball.polygons.count { it.positions.size == 4 })
        val pentagons = buildMeshData { dodecahedron(1.0) }
        assertEquals(12, pentagons.polygons.size)
        assertTrue(pentagons.polygons.all { it.positions.size == 5 })
        val bar = buildMeshData { extrudeShape(org.openrndr.shape.Rectangle(0.0, 0.0, 2.0, 1.0).shape, 3.0) }
        // four quads around and the two caps
        assertEquals(6, bar.polygons.count { it.positions.size == 4 })
        assertEquals(6, bar.polygons.size)
        val swept = buildMeshData {
            extrudeContourSteps(org.openrndr.shape.Circle(0.0, 0.0, 0.5).contour, org.openrndr.shape.Path3D.fromPoints(
                listOf(Vector3.ZERO, Vector3(0.0, 0.0, 2.0), Vector3(1.0, 0.0, 3.0)), false), 8, Vector3.UNIT_Y, 0.05)
        }
        assertTrue(swept.polygons.count { it.positions.size == 4 } > swept.polygons.size / 2)
        // still triangles for a group that concatenates builders, by the polygons it was handed
        val grouped = buildMeshData { group { sphere(8, 4, 1.0) } }
        assertEquals(8 * 2, grouped.polygons.count { it.positions.size == 4 })
    }

    @Test
    fun segmentedBoxesHaveTheSameSurfaceAndContinuousTextureCoordinates() {
        // the legacy generator gave every quad of a segmented plane a patch of the texture turned and shifted against
        // its neighbours, the indexed one spreads the texture continuously over the face
        val indexed = buildIndexedMesh { box(1.0, 2.0, 3.0, 2, 3, 4) }
        assertEquals(corners(written({ w -> legacyBox(1.0, 2.0, 3.0, 2, 3, 4, false, w) }, false)), corners(triangles(indexed, false)))
        // a quad per segment, two faces for each pair of axes
        assertEquals(2 * (2 * 3 + 2 * 4 + 3 * 4), indexed.polygons.size)
    }

    @Test
    fun aTextureSizeKeepsTheScaleOfTheTextureOnEveryFace() {
        // a box of 2 by 3 by 4 with a texture repeating every 0.5: every face spans its size over 0.5
        val box = buildIndexedMesh { box(2.0, 3.0, 4.0, textureSize = 0.5) }
        val d = box.vertexData
        for (face in box.polygons) {
            val p = face.positions.map { d.positions[it] }
            val t = face.textureCoords.map { d.textureCoords[it] }
            // along every edge of the face the texture coordinates change by the length of the edge over 0.5
            for (k in p.indices) {
                val edge = p[(k + 1) % 4].distanceTo(p[k])
                assertEquals(edge / 0.5, t[(k + 1) % 4].distanceTo(t[k]), 1E-9)
            }
        }
        // without, every face once
        val unit = buildIndexedMesh { box(2.0, 3.0, 4.0) }
        assertTrue(unit.vertexData.textureCoords.all { it.x in 0.0..1.0 && it.y in 0.0..1.0 })
    }

    @Test
    fun verticesAreSharedAndQuadsKept() {
        val ball = buildIndexedMesh { sphere(16, 8, 1.0) }
        // 16 meridians closing at 16 + 1 columns of vertices, 7 parallels, a vertex per side at each pole
        assertEquals(17 * 7 + 16 * 2, ball.vertexData.positions.size)
        assertEquals(16 * 6, ball.polygons.count { it.positions.size == 4 })
        assertEquals(16 * 2, ball.polygons.count { it.positions.size == 3 })
        val box = buildIndexedMesh { box() }
        assertEquals(6, box.polygons.size)
        assertEquals(24, box.vertexData.positions.size)
        val tube = buildIndexedMesh { cylinder(8, 1, 1.0, 1.0) }
        assertTrue(tube.polygons.all { it.positions.size == 4 })
        assertEquals(9 * 2, tube.vertexData.positions.size)
    }

    @Test
    fun aMirroringTransformKeepsTheWinding() {
        val mirrored = buildIndexedMesh {
            scale(-1.0, 1.0, 1.0)
            sphere(16, 8, 1.0)
        }
        val p = mirrored.vertexData.positions
        val volume = mirrored.triangulate().polygons.sumOf { t ->
            p[t.positions[0]].dot(p[t.positions[1]].cross(p[t.positions[2]])) / 6.0
        }
        assertTrue(volume > 3.0)
    }
}
