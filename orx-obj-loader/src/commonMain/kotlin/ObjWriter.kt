package org.openrndr.extra.objloader

import org.openrndr.extra.mesh.CompoundMeshData
import org.openrndr.extra.mesh.ICompoundMeshData
import org.openrndr.extra.mesh.IMeshData
import org.openrndr.extra.mesh.MeshData

/**
 * Convert mesh data to Wavefront OBJ representation
 * @param allowNonStandardBehavior if true non-standard encoding of color and tangent data is allowed
 */
fun ICompoundMeshData.toObj(allowNonStandardBehavior: Boolean = true): String {
    val sb = StringBuilder()

    require(compounds.values.all { it.vertexData == vertexData }) {
        "compounds do not share vertex data"
    }

    /*
    Output positions
     */
    if (vertexData.colors.isEmpty()) {
        for (p in vertexData.positions) {
            sb.appendLine("v ${p.x} ${p.y} ${p.z}")
        }
    } else {
        require(vertexData.positions.size == vertexData.colors.size) {
            "position and color data do not align"
        }
        for (pc in vertexData.positions.zip(vertexData.colors)) {
            sb.appendLine("v ${pc.first.x} ${pc.first.y} ${pc.first.z} ${pc.second.r} ${pc.second.g} ${pc.second.b} ${pc.second.alpha}")
        }
    }

    /*
    Output normals. Non-standard behavior where normal-tangent-bitangent is emitted as `vn`
     */
    if (!allowNonStandardBehavior || vertexData.tangents.isEmpty() || vertexData.bitangents.isEmpty()) {
        for (n in vertexData.normals) {
            sb.appendLine("vn ${n.x} ${n.y} ${n.z}")
        }
    } else {
        for (i in vertexData.normals.indices) {
            val n = vertexData.normals[i]
            val t = vertexData.tangents[i]
            val b = vertexData.bitangents[i]
            sb.appendLine("vn ${n.x} ${n.y} ${n.z} ${t.x} ${t.y} ${t.z} ${b.x} ${b.y} ${b.z}")
        }
    }

    /*
    Output texture coordinates
     */
    for (t in vertexData.textureCoords) {
        sb.appendLine("vt ${t.x} ${t.y}")
    }

    /*
    Output compounds
     */
    for (g in compounds) {
        sb.appendLine("g ${g.key}")

        /*
        Output polygons
         */
        // OBJ has no holes: a mesh with polygons with holes is written as triangles
        val polygons = g.value.let { mesh ->
            if (mesh.polygons.any { it.holes.isNotEmpty() }) mesh.triangulate().polygons else mesh.polygons
        }
        for (p in polygons) {
            sb.appendLine("f ${
                (0 until p.positions.size).joinToString(" ") { i ->
                    listOf(
                        p.positions.getOrNull(i)?.plus(1)?.toString() ?: "",
                        p.textureCoords.getOrNull(i)?.plus(1)?.toString() ?: "",
                        p.normals.getOrNull(i)?.plus(1)?.toString() ?: ""
                    ).joinToString("/")
                }
            }")
        }
    }
    return sb.toString()
}

/**
 * Convert mesh data to Wavefront OBJ representation, its polygons under a `g` line for each of their groups,
 * [org.openrndr.extra.mesh.IIndexedPolygon.group], from the lowest, named by [groupName]. Read again by
 * [readObjMeshData] the groups are numbered from 0 in that order, so that groups numbered from 0 without a gap come
 * back as they were.
 * @param allowNonStandardBehavior if true non-standard encoding of color and tangent data is allowed
 * @param groupName the name of each group
 */
fun IMeshData.toObj(allowNonStandardBehavior: Boolean = true, groupName: (Int) -> String = { "group$it" }): String {
    val mesh = toMeshData()
    val groups = mesh.polygons.groupBy { it.group }.entries.sortedBy { it.key }
    require(groups.map { groupName(it.key) }.distinct().size == groups.size) { "two groups have the same name" }
    return CompoundMeshData(mesh.vertexData, groups.associate { (group, polygons) -> groupName(group) to MeshData(mesh.vertexData, polygons) })
        .toObj(allowNonStandardBehavior)
}
