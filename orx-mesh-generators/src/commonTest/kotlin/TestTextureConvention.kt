import org.openrndr.extra.mesh.MeshData
import org.openrndr.extra.meshgenerators.TriangleMeshBuilder
import org.openrndr.extra.meshgenerators.box
import org.openrndr.extra.meshgenerators.buildIndexedMesh
import org.openrndr.extra.meshgenerators.cylinder
import org.openrndr.extra.meshgenerators.extrudeShape
import org.openrndr.extra.meshgenerators.hemisphere
import org.openrndr.extra.meshgenerators.plane
import org.openrndr.extra.meshgenerators.sphere
import org.openrndr.extra.meshgenerators.taperedCylinder
import org.openrndr.math.Vector2
import org.openrndr.math.Vector3
import org.openrndr.shape.Circle
import org.openrndr.shape.Rectangle
import org.openrndr.shape.Shape
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The texture coordinates of the generators follow OpenRNDR's images, (0, 0) at the bottom left of an image: seen from
 * where a face points, u grows to the right and v up.
 */
class TestTextureConvention {
    /** per triangle with texture coordinates: its normal and the directions in which u and v grow */
    private class Gradient(val normal: Vector3, val u: Vector3, val v: Vector3)

    private fun gradients(vertices: List<Triple<Vector3, Vector3, Vector2>>): List<Gradient> =
        vertices.chunked(3).mapNotNull { (a, b, c) ->
            val e1 = b.first - a.first
            val e2 = c.first - a.first
            val d1 = b.third - a.third
            val d2 = c.third - a.third
            val det = d1.x * d2.y - d2.x * d1.y
            if (abs(det) < 1E-12) null
            else Gradient((a.second + b.second + c.second).normalized, (e1 * d2.y - e2 * d1.y) / det, (e2 * d1.x - e1 * d2.x) / det)
        }

    private fun written(builder: TriangleMeshBuilder.() -> Unit) =
        gradients(TriangleMeshBuilder().apply(builder).data.map { Triple(it.position, it.normal, it.texCoord) })

    private fun MeshData.gradients(): List<Gradient> {
        val d = vertexData
        return gradients(triangulate().polygons.flatMap { t ->
            (0 until 3).map { Triple(d.positions[t.positions[it]], d.normals[t.normals[it]], d.textureCoords[t.textureCoords[it]]) }
        })
    }

    @Test
    fun seenFromWhereAFacePointsUGrowsToTheRightAndVUp() {
        // u × v along the normal: not mirrored
        val generators: Map<String, TriangleMeshBuilder.() -> Unit> = mapOf(
            "sphere" to { sphere(16, 8, 1.0) },
            "hemisphere" to { hemisphere(16, 8, 1.0) },
            "box" to { box(1.0, 2.0, 3.0, 2, 2, 2) },
            "box with a texture size" to { box(1.0, 2.0, 3.0, textureSize = 0.3) },
            "inside-out box" to { box(1.0, 2.0, 3.0, flipNormals = true) },
            "plane" to { plane(Vector3.ZERO, Vector3.UNIT_X, Vector3.UNIT_Z, Vector3.UNIT_Y, 2.0, 1.0, 2, 3) },
            "cylinder" to { cylinder(16, 2, 1.0, 2.0) },
            "inside-out cylinder" to { cylinder(16, 2, 1.0, 2.0, flipNormals = true) },
            "tapered cylinder" to { taperedCylinder(16, 2, 1.0, 0.5, 2.0) },
            "extruded rectangle" to { extrudeShape(Rectangle(0.0, 0.0, 2.0, 1.0).shape, 1.0) },
            "extruded shape with a hole" to {
                extrudeShape(Shape(listOf(Rectangle(0.0, 0.0, 4.0, 4.0).contour, Circle(2.0, 2.0, 1.0).contour.reversed)), 1.0)
            },
        )
        for ((name, generator) in generators) {
            val gradients = written(generator)
            assertTrue(gradients.isNotEmpty(), name)
            assertTrue(gradients.all { it.u.cross(it.v).dot(it.normal) > 0.0 }, "$name is mirrored")
        }
    }

    @Test
    fun everyFaceOfABoxIsUprightSeenFromOutside() {
        // the normal of a face, the direction of u and of v, and the corner where both are 0
        val faces = listOf(
            Triple(Vector3.UNIT_X, -Vector3.UNIT_Z, Vector3.UNIT_Y),
            Triple(-Vector3.UNIT_X, Vector3.UNIT_Z, Vector3.UNIT_Y),
            Triple(Vector3.UNIT_Y, Vector3.UNIT_X, -Vector3.UNIT_Z),
            Triple(-Vector3.UNIT_Y, Vector3.UNIT_X, Vector3.UNIT_Z),
            Triple(Vector3.UNIT_Z, Vector3.UNIT_X, Vector3.UNIT_Y),
            Triple(-Vector3.UNIT_Z, -Vector3.UNIT_X, Vector3.UNIT_Y)
        )
        val size = Vector3(2.0, 3.0, 4.0)
        for (textureSize in listOf(null, 0.5)) {
            val box = buildIndexedMesh { box(size.x, size.y, size.z, textureSize = textureSize) }
            val d = box.vertexData
            for ((normal, u, v) in faces) {
                val face = box.polygons.single { d.normals[it.normals[0]].distanceTo(normal) < 1E-9 }
                val corners = face.positions.indices.map { d.positions[face.positions[it]] to d.textureCoords[face.textureCoords[it]] }
                // (0, 0) at the corner against u and against v, half the size from the middle of the face
                val origin = normal * (abs(normal.dot(size)) / 2) - u * (abs(u.dot(size)) / 2) - v * (abs(v.dot(size)) / 2)
                assertTrue(corners.single { it.second == Vector2.ZERO }.first.distanceTo(origin) < 1E-9, "$normal, $textureSize")
                // u and v at the far corner: the sizes over the texture size, or 1
                val far = corners.maxBy { it.second.x + it.second.y }
                val expected = Vector2(abs(u.dot(size)), abs(v.dot(size))) / (textureSize ?: 1.0)
                if (textureSize == null) assertEquals(Vector2.ONE, far.second) else assertTrue(far.second.distanceTo(expected) < 1E-9)
                assertTrue(far.first.distanceTo(origin + u * abs(u.dot(size)) + v * abs(v.dot(size))) < 1E-9, "$normal")
            }
        }
    }

    @Test
    fun aPlaneHasURightAndVAgainstForward() {
        // facing up, right along +x, forward along +z: u from 0 at x = -1 to 1 at x = 1, v from 0 at z = 0.5 to 1 at
        // z = -0.5
        val plane = buildIndexedMesh { plane(Vector3.ZERO, Vector3.UNIT_X, Vector3.UNIT_Z, Vector3.UNIT_Y, 2.0, 1.0) }
        val d = plane.vertexData
        for (i in d.positions.indices) {
            val p = d.positions[i]
            assertTrue(d.textureCoords[i].distanceTo(Vector2((p.x + 1.0) / 2.0, 0.5 - p.z)) < 1E-9, "at $p")
        }
        assertTrue(plane.gradients().all { it.u.cross(it.v).dot(Vector3.UNIT_Y) > 0.0 })
    }

    @Test
    fun aCylinderHasUAroundAndVAlongItsAxis() {
        val tube = buildIndexedMesh { cylinder(8, 2, 1.0, 2.0) }
        val d = tube.vertexData
        for (i in d.positions.indices) {
            val p = d.positions[i]
            assertEquals(p.z / 2.0, d.textureCoords[i].y, 1E-9)
        }
        // u grows with the angle about +z, from 0 on the x-axis
        assertTrue(tube.gradients().all { g -> g.u.dot(g.normal.cross(Vector3.UNIT_Z).let { -it }) > 0.0 })
    }
}
