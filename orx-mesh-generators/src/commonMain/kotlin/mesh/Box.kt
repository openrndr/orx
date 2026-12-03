package org.openrndr.extra.mesh.generators

import org.openrndr.extra.mesh.*
import org.openrndr.extra.meshgenerators.box as boxPolygons
import org.openrndr.extra.meshgenerators.buildIndexedMesh
import org.openrndr.extra.meshgenerators.cylinder as cylinderPolygons
import org.openrndr.extra.meshgenerators.sphere as spherePolygons

class MeshBuilder {
    val vertexData = MutableVertexData()
    val polygons = mutableListOf<IndexedPolygon>()
    val mesh = MutableMeshData(vertexData, polygons)
}

/**
 * A box centered at the origin as [MeshData]: six quads, or grids of them, counterclockwise seen from outside, see
 * [org.openrndr.extra.meshgenerators.box] of [org.openrndr.extra.meshgenerators.IndexedMeshBuilder]
 *
 * @param width the size along the x-axis
 * @param height the size along the y-axis
 * @param depth the size along the z-axis
 * @param textureSize the size of one repeat of the texture, so that it keeps its scale on boxes of any size
 */
fun box(
    width: Double = 1.0,
    height: Double = 1.0,
    depth: Double = 1.0,
    widthSegments: Int = 1,
    heightSegments: Int = 1,
    depthSegments: Int = 1,
    textureSize: Double? = null
): MeshData = buildIndexedMesh {
    boxPolygons(width, height, depth, widthSegments, heightSegments, depthSegments, textureSize = textureSize)
}

/**
 * A sphere centered at the origin as [MeshData], its poles on the y-axis: rows of quads with triangles at the poles,
 * see [org.openrndr.extra.meshgenerators.sphere] of [org.openrndr.extra.meshgenerators.IndexedMeshBuilder]
 *
 * @param sides the number of steps around its axis
 * @param segments the number of steps from pole to pole
 * @param radius the radius
 */
fun sphere(sides: Int = 32, segments: Int = 16, radius: Double = 1.0): MeshData =
    buildIndexedMesh { spherePolygons(sides, segments, radius) }

/**
 * A cylinder along the z-axis as [MeshData], open at its ends: a grid of quads, see
 * [org.openrndr.extra.meshgenerators.cylinder] of [org.openrndr.extra.meshgenerators.IndexedMeshBuilder]
 *
 * @param sides the number of sides
 * @param segments the number of segments along the z-axis
 * @param radius the radius
 * @param length the length
 * @param center centers it on the xy-plane if true
 */
fun cylinder(sides: Int = 32, segments: Int = 1, radius: Double = 1.0, length: Double = 1.0, center: Boolean = false): MeshData =
    buildIndexedMesh { cylinderPolygons(sides, segments, radius, length, center = center) }
