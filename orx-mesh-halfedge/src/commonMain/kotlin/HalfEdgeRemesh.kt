package org.openrndr.extra.mesh.halfedge

import org.openrndr.math.Vector2
import org.openrndr.math.Vector3

/*
 * A [HalfEdgeMesh] made of other triangles: all much alike, or fewer
 */

/**
 * this, of triangles, made of fewer, [faces] of them or as near as it comes, by collapsing edges, [collapseEdge],
 * the one first that changes its shape least, as Garland and Heckbert have it in Surface Simplification Using
 * Quadric Error Metrics, 1997: each vertex has the planes of the faces that were about it, as a quadric, the sum
 * of the squares of the distances to them; an edge collapsed leaves a vertex where the sum of the two is least,
 * with that sum for its own. Along a rim a plane across each face there keeps the rim where it is. No edge is
 * collapsed where that would turn a face over, on the surface or in the texture, or leave no surface, see
 * [canCollapse]. Where it has texture
 * coordinates and [keepSeams], the seams of the texture stay where they are: the edges along which the two sides
 * have their own coordinates are collapsed along themselves only, a vertex beside a seam goes onto it and leaves
 * it where it was, and one where three seams or more meet stays. A seam is told by the coordinates differing: where
 * two sides happen to have the same along an edge, as two sides of a box each with the whole of a texture may,
 * there is none to keep. A mesh not of triangles is made so first
 */
fun HalfEdgeMesh.simplify(faces: Int, keepSeams: Boolean = true) {
    triangulate()
    val textured = keepSeams && texCoords != null
    fun seam(h: Int) = textured && face[h] >= 0 && face[twin(h)] >= 0 && (texCoord(h) != texCoord(next[twin(h)]) || texCoord(next[h]) != texCoord(twin(h)))
    fun seams(v: Int) = if (!textured) 0 else outgoing(v).count { seam(it) }
    // a quadric as the ten numbers of its matrix that differ: of the plane through p that faces along n, times weight
    fun plane(n: Vector3, p: Vector3, weight: Double): DoubleArray {
        val d = -n.dot(p)
        return doubleArrayOf(n.x * n.x, n.x * n.y, n.x * n.z, n.x * d, n.y * n.y, n.y * n.z, n.y * d, n.z * n.z, n.z * d, d * d).also { for (i in it.indices) it[i] *= weight }
    }
    fun error(q: DoubleArray, p: Vector3) = q[0] * p.x * p.x + 2 * q[1] * p.x * p.y + 2 * q[2] * p.x * p.z + 2 * q[3] * p.x + q[4] * p.y * p.y + 2 * q[5] * p.y * p.z + 2 * q[6] * p.y + q[7] * p.z * p.z + 2 * q[8] * p.z + q[9]
    val quadrics = Array(vertices) { DoubleArray(10) }
    for (f in faceList) {
        val n = faceNormal(f)
        val q = plane(n.normalized, position(origin[edge[f]]), n.length / 2.0)
        for (h in faceEdges(f)) {
            for (i in 0 until 10) quadrics[origin[h]][i] += q[i]
            // across the face along its edge on a rim, and heavy
            if (face[twin(h)] < 0) {
                val along = position(target(h)) - position(origin[h])
                val wall = plane(along.cross(n).normalized, position(origin[h]), along.squaredLength * 10.0)
                for (v in listOf(origin[h], target(h))) for (i in 0 until 10) quadrics[v][i] += wall[i]
            }
        }
    }
    // where the sum of two is least: where its slope is nothing, or if that is nowhere, the best of the two ends and their middle
    fun best(q: DoubleArray, a: Vector3, b: Vector3): Vector3 {
        val det = q[0] * (q[4] * q[7] - q[5] * q[5]) - q[1] * (q[1] * q[7] - q[5] * q[2]) + q[2] * (q[1] * q[5] - q[4] * q[2])
        val scale = kotlin.math.abs(q[0]) + kotlin.math.abs(q[4]) + kotlin.math.abs(q[7])
        if (kotlin.math.abs(det) > 1e-6 * scale * scale * scale) {
            val x = -(q[3] * (q[4] * q[7] - q[5] * q[5]) - q[1] * (q[6] * q[7] - q[5] * q[8]) + q[2] * (q[6] * q[5] - q[4] * q[8])) / det
            val y = -(q[0] * (q[6] * q[7] - q[8] * q[5]) - q[3] * (q[1] * q[7] - q[5] * q[2]) + q[2] * (q[1] * q[8] - q[6] * q[2])) / det
            val z = -(q[0] * (q[4] * q[8] - q[5] * q[6]) - q[1] * (q[1] * q[8] - q[6] * q[2]) + q[3] * (q[1] * q[5] - q[4] * q[2])) / det
            val p = Vector3(x, y, z)
            // not far off, as it is where the planes are nearly one
            if ((p - (a + b) * 0.5).length < 4.0 * (b - a).length) return p
        }
        return listOf(a, b, (a + b) * 0.5).minBy { error(q, it) }
    }
    class Candidate(val cost: Double, val h: Int, val a: Int, val b: Int, val stampA: Int, val stampB: Int, val to: Vector3)
    val stamp = IntArray(vertices)
    val queue = PriorityQueue<Candidate>(compareBy { it.cost })
    fun offer(edge: Int) {
        var h = edge
        val atOrigin = seams(origin[h]); val atTarget = seams(target(h))
        // along a seam as anywhere; onto a seam from beside it, the vertex on the seam staying; else not at all
        var stays = false
        if (atOrigin > 0 || atTarget > 0) {
            val along = seam(h)
            if (along && atOrigin == 2 && atTarget == 2) Unit
            // the one that goes is beside the seam, or on it with the edge along it; the one it goes to stays
            else if (atTarget == 0 || (along && atTarget <= 2)) stays = true
            else if (atOrigin == 0 || (along && atOrigin <= 2)) { h = twin(h); stays = true }
            else return
        }
        val a = origin[h]; val b = target(h)
        val q = DoubleArray(10) { quadrics[a][it] + quadrics[b][it] }
        val to = if (stays) position(a) else best(q, position(a), position(b))
        queue += Candidate(error(q, to), h, a, b, stamp[a], stamp[b], to)
    }
    for (h in edgeList) offer(h)
    var left = faceList.size
    while (left > faces) {
        val c = queue.poll() ?: break
        if (origin[c.h] != c.a || target(c.h) != c.b || stamp[c.a] != c.stampA || stamp[c.b] != c.stampB || !canCollapse(c.h)) continue
        // no face about either end turned over by its vertex going there
        val turned = listOf(c.a, c.b).any { v ->
            outgoing(v).any { o ->
                val j = target(o); val k = target(next[o])
                face[o] >= 0 && j != c.a && j != c.b && k != c.a && k != c.b &&
                    (position(j) - position(v)).cross(position(k) - position(v)).dot((position(j) - c.to).cross(position(k) - c.to)) <= 0.0
            }
        }
        if (turned) continue
        // nor one turned over in the texture
        val coords = collapsedTexCoords(c.h, c.to)
        if (coords.isNotEmpty()) {
            val planned = coords.toMap()
            fun area(x: Vector2, y: Vector2, z: Vector2) = (y.x - x.x) * (z.y - x.y) - (y.y - x.y) * (z.x - x.x)
            val folded = coords.any { (o, _) ->
                val f = face[o]
                f != face[c.h] && f != face[twin(c.h)] && next[next[next[o]]] == o &&
                    area(texCoord(o), texCoord(next[o]), texCoord(prev[o])).let { was -> was * area(planned[o] ?: texCoord(o), planned[next[o]] ?: texCoord(next[o]), planned[prev[o]] ?: texCoord(prev[o])) <= 1e-12 * was * was }
            }
            if (folded) continue
        }
        left -= listOf(c.h, twin(c.h)).count { face[it] >= 0 }
        collapseTo(c.h, c.to, coords)
        for (i in 0 until 10) quadrics[c.a][i] += quadrics[c.b][i]
        stamp[c.a]++
        // its edges anew, and those of the vertices next to it, as one that could not be collapsed may be now
        val near = outgoing(c.a)
        for (o in near) offer(o)
        for (o in near) for (p in outgoing(target(o))) if (target(p) != c.a) offer(p)
    }
}

/**
 * this, of triangles, made of triangles all much alike, their edges about [target] long, as Botsch and Kobbelt
 * have it in A Remeshing Approach to Multiresolution Modeling, 2004. [iterations] times: every edge longer than
 * four thirds of that split at its middle, [splitEdge] and a [splitFace] on each side; every edge shorter than
 * four fifths of it collapsed, [collapseEdge], where [canCollapse] and no face is turned over or edge made too
 * long by it; every edge flipped, [flipEdge], where that brings its four vertices nearer to six edges each, four
 * on a rim; and every vertex moved towards the middle of those next to it, within the plane it lies in. After
 * that each vertex is put where [project] has it, as back on the surface this is to stay on. Vertices on a rim
 * stay, and the edges along it are only split. With [sharp] the edges across which the surface turns by more than
 * that many degrees are kept: not flipped, collapsed along themselves only, their vertices moved along them only,
 * and those where three or more meet not at all. With [size] the length asked for differs from place to place:
 * what it gives for the middle of an edge, in place of target. The texture goes along. A mesh not of triangles is
 * made so first
 */
fun HalfEdgeMesh.remesh(target: Double, iterations: Int = 5, sharp: Double? = null, size: ((Vector3) -> Double)? = null, project: ((Vector3) -> Vector3)? = null) {
    triangulate()
    fun wanted(h: Int) = size?.invoke((position(origin[h]) + position(target(h))) * 0.5) ?: target
    fun length(h: Int) = (position(target(h)) - position(origin[h])).length
    fun onRim(v: Int) = isOnRim(v)
    fun triangle(a: Vector3, b: Vector3, c: Vector3) = (b - a).cross(c - a)
    val least = sharp?.let { kotlin.math.cos(radians(it)) }
    fun crease(h: Int) = least != null && face[h] >= 0 && face[twin(h)] >= 0 && faceNormal(face[h]).normalized.dot(faceNormal(face[twin(h)]).normalized) < least
    repeat(iterations) {
        for (h in edgeList) if (length(h) > wanted(h) * 4.0 / 3.0) {
            splitEdge(h)
            for (side in listOf(h, next[twin(h)])) if (face[side] >= 0) splitFace(side, next[next[side]])
        }
        for (e in edgeList) for (h in listOf(e, twin(e))) {
            if (origin[h] < 0 || length(h) >= wanted(h) * 4.0 / 5.0) break
            // the vertex h arrives at goes: what it was joined to is then joined to the one h leaves
            val keep = origin[h]; val gone = target(h)
            if (onRim(keep) || onRim(gone) || !canCollapse(h)) continue
            // one on a crease goes along the crease only, and one where creases meet or end not at all
            val creases = outgoing(gone).count { crease(it) }
            if (creases > 0 && !(creases == 2 && crease(h))) continue
            val to = position(keep)
            val about = outgoing(gone)
            val long = wanted(h) * 4.0 / 3.0
            if (about.any { (position(target(it)) - to).length > long }) continue
            val turned = about.any { o ->
                val b = target(o); val c = target(next[o])
                b != keep && c != keep && triangle(position(gone), position(b), position(c)).dot(triangle(to, position(b), position(c))) <= 0.0
            }
            if (turned) continue
            collapseTo(h, to)
            break
        }
        for (h in edgeList) if (origin[h] >= 0 && !isBoundary(h) && !crease(h)) {
            val a = origin[h]; val b = target(h); val c = target(next[h]); val d = target(next[twin(h)])
            fun off(v: Int, change: Int) = kotlin.math.abs(valence(v) + change - if (onRim(v)) 4 else 6)
            if (off(a, -1) + off(b, -1) + off(c, 1) + off(d, 1) >= off(a, 0) + off(b, 0) + off(c, 0) + off(d, 0)) continue
            if (outgoing(c).any { target(it) == d }) continue
            // not across a crease, and not where the two it would make are turned over or have no area
            val before = faceNormal(face[h]).normalized + faceNormal(face[twin(h)]).normalized
            if (before.length < 1.8) continue
            val one = triangle(position(c), position(d), position(b)); val other = triangle(position(d), position(c), position(a))
            if (one.dot(before) <= 1e-12 || other.dot(before) <= 1e-12) continue
            flipEdge(h)
        }
        moveWithTexCoords(vertexList.filter { !onRim(it) }.mapNotNull { v ->
            val near = outgoing(v)
            val creases = near.filter { crease(it) }
            when {
                creases.isEmpty() -> {
                    val middle = near.fold(Vector3.ZERO) { m, h -> m + position(target(h)) } / near.size.toDouble()
                    val n = vertexNormal(v)
                    val to = (middle + n * n.dot(position(v) - middle)).let { project?.invoke(it) ?: it }
                    // not to where a triangle about it is turned over, as past a corner of the rim that points inwards: half as far then, or not at all
                    fun turns(p: Vector3) = near.any { o -> face[o] >= 0 && position(target(o)).let { b -> position(target(next[o])).let { c -> triangle(position(v), b, c).dot(triangle(p, b, c)) <= 0.0 } } }
                    listOf(to, (to + position(v)) * 0.5).firstOrNull { !turns(it) }?.let { v to it }
                }
                // along its crease, towards the middle of the two next to it on that
                creases.size == 2 -> {
                    val a = position(target(creases[0])); val b = position(target(creases[1]))
                    val along = (b - a).normalized
                    v to position(v) + along * ((a + b) * 0.5 - position(v)).dot(along)
                }
                else -> null
            }
        })
    }
}
