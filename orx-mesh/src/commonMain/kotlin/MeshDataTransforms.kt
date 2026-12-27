package org.openrndr.extra.mesh

import org.openrndr.math.Matrix44
import org.openrndr.math.Vector2
import org.openrndr.math.Vector3

/**
 * Transforms the mesh by [transform]: positions as points, normals by the inverse transpose such that they stay
 * perpendicular to the surface under non-uniform scaling, tangents and bitangents as directions. Directions are
 * normalized again. A transform that mirrors (negative determinant) also reverses the winding of every polygon, so
 * the faces keep pointing the way their normals do.
 *
 * @param transform the transformation to apply
 * @return a new [MeshData] with the transformed vertex data
 */
fun IMeshData.transform(transform: Matrix44): MeshData {
    val normalTransform = transform.inversed.transposed

    fun point(v: Vector3): Vector3 {
        val p = transform * v.xyz1
        return p.xyz / p.w
    }

    fun direction(m: Matrix44, v: Vector3): Vector3 = (m * v.xyz0).xyz.normalized

    val vertexData = VertexData(
        positions = vertexData.positions.map(::point),
        textureCoords = vertexData.textureCoords,
        colors = vertexData.colors,
        normals = vertexData.normals.map { direction(normalTransform, it) },
        tangents = vertexData.tangents.map { direction(transform, it) },
        bitangents = vertexData.bitangents.map { direction(transform, it) },
        attributes = vertexData.attributes
    )
    val polygons = polygons.map { it as? IndexedPolygon ?: it.toIndexedPolygon() }
    return MeshData(vertexData, if (transform.determinant < 0.0) polygons.map { it.reversed() } else polygons)
}

/**
 * Joins all meshes into one, see [IMeshData.join].
 *
 * @return a [MeshData] with the polygons of all meshes, or an empty one for an empty list
 */
fun List<IMeshData>.join(): MeshData =
    if (isEmpty()) MeshData(VertexData(), emptyList()) else drop(1).fold(first()) { a, b -> a.join(b) }.toMeshData()

/**
 * Replaces the texture coordinates of the mesh with a planar projection: a position `p` maps to
 * `((p - origin) · u, (p - origin) · v)`, so the lengths of [u] and [v] set the scale of the texture.
 *
 * @param u the direction of the first texture coordinate, its length the number of repeats per unit
 * @param v the direction of the second texture coordinate, its length the number of repeats per unit
 * @param origin the position that maps to (0, 0)
 * @return a new [MeshData] with one texture coordinate per position
 */
fun IMeshData.withPlanarTextureCoords(u: Vector3, v: Vector3, origin: Vector3 = Vector3.ZERO): MeshData {
    val textureCoords = vertexData.positions.map { (it - origin).let { d -> Vector2(d.dot(u), d.dot(v)) } }
    val vertexData = vertexData.toVertexData().let {
        VertexData(it.positions, textureCoords, it.colors, it.normals, it.tangents, it.bitangents, it.attributes)
    }
    fun IndexedPolygon.planar(): IndexedPolygon = copy(textureCoords = positions, holes = holes.map { it.planar() })
    return MeshData(vertexData, polygons.map { it.toIndexedPolygon().planar() })
}

internal fun IIndexedPolygon.toIndexedPolygon(): IndexedPolygon = this as? IndexedPolygon
    ?: IndexedPolygon(positions, textureCoords, colors, normals, tangents, bitangents, holes.map { it.toIndexedPolygon() }, group, attributes, polygonAttributes)

/** the polygon with its vertices in the opposite order, which reverses its winding */
internal fun IndexedPolygon.reversed(): IndexedPolygon = IndexedPolygon(
    positions.reversed(),
    textureCoords.reversed(),
    colors.reversed(),
    normals.reversed(),
    tangents.reversed(),
    bitangents.reversed(),
    holes.map { it.reversed() },
    group,
    attributes.mapValues { it.value.reversed() },
    polygonAttributes
)

/**
 * Maps every texture coordinate of the mesh by [transform], for example to scale, offset or rotate the texture.
 *
 * @return a new [MeshData] with the mapped texture coordinates and the same polygons
 */
fun IMeshData.mapTextureCoords(transform: (Vector2) -> Vector2): MeshData {
    val d = vertexData
    return MeshData(
        VertexData(d.positions, d.textureCoords.map(transform), d.colors, d.normals, d.tangents, d.bitangents, d.attributes),
        polygons.map { it as? IndexedPolygon ?: it.toIndexedPolygon() }
    )
}

/**
 * Scales the texture coordinates of the mesh by [scale], which repeats a texture [scale] times where it wraps.
 *
 * @return a new [MeshData] with the scaled texture coordinates
 */
fun IMeshData.scaleTextureCoords(scale: Vector2): MeshData = mapTextureCoords { it * scale }

/** see [scaleTextureCoords] */
fun IMeshData.scaleTextureCoords(scale: Double): MeshData = scaleTextureCoords(Vector2(scale, scale))
