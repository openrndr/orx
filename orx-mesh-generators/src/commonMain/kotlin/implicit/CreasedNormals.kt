package org.openrndr.extra.meshgenerators.implicit

import org.openrndr.extra.mesh.IMeshData
import org.openrndr.extra.mesh.IndexedPolygon
import org.openrndr.extra.mesh.MeshData
import org.openrndr.extra.mesh.VertexData
import org.openrndr.math.Vector2
import org.openrndr.math.Vector3
import kotlin.math.PI
import kotlin.math.cos

/**
 * The mesh, triangulated, with a normal at every corner of every triangle: those of the faces around its position
 * that turn from its own face by less than [crease] degrees, by their areas. A sharp edge is shaded sharp, a curve
 * smooth. The positions stay shared by the triangles around them, so that the mesh stays closed where it was; its
 * tangents and bitangents are left out, as they no longer fit the normals.
 */
fun IMeshData.creasedNormals(crease: Double = 40.0): MeshData {
    val mesh = triangulate()
    val positions = mesh.vertexData.positions
    val polygons = mesh.polygons
    val faces = polygons.map { t ->
        val a = positions[t.positions[0]]; val b = positions[t.positions[1]]; val c = positions[t.positions[2]]
        (b - a).cross(c - a)
    }
    val around = Array(positions.size) { ArrayList<Int>(6) }
    for ((f, t) in polygons.withIndex()) for (k in 0 until 3) around[t.positions[k]] += f
    val cosine = cos(crease * PI / 180.0)
    val normals = ArrayList<Vector3>(polygons.size * 3)
    val result = polygons.mapIndexed { f, t ->
        val own = faces[f].let { if (it.length > 1e-20) it.normalized else Vector3.UNIT_Y }
        val corners = (0 until 3).map { k ->
            var n = Vector3.ZERO
            for (g in around[t.positions[k]]) {
                val other = faces[g]
                val length = other.length
                if (length < 1e-20) continue
                if (other.dot(own) / length >= cosine) n += other
            }
            normals += if (n.length > 1e-20) n.normalized else own
            normals.size - 1
        }
        IndexedPolygon(t.positions, t.textureCoords, t.colors, corners, emptyList(), emptyList(), group = t.group, attributes = t.attributes, polygonAttributes = t.polygonAttributes)
    }
    val vertexData = mesh.vertexData
    return MeshData(
        VertexData(vertexData.positions, vertexData.textureCoords, vertexData.colors, normals, attributes = vertexData.attributes),
        result
    )
}

/**
 * the triangles of [indices] over [positions], normals by [creasedNormals] with [crease]; texture coordinates of x
 * and y
 */
internal fun creased(positions: List<Vector3>, indices: List<Int>, crease: Double): MeshData {
    val mesh = MeshData(
        VertexData(positions = positions, textureCoords = positions.map { Vector2(it.x, it.y) }),
        indices.chunked(3).map { IndexedPolygon(it, it, emptyList(), emptyList(), emptyList(), emptyList()) }
    )
    return mesh.creasedNormals(crease)
}
