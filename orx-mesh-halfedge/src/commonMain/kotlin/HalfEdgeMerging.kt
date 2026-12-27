package org.openrndr.extra.mesh.halfedge

import org.openrndr.math.Vector2
import org.openrndr.math.Vector3

/*
 * Making vertices of a [HalfEdgeMesh] one: by collapsing the edges between them, with the texture coordinates of the
 * corners about them going along, and a mesh taken over by another
 */

/**
 * the vertices [which] made one, the first of them, put at [at], or where not said at the middle of them all:
 * each of the others in turn brought to it by [collapseEdge] of the edge between the two, or, where there is
 * none and they are of one face, of an edge put across that face for it, [splitFace]. Gives the vertex. Those
 * joined to it by neither stay, as making them one would join what is apart, and so do those that cannot be
 * brought to it and leave a surface, see [canCollapse]
 */
fun HalfEdgeMesh.mergeVertices(which: List<Int>, at: Vector3? = null): Int {
    val to = at ?: which.fold(Vector3.ZERO) { m, v -> m + position(v) } / which.size.toDouble()
    val keep = which[0]
    for (v in which.drop(1)) {
        if (out[v] < 0 || v == keep) continue
        val edge = outgoing(keep).firstOrNull { target(it) == v }
        if (edge != null) { if (canCollapse(edge)) collapseEdge(edge); continue }
        // a face at it that the other is of as well: an edge across to it, taken away again if it cannot be collapsed
        val across = outgoing(keep).firstNotNullOfOrNull { h ->
            if (face[h] < 0) null else faceEdges(face[h]).firstOrNull { origin[it] == v && next[it] != h && next[h] != it }?.let { other -> splitFace(h, other) }
        } ?: continue
        if (canCollapse(across)) collapseEdge(across) else joinFaces(across)
    }
    moveWithTexCoords(listOf(keep to to))
    return keep
}

// vertices moved, each to a place, the texture coordinates of the corners at them going along: to what the texture has
// at the new place in each face, as the face lies before any of it moves; the corners at a vertex that had one
// coordinate together have one after, the mean of what their faces say
internal fun HalfEdgeMesh.moveWithTexCoords(moves: List<Pair<Int, Vector3>>) {
    val coords = if (texCoords == null) emptyList() else moves.flatMap { (v, p) ->
        outgoing(v).filter { face[it] >= 0 }.groupBy { texCoord(it) }.values.flatMap { together ->
            val mean = together.fold(Vector2.ZERO) { m, h -> m + texCoordAt(face[h], p) } / together.size.toDouble()
            together.map { it to mean }
        }
    }
    for ((v, p) in moves) position(v, p)
    for ((h, t) in coords) texCoord(h, t)
}

// the texture coordinates the corners about the two ends of the edge of h are to have when it is collapsed and the vertex
// left put at [to]: what the texture has there in each face; those that had one coordinate together, at either end, and
// those of the two ends in a face along the edge, have one after, the mean of what their faces say, so that no seam
// comes of it
internal fun HalfEdgeMesh.collapsedTexCoords(h: Int, to: Vector3): List<Pair<Int, Vector2>> {
    if (texCoords == null) return emptyList()
    val a = origin[h]; val b = target(h)
    val coords = ArrayList<Pair<Int, Vector2>>()
    // the corners at the two ends by what they have now, those of the two ends across the edge as one
    val groups = HashMap<Pair<Int, Vector2>, Int>()
    fun group(v: Int, t: Vector2) = groups.getOrPut(v to t) { groups.size }
    val same = HashMap<Int, Int>()
    fun root(g: Int): Int { var r = g; while (same[r] != null && same[r] != r) r = same.getValue(r); return r }
    if (face[h] >= 0) same[root(group(b, texCoord(next[h])))] = root(group(a, texCoord(h)))
    if (face[twin(h)] >= 0) root(group(a, texCoord(next[twin(h)]))).let { r -> if (root(group(b, texCoord(twin(h)))) != r) same[root(group(b, texCoord(twin(h))))] = r }
    val corners = listOf(a, b).flatMap { v -> outgoing(v).filter { face[it] >= 0 && it != h && it != twin(h) }.map { Triple(it, root(group(v, texCoord(it))), texCoordAt(face[it], to)) } }
    val planned = HashMap<Int, Vector2>()
    for ((_, together) in corners.groupBy { it.second }) {
        val mean = together.fold(Vector2.ZERO) { m, c -> m + c.third } / together.size.toDouble()
        for (c in together) planned[c.first] = mean
    }
    // of a triangle along the edge, which goes, one edge stays, and is of the face across its other then: with the corner of that face
    for (side in listOf(h, twin(h))) if (face[side] >= 0 && next[next[next[side]]] == side) {
        val gone = twin(prev[side])
        if (face[gone] >= 0) planned[next[side]] = planned[gone] ?: texCoord(gone) else planned -= next[side]
    }
    coords += planned.map { it.key to it.value }
    return coords
}

// an edge collapsed and the vertex left put at [to], the texture coordinates of the corners about it going to [coords], see [collapsedTexCoords]
internal fun HalfEdgeMesh.collapseTo(h: Int, to: Vector3, coords: List<Pair<Int, Vector2>> = collapsedTexCoords(h, to)): Int {
    val kept = collapseEdge(h)
    position(kept, to)
    for ((o, t) in coords) if (origin[o] >= 0) texCoord(o, t)
    return kept
}

/**
 * the vertices nearer each other than [distance] along an edge made one, at the middle between them, the
 * shortest edges first, by [collapseEdge] where [canCollapse], until none is left. Gives how many were taken away
 */
fun HalfEdgeMesh.mergeByDistance(distance: Double): Int {
    fun length(h: Int) = (position(target(h)) - position(origin[h])).length
    var merged = 0
    var found = true
    while (found) {
        found = false
        for (h in edgeList.sortedBy { length(it) }) {
            if (origin[h] < 0 || length(h) >= distance || !canCollapse(h)) continue
            collapseTo(h, (position(origin[h]) + position(target(h))) * 0.5)
            merged++; found = true
        }
    }
    return merged
}

// this made the mesh [made]: all of it taken over
internal fun HalfEdgeMesh.replaceBy(made: HalfEdgeMesh) {
    origin = made.origin; next = made.next; prev = made.prev; face = made.face; halfEdges = made.halfEdges; texCoords = made.texCoords
    positions = made.positions; out = made.out; vertices = made.vertices; edge = made.edge; faces = made.faces; groups = made.groups; colors = made.colors
    layers.clear(); layers.putAll(made.layers)
}
