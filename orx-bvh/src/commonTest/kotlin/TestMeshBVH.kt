import org.openrndr.extra.bvh.Ray3D
import org.openrndr.extra.bvh.bvh
import org.openrndr.extra.mesh.IndexedPolygon
import org.openrndr.extra.mesh.MeshData
import org.openrndr.extra.mesh.VertexData
import org.openrndr.math.Vector3
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TestMeshBVH {
    private val random = Random(11)

    private fun randomVector(scale: Double) =
        Vector3(random.nextDouble(-scale, scale), random.nextDouble(-scale, scale), random.nextDouble(-scale, scale))

    private fun triangle(vararg i: Int, normals: Boolean = false) =
        IndexedPolygon(i.toList(), emptyList(), emptyList(), if (normals) i.toList() else emptyList(), emptyList(), emptyList())

    /** a cube of side 1 around the origin, of quads with outward winding */
    private val cube = run {
        val p = List(8) { Vector3(if (it and 1 == 0) -0.5 else 0.5, if (it and 2 == 0) -0.5 else 0.5, if (it and 4 == 0) -0.5 else 0.5) }
        val faces = listOf(
            listOf(0, 2, 3, 1), listOf(4, 5, 7, 6), listOf(0, 1, 5, 4),
            listOf(2, 6, 7, 3), listOf(0, 4, 6, 2), listOf(1, 3, 7, 5)
        )
        MeshData(VertexData(positions = p), faces.map { IndexedPolygon(it, emptyList(), emptyList(), emptyList(), emptyList(), emptyList()) })
    }

    /** a sphere of radius 1 with normals */
    private val sphere = run {
        val sides = 24
        val segments = 12
        val positions = mutableListOf<Vector3>()
        for (j in 0..segments) for (i in 0 until sides) {
            val theta = PI * j / segments
            val phi = 2 * PI * i / sides
            positions.add(Vector3(sin(theta) * cos(phi), cos(theta), sin(theta) * sin(phi)))
        }
        val polygons = mutableListOf<IndexedPolygon>()
        for (j in 0 until segments) for (i in 0 until sides) {
            val a = j * sides + i
            val b = j * sides + (i + 1) % sides
            val c = a + sides
            val d = b + sides
            if (j != 0) polygons.add(triangle(a, b, c, normals = true))
            if (j != segments - 1) polygons.add(triangle(b, d, c, normals = true))
        }
        MeshData(VertexData(positions = positions, normals = positions), polygons)
    }

    /** all hits of a ray on the triangles of a mesh, by brute force */
    private fun bruteHits(mesh: MeshData, ray: Ray3D): List<Double> =
        mesh.triangulate().polygons.mapNotNull { t ->
            val (a, b, c) = t.positions.map { mesh.vertexData.positions[it] }
            val n = (b - a).cross(c - a)
            val denominator = n.dot(ray.direction)
            if (abs(denominator) < 1E-12) return@mapNotNull null
            val s = n.dot(a - ray.origin) / denominator
            if (s < 0.0) return@mapNotNull null
            val p = ray.at(s)
            val inside = listOf(a to b, b to c, c to a).all { (u, v) -> (v - u).cross(p - u).dot(n) >= -1E-12 }
            if (inside) s else null
        }.sorted()

    @Test
    fun `rays on a cube and a sphere agree with brute force`() {
        for (mesh in listOf(cube, sphere)) {
            val bvh = mesh.bvh()
            repeat(300) {
                val ray = Ray3D(randomVector(3.0), randomVector(1.0))
                val expected = bruteHits(mesh, ray)
                val hit = bvh.intersect(ray)
                if (expected.isEmpty()) {
                    assertNull(hit)
                } else {
                    assertNotNull(hit)
                    assertEquals(expected.first(), hit.distance, 1E-9)
                    assertTrue(hit.position.distanceTo(ray.at(hit.distance)) < 1E-9)
                    assertEquals(1.0, hit.barycentric.x + hit.barycentric.y + hit.barycentric.z, 1E-9)
                }
                assertEquals(expected.size, bvh.intersectAll(ray).size)
            }
        }
    }

    @Test
    fun `hits on the sphere carry interpolated normals`() {
        val hit = sphere.bvh().intersect(Ray3D(Vector3(0.1, 0.2, 5.0), Vector3(0.0, 0.0, -1.0)))
        assertNotNull(hit)
        val normal = hit.normal
        assertNotNull(normal)
        assertTrue(normal.dot(hit.position.normalized) > 0.99)
        assertTrue(hit.faceNormal.dot(Vector3(0.0, 0.0, 1.0)) > 0.9)
        assertNull(cube.bvh().intersect(Ray3D(Vector3(0.1, 0.2, 5.0), Vector3(0.0, 0.0, -1.0)))?.normal)
    }

    @Test
    fun `closest points agree with brute force`() {
        val bvh = sphere.bvh()
        val triangles = sphere.triangulate().polygons
        repeat(200) {
            val p = randomVector(3.0)
            // brute force by dense sampling of every triangle, an upper bound close to the distance
            val sampled = triangles.minOf { t ->
                val (a, b, c) = t.positions.map { sphere.vertexData.positions[it] }
                var best = Double.POSITIVE_INFINITY
                for (i in 0..20) for (j in 0..20 - i) {
                    val q = a * (1.0 - (i + j) / 20.0) + b * (i / 20.0) + c * (j / 20.0)
                    best = minOf(best, q.distanceTo(p))
                }
                best
            }
            val closest = bvh.closestPoint(p)
            assertNotNull(closest)
            assertTrue(closest.distance <= sampled + 1E-12)
            assertTrue(closest.distance >= sampled - 0.02)
            assertEquals(closest.distance, closest.position.distanceTo(p), 1E-9)
        }
    }

    @Test
    fun `points inside and outside`() {
        val cubeBvh = cube.bvh()
        val sphereBvh = sphere.bvh()
        repeat(500) {
            val p = randomVector(1.2)
            val inCube = abs(p.x) < 0.5 && abs(p.y) < 0.5 && abs(p.z) < 0.5
            val margin = minOf(abs(abs(p.x) - 0.5), abs(abs(p.y) - 0.5), abs(abs(p.z) - 0.5))
            if (margin > 1E-6) assertEquals(inCube, cubeBvh.contains(p), "$p")
            // the polygonal sphere lies between radius cos(pi/12) and 1
            if (p.length < 0.95) assertTrue(sphereBvh.contains(p), "$p")
            if (p.length > 1.0) assertFalse(sphereBvh.contains(p), "$p")
        }
        assertTrue(cubeBvh.contains(Vector3.ZERO))
    }
}
