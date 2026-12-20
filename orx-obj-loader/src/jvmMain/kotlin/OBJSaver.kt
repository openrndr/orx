package org.openrndr.extra.objloader

import org.openrndr.draw.VertexBuffer
import org.openrndr.draw.VertexElementType
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * An Ordered Map
 * containing Vec2 / Vec3 String representations.
 * Ensures no strings are duplicates by using a Map
 * and maintains their order by using a List.
 */
private class UniqueCoords {
    // Map pointing unique strings to their index.
    // We could just use `coords.indexOf(floats)` but using a map is faster.
    private val indices = mutableMapOf<String, Int>()

    // List containing unique Strings
    private val coords = mutableListOf<String>()

    /**
     * Adds strings only if they are not found yet in `coords`.
     * Returns the index of the received argument inside `coords`.
     */
    fun add(floats: String): Int {
        val index = indices[floats]
        return if (index == null) {
            coords.add(floats)
            val newIndex = coords.size
            indices[floats] = newIndex
            newIndex
        } else index
    }

    /**
     * Returns a valid .obj block representing `coords`.
     */
    fun toObjBlock(token: String) = coords.joinToString("\n$token ", "$token ", "\n")
}

private val floatTypes = setOf(
    VertexElementType.FLOAT32,
    VertexElementType.VECTOR2_FLOAT32,
    VertexElementType.VECTOR3_FLOAT32,
    VertexElementType.VECTOR4_FLOAT32
)

/**
 * Saves a VertexBuffer to a Wavefront OBJ file.
 * Writes the `position`, `normal` and `texCoord0` attributes, the last two only if the vertex format has them, and
 * treats every three vertices as a triangle. Faces use indices. Vertices, normals and texture coordinates are
 * deduplicated. Works with any layout of the vertex format, padded or not.
 */
fun VertexBuffer.saveOBJ(filePath: String) {
    val stride = vertexFormat.size
    val bb = ByteBuffer.allocateDirect(vertexCount * stride)
    bb.order(ByteOrder.nativeOrder())
    read(bb)

    val tokens = mapOf(
        "position" to "v",
        "normal" to "vn",
        "texCoord0" to "vt"
    )

    // the elements to write, read at their offsets so any padding between and after them is skipped
    val elements = vertexFormat.items.filter { it.attribute in tokens }
    require(elements.any { it.attribute == "position" }) { "vertex format has no position attribute" }
    elements.forEach {
        require(it.type in floatTypes) { "saveOBJ only supports float attributes, ${it.attribute} is ${it.type}" }
    }

    val indexMap = tokens.filterKeys { vertexFormat.hasAttribute(it) }.values.associateWith { UniqueCoords() }
    val vertexIndices = mutableListOf<String>()

    for (vertex in 0 until vertexCount) {
        val indices = elements.associate { element ->
            val token = tokens.getValue(element.attribute)
            val floats = List(element.type.componentCount) {
                bb.getFloat(vertex * stride + element.offset + it * 4)
            }.joinToString(" ")
            token to indexMap.getValue(token).add(floats)
        }
        val v = indices.getValue("v")
        val vt = indices["vt"]
        val vn = indices["vn"]
        vertexIndices.add(
            when {
                vn != null -> "$v/${vt ?: ""}/$vn"
                vt != null -> "$v/$vt"
                else -> "$v"
            }
        )
    }

    val f = File(filePath)
    f.bufferedWriter().use { writer ->
        writer.run {
            // Write header
            appendLine("# OPENRNDR")
            appendLine("# www.openrndr.org")
            appendLine("o " + f.name)

            // Write v, vn, vt blocks
            indexMap.forEach { (token, verts) ->
                appendLine(verts.toObjBlock(token))
            }

            // Write faces processing three vertices at a time
            vertexIndices.chunked(3) {
                appendLine("f ${it[0]} ${it[1]} ${it[2]}")
            }
        }
    }
}
