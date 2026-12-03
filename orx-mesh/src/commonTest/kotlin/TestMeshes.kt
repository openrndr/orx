import org.openrndr.extra.mesh.IMeshData
import org.openrndr.extra.mesh.IndexedPolygon
import org.openrndr.extra.mesh.MeshData
import org.openrndr.extra.mesh.VertexData
import org.openrndr.math.Vector2
import org.openrndr.math.Vector3
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** a cube of [size] about [at], of six quads counterclockwise seen from outside, with face normals and texture coordinates */
internal fun cube(size: Double, at: Vector3 = Vector3.ZERO): MeshData {
    val h = size / 2
    val positions = mutableListOf<Vector3>()
    val normals = mutableListOf<Vector3>()
    val textureCoords = listOf(Vector2(0.0, 0.0), Vector2(1.0, 0.0), Vector2(1.0, 1.0), Vector2(0.0, 1.0))
    val polygons = mutableListOf<IndexedPolygon>()
    for (axis in 0 until 3) for (sign in listOf(-1.0, 1.0)) {
        val n = Vector3(if (axis == 0) sign else 0.0, if (axis == 1) sign else 0.0, if (axis == 2) sign else 0.0)
        // two directions in the face such that u × v = n
        val u = Vector3(if (axis == 1) 1.0 else 0.0, if (axis == 2) 1.0 else 0.0, if (axis == 0) 1.0 else 0.0) * sign
        val v = n.cross(u)
        val start = positions.size
        for ((a, b) in listOf(-1.0 to -1.0, 1.0 to -1.0, 1.0 to 1.0, -1.0 to 1.0)) {
            positions += at + (n + u * a + v * b) * h
        }
        normals += n
        val p = List(4) { start + it }
        polygons += IndexedPolygon(p, List(4) { it }, emptyList(), List(4) { normals.size - 1 }, emptyList(), emptyList())
    }
    return MeshData(VertexData(positions, textureCoords, emptyList(), normals), polygons)
}

/** a sphere of [radius] of triangles counterclockwise seen from outside, sharing positions and their normals */
internal fun sphere(radius: Double, sides: Int = 32, segments: Int = 16): MeshData {
    val positions = mutableListOf<Vector3>()
    for (j in 0..segments) for (i in 0 until sides) {
        val theta = PI * j / segments
        val phi = 2 * PI * i / sides
        positions += Vector3(sin(theta) * cos(phi), cos(theta), sin(theta) * sin(phi)) * radius
    }
    fun at(i: Int, j: Int) = j * sides + i.mod(sides)
    val polygons = mutableListOf<IndexedPolygon>()
    fun triangle(a: Int, b: Int, c: Int) {
        polygons += IndexedPolygon(listOf(a, b, c), emptyList(), emptyList(), listOf(a, b, c), emptyList(), emptyList())
    }
    for (j in 0 until segments) for (i in 0 until sides) {
        val a = at(i, j); val b = at(i + 1, j); val c = at(i + 1, j + 1); val d = at(i, j + 1)
        if (j != 0) triangle(a, b, c)
        if (j != segments - 1) triangle(a, c, d)
    }
    return MeshData(VertexData(positions, normals = positions.map { it.normalized }), polygons)
}

/** the volume [mesh] closes, by the divergence theorem, its polygons counterclockwise seen from outside */
internal fun volume(mesh: IMeshData): Double {
    val p = mesh.vertexData.positions
    return mesh.triangulate().polygons.sumOf { t ->
        p[t.positions[0]].dot(p[t.positions[1]].cross(p[t.positions[2]])) / 6.0
    }
}

/** whether every polygon of [mesh] is wound counterclockwise about the normal at its first corner */
internal fun woundAlongNormals(mesh: IMeshData): Boolean {
    val p = mesh.vertexData.positions
    return mesh.triangulate().polygons.all { t ->
        val face = (p[t.positions[1]] - p[t.positions[0]]).cross(p[t.positions[2]] - p[t.positions[0]])
        face.dot(mesh.vertexData.normals[t.normals[0]]) >= -1e-12
    }
}
