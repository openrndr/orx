package org.openrndr.extra.mesh.halfedge

import org.openrndr.math.Vector2
import org.openrndr.math.Vector3

/*
 * A [HalfEdgeMesh] given to others as the text of an obj file, with its polygons as they are, and read from one
 */

/** this as the text of an obj file: its vertices, with their colors where it has any, its texture coordinates where it has any, and its faces as polygons, each group of faces under its number */
fun HalfEdgeMesh.toObj(): String {
    val kept = vertexList
    val vertex = IntArray(vertices) { -1 }.also { for ((i, v) in kept.withIndex()) it[v] = i + 1 }
    val text = StringBuilder()
    // with the color after the place where there are colors, as many programs read and write them, linear
    for (v in kept) position(v).let { text.append("v ${it.x} ${it.y} ${it.z}${if (colors != null) color(v).let { c -> " ${c.r} ${c.g} ${c.b}" } else ""}\n") }
    var coords = 0
    val faceLines = ArrayList<Pair<Int, String>>()
    for (f in faceList) {
        val corners = faceEdges(f).map { h ->
            if (texCoords == null) "${vertex[origin[h]]}" else { texCoord(h).let { text.append("vt ${it.x} ${it.y}\n") }; "${vertex[origin[h]]}/${++coords}" }
        }
        faceLines += groups[f] to "f ${corners.joinToString(" ")}\n"
    }
    for ((group, lines) in faceLines.groupBy({ it.first }, { it.second }).entries.sortedBy { it.key }) { text.append("g $group\n"); lines.forEach { text.append(it) } }
    return text.toString()
}

/**
 * the mesh of the text of an obj file: its v, vt, f and g lines, a color after the place of a vertex taken as its color, its faces as the polygons they are, each group
 * of faces numbered as it comes; its polygons are made to go round one way where they do not, [orientedPolygons]
 */
fun HalfEdgeMesh.Companion.ofObj(text: String): HalfEdgeMesh {
    val positions = ArrayList<Vector3>(); val coords = ArrayList<Vector2>()
    val polygons = ArrayList<IntArray>(); val corners = ArrayList<List<Vector2>>(); val groupOf = ArrayList<Int>()
    val names = ArrayList<String>()
    val paint = ArrayList<org.openrndr.color.ColorRGBa>()
    var group = 0; var textured = true
    for (line in text.lineSequence()) {
        val parts = line.trim().split(Regex("\\s+"))
        when (parts[0]) {
            "v" -> {
                positions += Vector3(parts[1].toDouble(), parts[2].toDouble(), parts[3].toDouble())
                if (parts.size >= 7) paint += org.openrndr.color.ColorRGBa(parts[4].toDouble(), parts[5].toDouble(), parts[6].toDouble(), 1.0, org.openrndr.color.Linearity.LINEAR)
            }
            "vt" -> coords += Vector2(parts[1].toDouble(), parts.getOrNull(2)?.toDouble() ?: 0.0)
            "g" -> { val name = parts.drop(1).joinToString(" "); group = name.toIntOrNull() ?: names.indexOf(name).let { if (it >= 0) it else names.size.also { names += name } } }
            "f" -> {
                val of = parts.drop(1).map { it.split("/") }
                // numbers under nothing count back from the last
                polygons += IntArray(of.size) { k -> of[k][0].toInt().let { if (it < 0) positions.size + it else it - 1 } }
                val own = of.map { c -> c.getOrNull(1)?.toIntOrNull()?.let { coords[if (it < 0) coords.size + it else it - 1] } }
                if (own.any { it == null }) textured = false
                corners += own.map { it ?: Vector2.ZERO }; groupOf += group
            }
        }
    }
    val (round, turned) = orientedPolygons(polygons, corners)
    return of(positions, round, turned.takeIf { textured && coords.isNotEmpty() }, groupOf, colors = paint.takeIf { it.size == positions.size && it.isNotEmpty() })
}
