package org.openrndr.extra.mesh.halfedge

import org.openrndr.math.Vector2
import org.openrndr.math.Vector3

/*
 * Mending a [HalfEdgeMesh] and what it is made of: polygons that do not all go round the same way, a surface that faces
 * in, faces of no size
 */

/**
 * the polygons [polygons] made to go round one way: those that go along an edge the same way as the one next to them
 * there are turned about, from the first of each part that hangs together on. For [HalfEdgeMesh.of], which takes no
 * two that do. With their texture coordinates in [texCoords]; gives both
 */
fun orientedPolygons(polygons: List<IntArray>, texCoords: List<List<Vector2>>? = null): Pair<List<IntArray>, List<List<Vector2>>?> {
    val made = polygons.map { it.copyOf() }.toMutableList()
    val coords = texCoords?.toMutableList()
    // for each edge, whichever way, the polygons along it
    val along = HashMap<Long, MutableList<Int>>()
    fun key(a: Int, b: Int) = minOf(a, b).toLong() shl 32 or maxOf(a, b).toLong()
    for ((i, p) in made.withIndex()) for (k in p.indices) along.getOrPut(key(p[k], p[(k + 1) % p.size])) { mutableListOf() } += i
    val done = BooleanArray(made.size)
    for (start in made.indices) {
        if (done[start]) continue
        val queue = ArrayDeque(listOf(start)); done[start] = true
        while (queue.isNotEmpty()) {
            val i = queue.removeFirst()
            val p = made[i]
            for (k in p.indices) {
                val a = p[k]; val b = p[(k + 1) % p.size]
                for (j in along.getValue(key(a, b))) {
                    if (done[j]) continue
                    val q = made[j]
                    // the same way along it as this one: turned about
                    if (q.indices.any { q[it] == a && q[(it + 1) % q.size] == b }) { made[j] = q.reversedArray(); coords?.let { c -> c[j] = c[j].reversed() } }
                    done[j] = true; queue += j
                }
            }
        }
    }
    return made to coords
}

/** every face turned about, so that the surface faces the other way. It is made anew: its edges have other numbers after */
fun HalfEdgeMesh.flip() = turnFaces(faceList)

/**
 * each part of this that is a closed surface made to face out: turned about where it faces in, where the volume
 * it closes in is less than nothing. Gives how many parts were turned. It is made anew when any is
 */
fun HalfEdgeMesh.faceOut(): Int {
    val inward = islands().filter { part ->
        val of = part.toHashSet()
        var six = 0.0
        for (f in part) ears(f) { a, b, c -> six += position(origin[a]).dot(position(origin[b]).cross(position(origin[c]))) }
        six < 0.0 && part.all { f -> faceEdges(f).all { face[twin(it)] in of } }
    }
    if (inward.isNotEmpty()) turnFaces(inward.flatten())
    return inward.size
}

// the faces which turned about, the others as they are
private fun HalfEdgeMesh.turnFaces(which: Collection<Int>) {
    val turned = which.toHashSet()
    val keptVertices = vertexList; val keptFaces = faceList
    val vertex = IntArray(vertices) { -1 }.also { for ((i, v) in keptVertices.withIndex()) it[v] = i }
    val rounds = keptFaces.map { f -> faceEdges(f).let { if (f in turned) it.reversed() else it } }
    replaceBy(HalfEdgeMesh.of(keptVertices.map { position(it) }, rounds.map { r -> IntArray(r.size) { vertex[origin[r[it]]] } },
        texCoords?.let { rounds.map { r -> r.map { h -> texCoord(h) } } }, keptFaces.map { groups[it] }, splitPinches = false, colors = colors?.let { keptVertices.map { v -> color(v) } }, layersOf = this, vertexOf = keptVertices, faceOf = keptFaces))
}

/**
 * what has no size taken out: vertices nearer each other than [HalfEdgeMesh.tolerance] along an edge made one,
 * [mergeByDistance], and triangles of no area, their three corners in a line, taken away by collapsing their
 * shortest edge, or where that would not leave a surface by flipping their longest. Gives how many edges were
 * collapsed or flipped for it
 */
fun HalfEdgeMesh.removeDegenerate(): Int {
    var count = mergeByDistance(tolerance)
    fun length(h: Int) = (position(target(h)) - position(origin[h])).length
    var found = true
    var rounds = 0
    while (found && rounds++ < 20) {
        found = false
        for (f in faceList) {
            if (edge[f] < 0) continue
            val round = faceEdges(f)
            if (round.size != 3) continue
            val longest = round.maxBy { length(it) }
            // as high over its longest side as the tolerance, or less
            if (faceArea(f) * 2.0 > tolerance * length(longest)) continue
            val shortest = round.minBy { length(it) }
            if (canCollapse(shortest)) { collapseTo(shortest, (position(origin[shortest]) + position(target(shortest))) * 0.5); count++; found = true }
            else if (face[twin(longest)] >= 0 && next[next[next[twin(longest)]]] == twin(longest) && outgoing(origin[prev[longest]]).none { target(it) == origin[prev[twin(longest)]] }) { flipEdge(longest); count++; found = true }
        }
    }
    return count
}
