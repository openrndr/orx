package org.openrndr.extra.mesh.generators

import org.openrndr.extra.mesh.*
import org.openrndr.extra.meshgenerators.buildMeshData
import org.openrndr.extra.meshgenerators.box as boxTriangles

class MeshBuilder {
    val vertexData = MutableVertexData()
    val polygons = mutableListOf<IndexedPolygon>()
    val mesh = MutableMeshData(vertexData, polygons)
}

/**
 * A box centered at the origin as [MeshData], its triangles counterclockwise seen from outside, see
 * [org.openrndr.extra.meshgenerators.box] and [buildMeshData]
 *
 * @param width the size along the x-axis
 * @param height the size along the y-axis
 * @param depth the size along the z-axis
 */
fun box(width: Double = 1.0, height: Double = 1.0, depth: Double = 1.0): MeshData =
    buildMeshData { boxTriangles(width, height, depth) }
