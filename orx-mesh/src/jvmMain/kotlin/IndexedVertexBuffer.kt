package org.openrndr.extra.mesh

import org.openrndr.color.ColorRGBa
import org.openrndr.draw.DrawPrimitive
import org.openrndr.draw.Drawer
import org.openrndr.draw.IndexBuffer
import org.openrndr.draw.IndexType
import org.openrndr.draw.VertexBuffer
import org.openrndr.draw.indexBuffer
import org.openrndr.draw.VertexElementType
import org.openrndr.draw.vertexBuffer
import org.openrndr.draw.vertexFormat
import org.openrndr.math.Vector2
import org.openrndr.math.Vector3
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * A mesh on the GPU: every vertex once in [vertexBuffer], the triangles by the indices of their corners in
 * [indexBuffer], see [toIndexedVertexBuffer]. Draw it with [Drawer.indexedVertexBuffer].
 */
class IndexedVertexBuffer(val vertexBuffer: VertexBuffer, val indexBuffer: IndexBuffer) : AutoCloseable {
    fun destroy() {
        vertexBuffer.destroy()
        indexBuffer.destroy()
    }

    override fun close() = destroy()
}

/**
 * Converts the mesh into an [IndexedVertexBuffer]: its vertices as [toFlatMeshData] shares them, each written once,
 * and its triangles as indices into them. It has the vertex format of [toVertexBuffer], with tangents and bitangents
 * when the mesh has them and normals; vertices without normals get those of the triangles around them averaged, by
 * their areas, without texture coordinates (0, 0), without colors white. Named attributes of one to four numbers follow
 * as in [toVertexBuffer], those of the triangles, [IIndexedPolygon.polygonAttributes], on vertices of their own.
 *
 * Where [toVertexBuffer] writes the three corners of every triangle, this writes a vertex that triangles share once,
 * which for a mesh of quads on a grid is about a sixth of the vertices.
 */
fun IMeshData.toIndexedVertexBuffer(): IndexedVertexBuffer {
    val flat = toFlatMeshData().polygonAttributesOnVertices()
    val n = flat.vertexCount
    val normals = flat.normals ?: FloatArray(n * 3).also { normals ->
        val p = flat.positions
        val t = flat.indices
        fun v(i: Int) = Vector3(p[i * 3].toDouble(), p[i * 3 + 1].toDouble(), p[i * 3 + 2].toDouble())
        val sums = Array(n) { Vector3.ZERO }
        for (f in 0 until flat.triangleCount) {
            val (a, b, c) = Triple(t[f * 3], t[f * 3 + 1], t[f * 3 + 2])
            val face = (v(b) - v(a)).cross(v(c) - v(a))
            sums[a] += face; sums[b] += face; sums[c] += face
        }
        for (i in 0 until n) {
            val s = sums[i].normalized
            normals[i * 3] = s.x.toFloat(); normals[i * 3 + 1] = s.y.toFloat(); normals[i * 3 + 2] = s.z.toFloat()
        }
    }
    val tangents = flat.tangents.takeIf { flat.normals != null }
    val extras = flat.attributes.keys.map { it to flat.attributeSize(it) }.filter { (_, size) -> size in 1..4 }
    val format = if (extras.isEmpty()) {
        if (tangents != null) objVertexFormatTangents else objVertexFormat
    } else vertexFormat {
        position(3)
        normal(3)
        textureCoordinate(2)
        color(4)
        if (tangents != null) {
            attribute("tangent", VertexElementType.VECTOR3_FLOAT32)
            attribute("bitangent", VertexElementType.VECTOR3_FLOAT32)
        }
        for ((name, size) in extras) attribute(name, floatType(size))
    }

    val vertices = vertexBuffer(format, n)
    vertices.put {
        for (i in 0 until n) {
            write(Vector3(flat.positions[i * 3].toDouble(), flat.positions[i * 3 + 1].toDouble(), flat.positions[i * 3 + 2].toDouble()))
            val normal = Vector3(normals[i * 3].toDouble(), normals[i * 3 + 1].toDouble(), normals[i * 3 + 2].toDouble())
            write(normal)
            write(flat.textureCoords?.let { Vector2(it[i * 2].toDouble(), it[i * 2 + 1].toDouble()) } ?: Vector2.ZERO)
            write(flat.colors?.let {
                ColorRGBa(it[i * 4].toDouble(), it[i * 4 + 1].toDouble(), it[i * 4 + 2].toDouble(), it[i * 4 + 3].toDouble())
            } ?: ColorRGBa.WHITE)
            if (tangents != null) {
                val tangent = Vector3(tangents[i * 4].toDouble(), tangents[i * 4 + 1].toDouble(), tangents[i * 4 + 2].toDouble())
                write(tangent)
                write(normal.cross(tangent) * tangents[i * 4 + 3].toDouble())
            }
            for ((name, size) in extras) {
                val a = flat.attributes.getValue(name)
                when (size) {
                    1 -> write(a[i])
                    2 -> write(a[i * 2], a[i * 2 + 1])
                    3 -> write(a[i * 3], a[i * 3 + 1], a[i * 3 + 2])
                    else -> write(a[i * 4], a[i * 4 + 1], a[i * 4 + 2], a[i * 4 + 3])
                }
            }
        }
    }
    vertices.shadow.destroy()

    val indices = indexBuffer(flat.indices.size, IndexType.INT32)
    val data = ByteBuffer.allocateDirect(flat.indices.size * 4).order(ByteOrder.nativeOrder())
    data.asIntBuffer().put(flat.indices)
    indices.write(data)
    return IndexedVertexBuffer(vertices, indices)
}

/**
 * this with the named values of its triangles as named attributes of their vertices, those of the vertices taking
 * precedence: a vertex for each of its vertices and the values of each triangle it is a corner of
 */
private fun FlatMeshData.polygonAttributesOnVertices(): FlatMeshData {
    val names = polygonAttributes.keys.filter { it !in attributes }
    if (names.isEmpty()) return this
    val sizes = names.map { polygonAttributeSize(it) }
    // a vertex by the one it was and the values of the triangle
    val made = LinkedHashMap<Pair<Int, List<Float>>, Int>()
    val indices = IntArray(indices.size) { c ->
        val t = c / 3
        val values = names.indices.flatMap { n -> polygonAttributes.getValue(names[n]).let { a -> List(sizes[n]) { a[t * sizes[n] + it] } } }
        made.getOrPut(indices[c] to values) { made.size }
    }
    val from = made.keys.map { it.first }
    fun FloatArray.spread(size: Int) = FloatArray(from.size * size) { this[from[it / size] * size + it % size] }
    val fromTriangles = names.withIndex().associate { (n, name) ->
        name to FloatArray(from.size * sizes[n]).also { a ->
            for ((key, i) in made) {
                val offset = sizes.take(n).sum()
                for (k in 0 until sizes[n]) a[i * sizes[n] + k] = key.second[offset + k]
            }
        }
    }
    return FlatMeshData(
        positions.spread(3), normals?.spread(3), textureCoords?.spread(2), colors?.spread(4), tangents?.spread(4), indices,
        attributes.mapValues { (name, a) -> a.spread(attributeSize(name)) } + fromTriangles, polygonAttributes, groups
    )
}

/**
 * Draws [mesh], see [toIndexedVertexBuffer].
 *
 * @param primitive the primitive to draw the indices as, triangles by default
 */
fun Drawer.indexedVertexBuffer(mesh: IndexedVertexBuffer, primitive: DrawPrimitive = DrawPrimitive.TRIANGLES) {
    vertexBuffer(mesh.indexBuffer, listOf(mesh.vertexBuffer), primitive)
}
