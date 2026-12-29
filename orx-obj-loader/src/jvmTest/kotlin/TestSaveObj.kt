package org.openrndr.extra.objloader

import org.openrndr.draw.BufferAlignment
import org.openrndr.draw.VertexBuffer
import org.openrndr.draw.VertexFormat
import org.openrndr.draw.vertexBuffer
import org.openrndr.draw.vertexFormat
import org.openrndr.extra.mesh.ICompoundMeshData
import org.openrndr.extra.mesh.toPolygons
import org.openrndr.extra.testing.AbstractApplicationTestFixture
import org.openrndr.math.Vector2
import org.openrndr.math.Vector3
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Saves vertex buffers of different layouts and reads the files back. All values are exact in 32-bit floats, so they
 * survive the trip through the GPU unchanged.
 */
class TestSaveObj : AbstractApplicationTestFixture() {
    private data class Corner(val position: Vector3, val normal: Vector3?, val textureCoord: Vector2?)

    /** the corners of the triangles of [mesh], in order */
    private fun corners(mesh: ICompoundMeshData) = mesh.triangulate().toPolygons().values.flatten().flatMap { p ->
        p.positions.indices.map { Corner(p.positions[it], p.normals.getOrNull(it), p.textureCoords.getOrNull(it)) }
    }

    /** a vertex buffer of [format] holding [vertices], each a list of values per element, placed at their offsets */
    private fun vertexBufferOf(format: VertexFormat, vararg vertices: List<List<Double>>): VertexBuffer {
        val bb = ByteBuffer.allocateDirect(vertices.size * format.size).order(ByteOrder.nativeOrder())
        vertices.forEachIndexed { v, values ->
            format.items.forEachIndexed { e, element ->
                values[e].forEachIndexed { c, x -> bb.putFloat(v * format.size + element.offset + c * 4, x.toFloat()) }
            }
        }
        bb.rewind()
        return vertexBuffer(format, vertices.size).apply { write(bb) }
    }

    private fun save(vertexBuffer: VertexBuffer): File {
        val file = File.createTempFile("orx-obj-loader-test", ".obj")
        file.deleteOnExit()
        vertexBuffer.saveOBJ(file.path)
        return file
    }

    private val quad = listOf(
        "v 0 0 0", "v 2 0 0", "v 2 1 0", "v 0 1 0",
        "vt 0 0", "vt 1 0", "vt 1 1", "vt 0 1",
        "vn 0 0 1",
        "f 1/1/1 2/2/1 3/3/1 4/4/1"
    )

    @Test
    fun `saves a buffer loaded with loadOBJasVertexBuffer, which is not padded`() {
        val vertexBuffer = loadOBJasVertexBuffer(quad)
        assertEquals(BufferAlignment.NONE, vertexBuffer.vertexFormat.alignment)

        val saved = readObjMeshData(save(vertexBuffer).readLines())

        // in the quad, position i has texture coordinate i
        val textureCoords = mapOf(
            Vector3(0.0, 0.0, 0.0) to Vector2(0.0, 0.0),
            Vector3(2.0, 0.0, 0.0) to Vector2(1.0, 0.0),
            Vector3(2.0, 1.0, 0.0) to Vector2(1.0, 1.0),
            Vector3(0.0, 1.0, 0.0) to Vector2(0.0, 1.0)
        )
        val savedCorners = corners(saved)
        assertEquals(6, savedCorners.size)
        assertEquals(savedCorners.map { Corner(it.position, Vector3.UNIT_Z, textureCoords[it.position]) }, savedCorners)
        assertEquals(4, saved.vertexData.positions.size)
        assertEquals(4, saved.vertexData.textureCoords.size)
        assertEquals(1, saved.vertexData.normals.size)
    }

    @Test
    fun `saves a padded std430 buffer like the ones of orx-mesh-generators`() {
        val format = vertexFormat(BufferAlignment.STD430) {
            position(3)
            normal(3)
            textureCoordinate(2)
            color(4)
        }
        val white = listOf(1.0, 1.0, 1.0, 1.0)
        val vertexBuffer = vertexBufferOf(
            format,
            listOf(listOf(0.0, 0.0, 0.0), listOf(0.0, 0.0, 1.0), listOf(0.0, 0.0), white),
            listOf(listOf(1.0, 0.0, 0.0), listOf(0.0, 0.0, 1.0), listOf(1.0, 0.0), white),
            listOf(listOf(0.0, 1.0, 0.0), listOf(0.0, 0.0, 1.0), listOf(0.0, 1.0), white)
        )

        val saved = readObjMeshData(save(vertexBuffer).readLines())

        assertEquals(
            listOf(
                Corner(Vector3(0.0, 0.0, 0.0), Vector3.UNIT_Z, Vector2(0.0, 0.0)),
                Corner(Vector3(1.0, 0.0, 0.0), Vector3.UNIT_Z, Vector2(1.0, 0.0)),
                Corner(Vector3(0.0, 1.0, 0.0), Vector3.UNIT_Z, Vector2(0.0, 1.0))
            ),
            corners(saved)
        )
    }

    @Test
    fun `saves a buffer with positions only`() {
        val vertexBuffer = vertexBufferOf(
            vertexFormat { position(3) },
            listOf(listOf(0.0, 0.0, 0.0)),
            listOf(listOf(1.0, 0.0, 0.0)),
            listOf(listOf(0.0, 1.0, 0.0))
        )

        val lines = save(vertexBuffer).readLines()

        assertFalse(lines.any { it.startsWith("vt") || it.startsWith("vn") })
        assertTrue("f 1 2 3" in lines)
        assertEquals(
            listOf(Vector3(0.0, 0.0, 0.0), Vector3(1.0, 0.0, 0.0), Vector3(0.0, 1.0, 0.0)),
            corners(readObjMeshData(lines)).map { it.position }
        )
    }

    @Test
    fun `loads normals with tangents into a buffer with tangent attributes, and saves it`() {
        val lines = listOf("v 0 0 0", "v 1 0 0", "v 0 1 0", "vn 0 0 1 1 0 0 0 1 0", "f 1//1 2//1 3//1")

        val vertexBuffer = loadOBJasVertexBuffer(lines)

        assertEquals(3, vertexBuffer.vertexCount)
        assertTrue(vertexBuffer.vertexFormat.hasAttribute("tangent"))
        assertTrue(vertexBuffer.vertexFormat.hasAttribute("bitangent"))
        // the buffer has texture coordinates, zero here, so only positions and normals are compared
        assertEquals(
            corners(readObjMeshData(lines)).map { it.position to it.normal },
            corners(readObjMeshData(save(vertexBuffer).readLines())).map { it.position to it.normal }
        )
    }
}
