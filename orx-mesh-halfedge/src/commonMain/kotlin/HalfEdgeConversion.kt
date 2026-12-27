package org.openrndr.extra.mesh.halfedge

import org.openrndr.color.ColorRGBa
import org.openrndr.extra.mesh.IMeshData
import org.openrndr.extra.mesh.IndexedPolygon
import org.openrndr.extra.mesh.MeshData
import org.openrndr.extra.mesh.VertexData
import org.openrndr.extra.mesh.weldGroups
import org.openrndr.math.Vector2
import org.openrndr.math.Vector3

/*
 * A [HalfEdgeMesh] made of a mesh of orx-mesh, and made one again: polygons as they are, faces with holes as polygons
 * with holes, with their texture coordinates, the colors of their vertices and their normals
 */

internal fun radians(degrees: Double) = degrees * kotlin.math.PI / 180.0
internal fun degrees(radians: Double) = radians * 180.0 / kotlin.math.PI

/**
 * this mesh as a half-edge mesh: its polygons as they are, quads staying quads and those with holes faces with holes,
 * see [HalfEdgeMesh.ofLoops], with their texture coordinates. With [weld] its positions within [distance] of each other
 * are one vertex, at the first of them, by [weldGroups]: with a distance of 0 those at the same place, as a mesh has
 * a position for every normal and texture coordinate at a place, which would leave its faces apart. Corners that
 * are one after it are one corner, and polygons with fewer than three corners left out. Polygons are turned to go
 * round one way where they do not, see [orientedPolygons]; a polygon turned turns its holes too. Where its polygons
 * have colors, each vertex has the first that one of them has for it, and so with each named attribute of its vertex
 * data, [org.openrndr.extra.mesh.IVertexData.attributes], that all of them have and that is of as many numbers
 * everywhere: a layer for vertices of that name. Each face has the group of its polygon, and a layer for faces for
 * each of the named values of polygons, [org.openrndr.extra.mesh.IIndexedPolygon.polygonAttributes], that all of
 * them have, of as many numbers. Its normals are not kept: a half-edge mesh has none, [toMeshData] makes them of its
 * shape
 */
fun IMeshData.toHalfEdgeMesh(weld: Boolean = true, distance: Double = 0.0): HalfEdgeMesh {
    val source = vertexData.positions
    val (group, count) = if (weld) weldGroups(source, distance) else IntArray(source.size) { it } to source.size
    val placed = arrayOfNulls<Vector3>(count)
    for (i in source.indices) if (placed[group[i]] == null) placed[group[i]] = source[i]
    val positions = placed.map { it ?: Vector3.ZERO }

    val textured = vertexData.textureCoords.isNotEmpty() && polygons.all { p ->
        (listOf(p) + p.holes).all { it.textureCoords.size == it.positions.size }
    }
    val painted = vertexData.colors.isNotEmpty() && polygons.all { p ->
        (listOf(p) + p.holes).all { it.colors.size == it.positions.size }
    }

    // the named attributes that every corner has and the named values that every polygon has, by how many numbers each is of
    fun sizeOf(values: List<List<Double>>) = values.map { it.size }.distinct().singleOrNull()?.takeIf { it > 0 }
    val vertexLayers = vertexData.attributes.mapNotNull { (name, values) ->
        sizeOf(values)?.takeIf { polygons.all { p -> (listOf(p) + p.holes).all { it.attributes[name]?.size == it.positions.size } } }?.let { name to it }
    }.toMap()
    val faceLayers = (polygons.firstOrNull()?.polygonAttributes?.keys ?: emptySet()).mapNotNull { name ->
        polygons.map { it.polygonAttributes[name] ?: emptyList() }.let(::sizeOf)?.let { name to it }
    }.toMap()
    val layered = vertexLayers.mapValues { arrayOfNulls<List<Double>>(count) }

    // each loop by its vertices, without corners that welding made one with the one before
    class Loop(val vertices: IntArray, val texCoords: List<Vector2>)
    val colors = if (painted) arrayOfNulls<ColorRGBa>(count) else null
    val faces = ArrayList<List<Loop>>()
    val kept = ArrayList<org.openrndr.extra.mesh.IIndexedPolygon>()
    fun loopOf(loop: org.openrndr.extra.mesh.IIndexedPolygon): Loop? {
        val v = loop.positions.map { group[it] }
        val kept = v.indices.filter { v[it] != v[(it + v.size - 1) % v.size] }
        if (colors != null) for (k in v.indices) if (colors[v[k]] == null) colors[v[k]] = vertexData.colors[loop.colors[k]]
        for ((name, values) in layered) for (k in v.indices) if (values[v[k]] == null) values[v[k]] = vertexData.attributes.getValue(name)[loop.attributes.getValue(name)[k]]
        return if (kept.map { v[it] }.distinct().size < 3) null
        else Loop(IntArray(kept.size) { v[kept[it]] }, if (textured) kept.map { vertexData.textureCoords[loop.textureCoords[it]] } else emptyList())
    }
    for (p in polygons) {
        // a polygon whose outline is gone is gone with its holes
        val outline = loopOf(p) ?: continue
        faces += listOf(outline) + p.holes.mapNotNull { loopOf(it) }
        kept += p
    }
    // the layers as those of a mesh of as many vertices and faces, for ofLoops
    val carried = HalfEdgeMesh()
    for ((name, size) in vertexLayers) carried.layers[name] = Layer(name, Elements.VERTICES, size).also { l ->
        l.values = FloatArray(count * size).also { a -> for ((v, value) in layered.getValue(name).withIndex()) value?.forEachIndexed { k, x -> a[v * size + k] = x.toFloat() } }
    }
    for ((name, size) in faceLayers) carried.layers[name] = Layer(name, Elements.FACES, size).also { l ->
        l.values = FloatArray(kept.size * size).also { a -> for ((f, p) in kept.withIndex()) p.polygonAttributes.getValue(name).forEachIndexed { k, x -> a[f * size + k] = x.toFloat() } }
    }

    // turned to go round one way by their outlines, the holes with them
    val outlines = faces.map { it[0].vertices }
    val (oriented, _) = orientedPolygons(outlines)
    val turned = faces.mapIndexed { i, loops ->
        if (oriented[i].contentEquals(outlines[i])) loops
        else loops.map { Loop(it.vertices.reversedArray(), it.texCoords.reversed()) }
    }
    return HalfEdgeMesh.ofLoops(
        positions,
        turned.map { loops -> loops.map { it.vertices } },
        if (textured) turned.map { loops -> loops.map { it.texCoords } } else null,
        kept.map { it.group },
        colors = colors?.map { it ?: ColorRGBa.WHITE },
        layersOf = carried.takeIf { it.layers.isNotEmpty() }, vertexOf = List(count) { it }, faceOf = kept.indices.toList()
    )
}

/**
 * the loops of the face [f] as a polygon with holes has them: its outline first, then its holes, each its
 * half-edges, the bridges to the holes left out. A face without holes is one loop, its half-edges round it
 */
fun HalfEdgeMesh.faceLoops(f: Int): List<List<Int>> {
    val round = faceEdges(f)
    if (round.none { isBridge(it) }) return listOf(round)
    // after a half-edge along the outline or a hole: the next of those, over the bridges between them
    fun after(h: Int): Int {
        var n = next[h]
        while (isBridge(n)) n = next[twin(n)]
        return n
    }
    val seen = HashSet<Int>()
    val loops = ArrayList<List<Int>>()
    for (h in round) {
        if (isBridge(h) || h in seen) continue
        val loop = ArrayList<Int>()
        var e = h
        do { loop += e; seen += e; e = after(e) } while (e != h && loop.size <= round.size)
        loops += loop
    }
    // the outline goes round the way the face does, and is the largest
    val normal = faceNormal(f)
    fun turn(loop: List<Int>) = loop.fold(Vector3.ZERO) { n, h -> n + position(origin[h]).cross(position(target(h))) }.dot(normal)
    val outline = loops.maxBy { turn(it) }
    return listOf(outline) + loops.filter { it !== outline }
}

/**
 * this as a mesh of orx-mesh: each face a polygon, quads staying quads, a face with holes a polygon with holes, see
 * [faceLoops], with the texture coordinates of its corners and the colors of its vertices where this has them, each
 * polygon with the group of its face and its layers for faces as named values, [IndexedPolygon.polygonAttributes], and
 * its layers for vertices as named attributes of the vertex data, indexed as the positions are. With
 * [normals], the normals of the faces about each vertex, the larger counting for more, or with a [crease] in degrees
 * at each corner only of the faces that turn from its face by less, so that sharp edges stay sharp. Its vertices are
 * numbered anew, those that were taken away left out
 */
fun HalfEdgeMesh.toMeshData(normals: Boolean = true, crease: Double? = null): MeshData {
    val kept = vertexList
    val vertex = IntArray(vertices) { -1 }.also { for ((i, v) in kept.withIndex()) it[v] = i }
    val coords = ArrayList<Vector2>()
    val coordIndex = HashMap<Vector2, Int>()
    val normalList = ArrayList<Vector3>()
    val normalIndex = HashMap<Vector3, Int>()
    val least = crease?.let { kotlin.math.cos(radians(it)) }
    val faceNormals = arrayOfNulls<Vector3>(faces).also { for (f in faceList) it[f] = faceNormal(f) }
    // with no crease one normal for each vertex, by its number
    val smooth = if (normals && least == null) kept.map { vertexNormal(it) } else emptyList()

    fun normal(h: Int): Int {
        if (least == null) return vertex[origin[h]]
        val own = faceNormals[face[h]]!!.normalized
        var sum = Vector3.ZERO
        forOutgoing(origin[h]) { o ->
            if (face[o] >= 0) faceNormals[face[o]]!!.let { n -> if (n.normalized.dot(own) >= least) sum += n }
        }
        return normalIndex.getOrPut(sum.normalized) { normalList.size.also { _ -> normalList += sum.normalized } }
    }

    fun polygon(loop: List<Int>, holes: List<IndexedPolygon>): IndexedPolygon {
        val at = loop.map { vertex[origin[it]] }
        val uv = if (texCoords == null) emptyList() else loop.map { h ->
            texCoord(h).let { t -> coordIndex.getOrPut(t) { coords.size.also { _ -> coords += t } } }
        }
        val n = if (normals) loop.map { normal(it) } else emptyList()
        return IndexedPolygon(at, uv, if (colors != null) at else emptyList(), n, emptyList(), emptyList(), holes,
            attributes = layers.values.filter { it.of == Elements.VERTICES }.associate { it.name to at })
    }

    val faceLayers = layers.values.filter { it.of == Elements.FACES }
    val polygons = faceList.map { f ->
        val loops = faceLoops(f)
        polygon(loops[0], loops.drop(1).map { polygon(it, emptyList()) })
            .copy(group = groups[f], polygonAttributes = faceLayers.associate { l -> l.name to List(l.size) { l[f, it] } })
    }
    return MeshData(
        VertexData(
            kept.map { position(it) },
            coords,
            if (colors != null) kept.map { color(it) } else emptyList(),
            if (least == null) smooth else normalList,
            attributes = layers.values.filter { it.of == Elements.VERTICES }.associate { l -> l.name to kept.map { v -> List(l.size) { l[v, it] } } }
        ),
        polygons
    )
}
