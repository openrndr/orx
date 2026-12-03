package org.openrndr.extra.mesh

import org.openrndr.color.ColorRGBa
import org.openrndr.math.Vector2
import org.openrndr.math.Vector3

/**
 * Triangles as flat arrays, the layout that GPU buffers, solvers and file formats such as glTF use: one index per
 * vertex shared by all its attributes, where [IMeshData] indexes every attribute on its own.
 *
 * @property positions three floats per vertex
 * @property normals three floats per vertex, or null
 * @property textureCoords two floats per vertex, or null
 * @property colors four floats per vertex (r, g, b, alpha), or null
 * @property tangents four floats per vertex: the tangent and in w the handedness of the bitangent, 1 or -1, such that
 * the bitangent is `cross(normal, tangent) * w`; or null
 * @property indices three indices per triangle
 */
class FlatMeshData(
    val positions: FloatArray,
    val normals: FloatArray? = null,
    val textureCoords: FloatArray? = null,
    val colors: FloatArray? = null,
    val tangents: FloatArray? = null,
    val indices: IntArray = IntArray(positions.size / 3) { it }
) {
    init {
        require(positions.size % 3 == 0) { "positions must have three floats per vertex" }
        require(normals == null || normals.size == positions.size) { "normals must have three floats per vertex" }
        require(textureCoords == null || textureCoords.size == vertexCount * 2) { "texture coordinates must have two floats per vertex" }
        require(colors == null || colors.size == vertexCount * 4) { "colors must have four floats per vertex" }
        require(tangents == null || tangents.size == vertexCount * 4) { "tangents must have four floats per vertex" }
        require(indices.size % 3 == 0) { "indices must have three indices per triangle" }
    }

    /** the number of vertices */
    val vertexCount: Int get() = positions.size / 3

    /** the number of triangles */
    val triangleCount: Int get() = indices.size / 3

    /**
     * Converts to [MeshData], with one entry per vertex in every attribute list that is present, and bitangents
     * from the normals and the tangents with their handedness when both are present.
     */
    fun toMeshData(): MeshData {
        fun v3(a: FloatArray, i: Int) = Vector3(a[i * 3].toDouble(), a[i * 3 + 1].toDouble(), a[i * 3 + 2].toDouble())
        val positions = List(vertexCount) { v3(positions, it) }
        val normals = normals?.let { n -> List(vertexCount) { v3(n, it) } } ?: emptyList()
        val textureCoords = textureCoords?.let { t ->
            List(vertexCount) { Vector2(t[it * 2].toDouble(), t[it * 2 + 1].toDouble()) }
        } ?: emptyList()
        val colors = colors?.let { c ->
            List(vertexCount) {
                ColorRGBa(c[it * 4].toDouble(), c[it * 4 + 1].toDouble(), c[it * 4 + 2].toDouble(), c[it * 4 + 3].toDouble())
            }
        } ?: emptyList()
        val tangents = tangents?.let { t ->
            List(vertexCount) { Vector3(t[it * 4].toDouble(), t[it * 4 + 1].toDouble(), t[it * 4 + 2].toDouble()) }
        } ?: emptyList()
        val bitangents = if (tangents.isNotEmpty() && normals.isNotEmpty()) {
            List(vertexCount) { normals[it].cross(tangents[it]) * this.tangents!![it * 4 + 3].toDouble() }
        } else emptyList()

        val polygons = List(triangleCount) { t ->
            val p = listOf(indices[t * 3], indices[t * 3 + 1], indices[t * 3 + 2])
            IndexedPolygon(
                positions = p,
                textureCoords = if (textureCoords.isNotEmpty()) p else emptyList(),
                colors = if (colors.isNotEmpty()) p else emptyList(),
                normals = if (normals.isNotEmpty()) p else emptyList(),
                tangents = if (tangents.isNotEmpty()) p else emptyList(),
                bitangents = if (bitangents.isNotEmpty()) p else emptyList()
            )
        }
        return MeshData(VertexData(positions, textureCoords, colors, normals, tangents, bitangents), polygons)
    }
}

/**
 * Converts the mesh to [FlatMeshData]: triangulated, with one vertex for every distinct combination of attribute
 * indices the polygons use, so vertices that share all their attributes stay shared. An attribute is only included
 * when every polygon has it. The handedness in w of the tangents is that of the bitangents if the mesh has them and
 * normals, otherwise 1.
 */
fun IMeshData.toFlatMeshData(): FlatMeshData {
    val triangles = triangulate().polygons
    val hasNormals = triangles.isNotEmpty() && triangles.all { it.normals.size == it.positions.size }
    val hasTextureCoords = triangles.isNotEmpty() && triangles.all { it.textureCoords.size == it.positions.size }
    val hasColors = triangles.isNotEmpty() && triangles.all { it.colors.size == it.positions.size }
    val hasTangents = triangles.isNotEmpty() && triangles.all { it.tangents.size == it.positions.size }
    val hasBitangents = hasTangents && hasNormals && triangles.all { it.bitangents.size == it.positions.size }

    // every attribute indexed as the positions are, as IndexedMeshBuilder makes them: the vertices are the positions
    val unified = vertexData.let { d ->
        (!hasNormals || d.normals.size == d.positions.size) &&
            (!hasTextureCoords || d.textureCoords.size == d.positions.size) &&
            (!hasColors || d.colors.size == d.positions.size) &&
            (!hasTangents || d.tangents.size == d.positions.size) &&
            (!hasBitangents || d.bitangents.size == d.positions.size)
    } && triangles.all { t ->
        val p = t.positions
        (!hasNormals || t.normals === p || t.normals == p) && (!hasTextureCoords || t.textureCoords === p || t.textureCoords == p) &&
            (!hasColors || t.colors === p || t.colors == p) && (!hasTangents || t.tangents === p || t.tangents == p) &&
            (!hasBitangents || t.bitangents === p || t.bitangents == p)
    }
    if (unified) {
        val d = vertexData
        val count = d.positions.size
        fun floats(size: Int, put: (FloatArray, Int) -> Unit) = FloatArray(count * size).also { a ->
            for (i in 0 until count) put(a, i)
        }
        return FlatMeshData(
            positions = floats(3) { a, i -> val v = d.positions[i]; a[i * 3] = v.x.toFloat(); a[i * 3 + 1] = v.y.toFloat(); a[i * 3 + 2] = v.z.toFloat() },
            normals = if (hasNormals) floats(3) { a, i -> val v = d.normals[i]; a[i * 3] = v.x.toFloat(); a[i * 3 + 1] = v.y.toFloat(); a[i * 3 + 2] = v.z.toFloat() } else null,
            textureCoords = if (hasTextureCoords) floats(2) { a, i -> val v = d.textureCoords[i]; a[i * 2] = v.x.toFloat(); a[i * 2 + 1] = v.y.toFloat() } else null,
            colors = if (hasColors) floats(4) { a, i ->
                val c = d.colors[i]; a[i * 4] = c.r.toFloat(); a[i * 4 + 1] = c.g.toFloat(); a[i * 4 + 2] = c.b.toFloat(); a[i * 4 + 3] = c.alpha.toFloat()
            } else null,
            tangents = if (hasTangents) floats(4) { a, i ->
                val t = d.tangents[i]
                val w = if (hasBitangents && d.normals[i].cross(t).dot(d.bitangents[i]) < 0.0) -1.0f else 1.0f
                a[i * 4] = t.x.toFloat(); a[i * 4 + 1] = t.y.toFloat(); a[i * 4 + 2] = t.z.toFloat(); a[i * 4 + 3] = w
            } else null,
            indices = IntArray(triangles.size * 3) { triangles[it / 3].positions[it % 3] }
        )
    }

    data class Key(val p: Int, val t: Int, val c: Int, val n: Int, val tg: Int, val b: Int)

    val vertices = mutableMapOf<Key, Int>()
    val indices = IntArray(triangles.size * 3)
    for ((f, triangle) in triangles.withIndex()) {
        for (k in 0 until 3) {
            val key = Key(
                triangle.positions[k],
                if (hasTextureCoords) triangle.textureCoords[k] else -1,
                if (hasColors) triangle.colors[k] else -1,
                if (hasNormals) triangle.normals[k] else -1,
                if (hasTangents) triangle.tangents[k] else -1,
                if (hasBitangents) triangle.bitangents[k] else -1
            )
            indices[f * 3 + k] = vertices.getOrPut(key) { vertices.size }
        }
    }

    val count = vertices.size
    val positions = FloatArray(count * 3)
    val normals = if (hasNormals) FloatArray(count * 3) else null
    val textureCoords = if (hasTextureCoords) FloatArray(count * 2) else null
    val colors = if (hasColors) FloatArray(count * 4) else null
    val tangents = if (hasTangents) FloatArray(count * 4) else null

    fun FloatArray.put3(i: Int, v: Vector3) {
        this[i * 3] = v.x.toFloat(); this[i * 3 + 1] = v.y.toFloat(); this[i * 3 + 2] = v.z.toFloat()
    }

    for ((key, i) in vertices) {
        positions.put3(i, vertexData.positions[key.p])
        normals?.put3(i, vertexData.normals[key.n])
        textureCoords?.let {
            val t = vertexData.textureCoords[key.t]
            it[i * 2] = t.x.toFloat(); it[i * 2 + 1] = t.y.toFloat()
        }
        colors?.let {
            val c = vertexData.colors[key.c]
            it[i * 4] = c.r.toFloat(); it[i * 4 + 1] = c.g.toFloat(); it[i * 4 + 2] = c.b.toFloat(); it[i * 4 + 3] = c.alpha.toFloat()
        }
        tangents?.let {
            val t = vertexData.tangents[key.tg]
            val w = if (hasBitangents) {
                val n = vertexData.normals[key.n]
                if (n.cross(t).dot(vertexData.bitangents[key.b]) < 0.0) -1.0f else 1.0f
            } else 1.0f
            it[i * 4] = t.x.toFloat(); it[i * 4 + 1] = t.y.toFloat(); it[i * 4 + 2] = t.z.toFloat(); it[i * 4 + 3] = w
        }
    }
    return FlatMeshData(positions, normals, textureCoords, colors, tangents, indices)
}
