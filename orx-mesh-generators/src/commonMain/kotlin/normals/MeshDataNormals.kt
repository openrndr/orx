package org.openrndr.extra.meshgenerators.normals

import org.openrndr.extra.mesh.IIndexedPolygon
import org.openrndr.extra.mesh.IMeshData
import org.openrndr.extra.mesh.IndexedPolygon
import org.openrndr.extra.mesh.MeshData
import org.openrndr.extra.mesh.VertexData
import org.openrndr.math.Vector3

/**
 * Estimate per-vertex normals
 */
fun IMeshData.estimateNormals(): MeshData {
    val normals = MutableList(vertexData.positions.size) { Vector3.ZERO }

    for (polygon in polygons) {
        val normal = polygon.normal(vertexData)
        for (loop in listOf(polygon) + polygon.holes) {
            for (p in loop.positions) {
                normals[p] += normal
            }
        }
    }

    for (i in normals.indices) {
        normals[i] = normals[i].normalized
    }

    return MeshData(
        VertexData(
            vertexData.positions,
            vertexData.textureCoords,
            vertexData.colors,
            normals,
            vertexData.tangents,
            vertexData.bitangents,
            vertexData.attributes
        ),
        polygons.map { it.withNormals { loop -> loop.positions } })
}

/**
 * Assign vertex normals based on face normals
 */
fun IMeshData.assignFaceNormals(): MeshData {
    val normals = MutableList(polygons.size) { Vector3.ZERO }

    for (i in polygons.indices) {
        normals[i] = polygons[i].normal(vertexData)
    }

    return MeshData(
        VertexData(
            vertexData.positions,
            vertexData.textureCoords,
            vertexData.colors,
            normals,
            vertexData.tangents,
            vertexData.bitangents,
            vertexData.attributes
        ),
        polygons.mapIndexed { index, it -> it.withNormals { loop -> loop.positions.map { index } } })
}

/** the polygon and its holes with the normal indices of [normals] of each loop */
private fun IIndexedPolygon.withNormals(normals: (IIndexedPolygon) -> List<Int>): IndexedPolygon = IndexedPolygon(
    positions, textureCoords, colors, normals(this), tangents, bitangents,
    holes.map { it.withNormals(normals) },
    group, attributes, polygonAttributes
)
