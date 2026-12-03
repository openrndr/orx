package org.openrndr.extra.meshgenerators

import org.openrndr.color.ColorRGBa
import org.openrndr.extra.mesh.IndexedPolygon
import org.openrndr.extra.mesh.MeshData
import org.openrndr.extra.mesh.VertexData
import org.openrndr.math.Vector2
import org.openrndr.math.Vector3

/**
 * Converts what was written to this builder into [MeshData]: the polygons that generators handed over whole, like the
 * quads of spheres, boxes, cylinders and extrusions and the caps of extrusions with their holes, as polygons, the
 * other triangles as triangles; with equal
 * positions, normals, texture coordinates and colors shared, each attribute indexed on its own. Unlike the
 * [org.openrndr.draw.VertexBuffer] that [buildTriangleMesh] fills, the result can be welded, have its normals or
 * tangents estimated, be sampled or be transformed further with the functions of orx-mesh.
 *
 * @return a [MeshData] of polygons
 */
fun TriangleMeshBuilder.toMeshData(): MeshData {
    val positions = mutableMapOf<Vector3, Int>()
    val normals = mutableMapOf<Vector3, Int>()
    val textureCoords = mutableMapOf<Vector2, Int>()
    val colors = mutableMapOf<ColorRGBa, Int>()

    fun <T> MutableMap<T, Int>.index(value: T) = getOrPut(value) { size }

    fun polygon(vertices: List<TriangleMeshBuilder.VertexData>) = IndexedPolygon(
        positions = vertices.map { positions.index(it.position) },
        textureCoords = vertices.map { textureCoords.index(it.texCoord) },
        colors = vertices.map { colors.index(it.color) },
        normals = vertices.map { normals.index(it.normal) },
        tangents = emptyList(),
        bitangents = emptyList()
    )

    fun same(a: TriangleMeshBuilder.VertexData, b: TriangleMeshBuilder.VertexData) =
        a.position == b.position && a.normal == b.normal && a.texCoord == b.texCoord && a.color == b.color

    val count = data.size - data.size % 3
    val spans = polygonSpans.toMap()
    val faces = faceSpans.associateBy { it.start }
    val polygons = mutableListOf<IndexedPolygon>()
    var i = 0
    while (i < count) {
        val face = faces[i]
        if (face != null && face.end <= count) {
            for (loops in face.faces) {
                polygons += polygon(loops.first()).copy(holes = loops.drop(1).map { polygon(it) })
            }
            i = face.end
            continue
        }
        val corners = spans[i] ?: 3
        val end = i + 3 * (corners - 2)
        // the triangles of a polygon are a fan from its first corner, unless [data] was changed since
        val fan = corners > 3 && end <= count && (1 until corners - 2).all { k ->
            same(data[i + 3 * k], data[i]) && same(data[i + 3 * k + 1], data[i + 3 * k - 1])
        }
        if (fan) {
            polygons += polygon(listOf(data[i], data[i + 1]) + (0 until corners - 2).map { data[i + 3 * it + 2] })
            i = end
        } else {
            polygons += polygon(data.subList(i, i + 3))
            i += 3
        }
    }
    return MeshData(
        VertexData(
            positions = positions.keys.toList(),
            textureCoords = textureCoords.keys.toList(),
            colors = colors.keys.toList(),
            normals = normals.keys.toList()
        ),
        polygons
    )
}

/**
 * Builds a mesh with the functions of [TriangleMeshBuilder], like [buildTriangleMesh], but into [MeshData].
 *
 * @param builder a user function that adds 3D meshes
 * @return a [MeshData] of triangles, see [TriangleMeshBuilder.toMeshData]
 */
fun buildMeshData(builder: TriangleMeshBuilder.() -> Unit): MeshData = TriangleMeshBuilder().apply(builder).toMeshData()
