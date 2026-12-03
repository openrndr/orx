package org.openrndr.extra.meshgenerators

import org.openrndr.color.ColorRGBa
import org.openrndr.extra.mesh.IndexedPolygon
import org.openrndr.extra.mesh.MeshData
import org.openrndr.extra.mesh.VertexData
import org.openrndr.math.Vector2
import org.openrndr.math.Vector3

/**
 * Converts the triangles written to this builder into [MeshData]: one [IndexedPolygon] per triangle, with equal
 * positions, normals, texture coordinates and colors shared, each attribute indexed on its own. Unlike the
 * [org.openrndr.draw.VertexBuffer] that [buildTriangleMesh] fills, the result can be welded, have its normals or
 * tangents estimated, be sampled or be transformed further with the functions of orx-mesh.
 *
 * @return a [MeshData] of triangles
 */
fun TriangleMeshBuilder.toMeshData(): MeshData {
    val positions = mutableMapOf<Vector3, Int>()
    val normals = mutableMapOf<Vector3, Int>()
    val textureCoords = mutableMapOf<Vector2, Int>()
    val colors = mutableMapOf<ColorRGBa, Int>()

    fun <T> MutableMap<T, Int>.index(value: T) = getOrPut(value) { size }

    val count = data.size - data.size % 3
    val polygons = List(count / 3) { t ->
        val vertices = data.subList(t * 3, t * 3 + 3)
        IndexedPolygon(
            positions = vertices.map { positions.index(it.position) },
            textureCoords = vertices.map { textureCoords.index(it.texCoord) },
            colors = vertices.map { colors.index(it.color) },
            normals = vertices.map { normals.index(it.normal) },
            tangents = emptyList(),
            bitangents = emptyList()
        )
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
