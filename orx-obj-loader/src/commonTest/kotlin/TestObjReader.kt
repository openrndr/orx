package org.openrndr.extra.objloader

import org.openrndr.color.ColorRGBa
import org.openrndr.extra.mesh.CompoundMeshData
import org.openrndr.extra.mesh.IndexedPolygon
import org.openrndr.extra.mesh.MeshData
import org.openrndr.extra.mesh.VertexData
import org.openrndr.math.Vector2
import org.openrndr.math.Vector3
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class TestObjReader {
    @Test
    fun `reads positions with and without a w component`() {
        val data = readObjMeshData(listOf("v 1 2 3", "v 4 5 6 1.0", "f 1 2 1")).vertexData
        assertEquals(listOf(Vector3(1.0, 2.0, 3.0), Vector3(4.0, 5.0, 6.0)), data.positions)
        assertTrue(data.colors.isEmpty())
    }

    @Test
    fun `reads vertex colors with and without alpha`() {
        val data = readObjMeshData(listOf("v 1 2 3 0.25 0.5 0.75", "v 4 5 6 0.25 0.5 0.75 0.5", "f 1 2 1")).vertexData
        assertEquals(listOf(Vector3(1.0, 2.0, 3.0), Vector3(4.0, 5.0, 6.0)), data.positions)
        assertEquals(listOf(ColorRGBa(0.25, 0.5, 0.75), ColorRGBa(0.25, 0.5, 0.75, 0.5)), data.colors)
    }

    @Test
    fun `reads normals followed by tangents and bitangents`() {
        val mesh = readObjMeshData(listOf("v 0 0 0", "v 1 0 0", "v 0 1 0", "vn 0 0 1 1 0 0 0 1 0", "f 1//1 2//1 3//1"))
        val data = mesh.vertexData
        assertEquals(listOf(Vector3.UNIT_Z), data.normals)
        assertEquals(listOf(Vector3.UNIT_X), data.tangents)
        assertEquals(listOf(Vector3.UNIT_Y), data.bitangents)
        val polygon = mesh.compounds.getValue("no-name").polygons.single()
        assertEquals(listOf(0, 0, 0), polygon.tangents)
        assertEquals(listOf(0, 0, 0), polygon.bitangents)
    }

    @Test
    fun `faces without normals get no tangents`() {
        val mesh = readObjMeshData(listOf("v 0 0 0", "v 1 0 0", "v 0 1 0", "vn 0 0 1 1 0 0 0 1 0", "f 1 2 3"))
        val polygon = mesh.compounds.getValue("no-name").polygons.single()
        assertTrue(polygon.normals.isEmpty())
        assertTrue(polygon.tangents.isEmpty())
        assertTrue(polygon.bitangents.isEmpty())
    }

    @Test
    fun `rejects vertices and normals with an unsupported number of components`() {
        assertFailsWith<IllegalStateException> { readObjMeshData(listOf("v 1 2")) }
        assertFailsWith<IllegalStateException> { readObjMeshData(listOf("v 1 2 3 4 5")) }
        assertFailsWith<IllegalStateException> { readObjMeshData(listOf("v 1 2 3 0.1 0.2 0.3 0.4 0.5")) }
        assertFailsWith<IllegalStateException> { readObjMeshData(listOf("vn 0 0 1 0")) }
    }

    @Test
    fun `reads back what toObj writes, colors and tangents included`() {
        val vertexData = VertexData(
            positions = listOf(Vector3(0.0, 0.0, 0.0), Vector3(1.0, 0.0, 0.0), Vector3(0.0, 1.0, 0.0)),
            textureCoords = listOf(Vector2(0.0, 0.0), Vector2(1.0, 0.0), Vector2(0.0, 1.0)),
            colors = listOf(ColorRGBa(1.0, 0.0, 0.0), ColorRGBa(0.0, 1.0, 0.0), ColorRGBa(0.0, 0.0, 1.0, 0.5)),
            normals = listOf(Vector3.UNIT_Z),
            tangents = listOf(Vector3.UNIT_X),
            bitangents = listOf(Vector3.UNIT_Y)
        )
        val polygon = IndexedPolygon(
            positions = listOf(0, 1, 2),
            textureCoords = listOf(0, 1, 2),
            colors = listOf(0, 1, 2),
            normals = listOf(0, 0, 0),
            tangents = listOf(0, 0, 0),
            bitangents = listOf(0, 0, 0)
        )
        val original = CompoundMeshData(vertexData, mapOf("triangle" to MeshData(vertexData, listOf(polygon))))

        val read = readObjMeshData(original.toObj().lines())

        assertEquals(vertexData.positions, read.vertexData.positions)
        assertEquals(vertexData.textureCoords, read.vertexData.textureCoords)
        assertEquals(vertexData.colors, read.vertexData.colors)
        assertEquals(vertexData.normals, read.vertexData.normals)
        assertEquals(vertexData.tangents, read.vertexData.tangents)
        assertEquals(vertexData.bitangents, read.vertexData.bitangents)
        assertEquals(setOf("triangle"), read.compounds.keys)
        assertEquals(listOf(polygon), read.compounds.getValue("triangle").polygons)
    }
}
