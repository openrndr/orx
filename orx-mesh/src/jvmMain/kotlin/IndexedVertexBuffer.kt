package org.openrndr.extra.mesh

import org.openrndr.color.ColorRGBa
import org.openrndr.draw.DrawPrimitive
import org.openrndr.draw.Drawer
import org.openrndr.draw.IndexBuffer
import org.openrndr.draw.IndexType
import org.openrndr.draw.VertexBuffer
import org.openrndr.draw.indexBuffer
import org.openrndr.draw.vertexBuffer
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
 * their areas, without texture coordinates (0, 0), without colors white.
 *
 * Where [toVertexBuffer] writes the three corners of every triangle, this writes a vertex that triangles share once,
 * which for a mesh of quads on a grid is about a sixth of the vertices.
 */
fun IMeshData.toIndexedVertexBuffer(): IndexedVertexBuffer {
    val flat = toFlatMeshData()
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
    val format = if (tangents != null) objVertexFormatTangents else objVertexFormat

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
 * Draws [mesh], see [toIndexedVertexBuffer].
 *
 * @param primitive the primitive to draw the indices as, triangles by default
 */
fun Drawer.indexedVertexBuffer(mesh: IndexedVertexBuffer, primitive: DrawPrimitive = DrawPrimitive.TRIANGLES) {
    vertexBuffer(mesh.indexBuffer, listOf(mesh.vertexBuffer), primitive)
}
