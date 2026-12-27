package org.openrndr.extra.mesh.halfedge

import org.openrndr.math.Vector2
import org.openrndr.math.Vector3

/*
 * Triangles and quads of a [HalfEdgeMesh]: cutting its faces into triangles, making those even, making quads of them
 */

/**
 * the edge of [h], between two triangles, turned to go between their two other corners: a [joinFaces] of the two
 * and a [splitFace] of that the other way. Gives a half-edge of the edge it is then
 */
fun HalfEdgeMesh.flipEdge(h: Int): Int {
    val t = twin(h)
    require(face[h] >= 0 && face[t] >= 0 && next[next[next[h]]] == h && next[next[next[t]]] == t) { "an edge between two triangles" }
    val a = prev[h]; val b = prev[t]
    joinFaces(h)
    return splitFace(a, b)
}

// the triangles of a face, each three of its half-edges for the corners they leave, by clipping ears: a corner that
// turns the way the face does with no other of its vertices in the triangle across it is cut off, until three are
// left. Only the corners that turn the other way can be in such a triangle, so only those are looked at. A face that
// bulges nowhere inwards comes out as a fan from its first vertex
/**
 * the triangles of the face [f], as it is drawn: its ears clipped, see [ears], so that a face that bulges inwards or has
 * holes, bridged to its outline, is covered as it is and not over its holes; each the three vertices of one
 */
fun HalfEdgeMesh.faceTriangles(f: Int): List<Triple<Int, Int, Int>> {
    val out = ArrayList<Triple<Int, Int, Int>>()
    ears(f) { a, b, d -> out += Triple(origin[a], origin[b], origin[d]) }
    return out
}

/**
 * the triangles of the face [f] as [faceTriangles] has them, each the three half-edges of the corners it has, the ones
 * that leave them: unlike vertices these tell apart the two corners of a vertex that a bridge to a hole goes through,
 * and carry what belongs to a corner, like its texture coordinates
 */
fun HalfEdgeMesh.faceTriangleEdges(f: Int): List<Triple<Int, Int, Int>> {
    val out = ArrayList<Triple<Int, Int, Int>>()
    ears(f) { a, b, d -> out += Triple(a, b, d) }
    return out
}

internal fun HalfEdgeMesh.ears(f: Int, clip: (Int, Int, Int) -> Unit) {
    val c = faceEdges(f).toMutableList()
    if (c.size < 3) return
    if (c.size == 3) { clip(c[0], c[1], c[2]); return }
    val normal = faceNormal(f)
    fun p(h: Int) = position(origin[h])
    fun left(s: Vector3, e: Vector3, q: Vector3) = (e - s).cross(q - s).dot(normal)
    // the corners that turn the other way, or not at all
    fun inward(i: Int) = left(p(c[(i + c.size - 1) % c.size]), p(c[i]), p(c[(i + 1) % c.size])) <= 0.0
    val bent = c.indices.filter { inward(it) }.map { c[it] }.toHashSet()
    var i = 1
    var tried = 0
    while (c.size > 3) {
        val at = i % c.size
        val a = c[(at + c.size - 1) % c.size]; val b = c[at]; val d = c[(at + 1) % c.size]
        val pa = p(a); val pb = p(b); val pd = p(d)
        // the vertices of the corner itself may be there again, at the other end of a bridge
        val ear = b !in bent && bent.none { o ->
            origin[o] != origin[a] && origin[o] != origin[b] && origin[o] != origin[d] && p(o).let { q -> left(pa, pb, q) >= 0.0 && left(pb, pd, q) >= 0.0 && left(pd, pa, q) >= 0.0 }
        }
        // where nothing is an ear, as in a face of no area, any corner goes
        if (ear || tried >= c.size) {
            clip(a, b, d); c.removeAt(at); bent -= b; i = at; tried = 0
            // the two corners beside it may turn the way of the face now
            for (h in listOf(a, d)) { val k = c.indexOf(h); if (inward(k)) bent += h else bent -= h }
        } else { i = at + 1; tried++ }
    }
    clip(c[0], c[1], c[2])
}

/** the faces [which], all of them if not said, of more than three sides cut into triangles, by [splitFace] across each ear; those with holes too */
fun HalfEdgeMesh.triangulate(which: Collection<Int> = faceList) {
    for (f in which) {
        // the half-edge that leaves a corner now, after the splits there
        val now = HashMap<Int, Int>()
        ears(f) { a, _, d ->
            val from = now[a] ?: a
            if (next[next[next[from]]] != from) now[a] = splitFace(from, now[d] ?: d)
        }
    }
}

/**
 * its triangles made more even where they lie in a plane: every edge between two triangles that turn from each
 * other by less than [flat] degrees is flipped, [flipEdge], where the two corners across it are wider together
 * than a half turn, as Delaunay has it, until none is; so that of all the ways to cut a flat face into triangles
 * it comes to the one with the least narrow ones. Gives how many were flipped
 */
fun HalfEdgeMesh.beautify(flat: Double = 1.0, which: Collection<Int>? = null): Int {
    val among = which?.toHashSet()
    val least = kotlin.math.cos(radians(flat))
    fun corner(at: Vector3, a: Vector3, b: Vector3) = kotlin.math.acos((a - at).normalized.dot((b - at).normalized).coerceIn(-1.0, 1.0))
    var flipped = 0
    var found = true
    var rounds = 0
    while (found && rounds++ < 100) {
        found = false
        for (h in edgeList) {
            val t = twin(h)
            if (origin[h] < 0 || face[h] < 0 || face[t] < 0 || next[next[next[h]]] != h || next[next[next[t]]] != t) continue
            if (among != null && (face[h] !in among || face[t] !in among)) continue
            val n = faceNormal(face[h]).normalized; val m = faceNormal(face[t]).normalized
            if (n.dot(m) < least) continue
            val a = position(origin[h]); val b = position(target(h)); val c = position(target(next[h])); val d = position(target(next[t]))
            if (corner(c, a, b) + corner(d, a, b) <= kotlin.math.PI + 1e-9) continue
            // only where the four are a quad that bulges nowhere inwards, and the edge is not there already
            if ((d - c).cross(a - c).dot(n) >= 0.0 || (d - c).cross(b - c).dot(n) <= 0.0) continue
            if (outgoing(origin[prev[h]]).any { target(it) == origin[prev[t]] }) continue
            flipEdge(h); flipped++; found = true
        }
    }
    return flipped
}

/**
 * its triangles made quads, two by two: of all the edges between two triangles, the one first whose two make the
 * quad nearest a rectangle and turn least from each other, [joinFaces], and so on, each triangle once, as long
 * as the corners of the quad are within [skew] degrees of right ones and the two turn by less than [turn]
 * degrees. Gives the quads; triangles with no such partner left stay
 */
fun HalfEdgeMesh.quadrangulate(skew: Double = 50.0, turn: Double = 40.0): List<Int> {
    fun corner(at: Vector3, a: Vector3, b: Vector3) = degrees(kotlin.math.acos((a - at).normalized.dot((b - at).normalized).coerceIn(-1.0, 1.0)))
    val scored = edgeList.mapNotNull { h ->
        val t = twin(h)
        if (face[h] < 0 || face[t] < 0 || next[next[next[h]]] != h || next[next[next[t]]] != t) return@mapNotNull null
        val n = faceNormal(face[h]).normalized; val m = faceNormal(face[t]).normalized
        val turned = degrees(kotlin.math.acos(n.dot(m).coerceIn(-1.0, 1.0)))
        val a = position(origin[h]); val b = position(target(h)); val c = position(target(next[h])); val d = position(target(next[t]))
        // the quad a, d, b, c: not one that bulges inwards
        val about = n + m
        if ((d - a).cross(b - d).dot(about) <= 0.0 || (b - d).cross(c - b).dot(about) <= 0.0 || (c - b).cross(a - c).dot(about) <= 0.0 || (a - c).cross(d - a).dot(about) <= 0.0) return@mapNotNull null
        val off = listOf(corner(a, c, d), corner(d, a, b), corner(b, d, c), corner(c, b, a)).maxOf { kotlin.math.abs(it - 90.0) }
        if (off > skew || turned > turn) null else h to off + turned
    }.sortedBy { it.second }
    val used = HashSet<Int>()
    return scored.mapNotNull { (h, _) ->
        val f = face[h]; val g = face[twin(h)]
        if (f in used || g in used) null else { used += f; used += g; joinFaces(h) }
    }
}
