package org.openrndr.extra.mesh.halfedge

import org.openrndr.math.Vector2
import org.openrndr.math.Vector3

/*
 * What can be asked of a [HalfEdgeMesh]: how large it is, whether it is closed, of how many parts, what a line meets,
 * what is inside it, what is next to what
 */

/** the area of a face, and of all of this */
fun HalfEdgeMesh.faceArea(f: Int): Double = faceNormal(f).length / 2.0
fun HalfEdgeMesh.area(): Double = faceList.sumOf { faceArea(it) }

/** the volume this closes in, a closed surface that faces out; less than nothing if it faces in */
fun HalfEdgeMesh.volume(): Double {
    var six = 0.0
    for (f in faceList) ears(f) { a, b, c -> six += position(origin[a]).dot(position(origin[b]).cross(position(origin[c]))) }
    return six / 6.0
}

/** the box about this: its least and its most corner */
fun HalfEdgeMesh.bounds(): Pair<Vector3, Vector3> {
    val all = vertexList.map { position(it) }
    return Vector3(all.minOf { it.x }, all.minOf { it.y }, all.minOf { it.z }) to Vector3(all.maxOf { it.x }, all.maxOf { it.y }, all.maxOf { it.z })
}

/** the half-edge from vertex [a] to vertex [b], null where no edge is between them */
fun HalfEdgeMesh.edgeBetween(a: Int, b: Int): Int? = outgoing(a).firstOrNull { target(it) == b }

/** whether this has no rim: every edge a face on both its sides */
fun HalfEdgeMesh.isClosed(): Boolean = (0 until halfEdges).none { origin[it] >= 0 && face[it] < 0 }

/** its rims, each by one of its half-edges, those with no face */
fun HalfEdgeMesh.rims(): List<Int> {
    val seen = BooleanArray(halfEdges)
    return (0 until halfEdges).filter { h -> (origin[h] >= 0 && face[h] < 0 && !seen[h]).also { if (it) for (e in loop(h)) seen[e] = true } }
}

/** the parts of this that hang together, each its faces: those that can be reached from one another across edges */
fun HalfEdgeMesh.islands(): List<List<Int>> {
    val part = IntArray(faces) { -1 }
    val parts = mutableListOf<List<Int>>()
    for (start in faceList) {
        if (part[start] >= 0) continue
        val of = mutableListOf(start); part[start] = parts.size
        var i = 0
        while (i < of.size) { for (h in faceEdges(of[i++])) { val g = face[twin(h)]; if (g >= 0 && part[g] < 0) { part[g] = parts.size; of += g } } }
        parts += of
    }
    return parts
}

/** vertices less edges plus faces: 2 for each closed part without handles, 2 less for each handle, and 1 less for each rim */
fun HalfEdgeMesh.eulerCharacteristic(): Int = vertexList.size - edgeList.size + faceList.size

/** how many handles this has, tunnels through it, when it is closed and of one part: none for a ball, one for a ring */
fun HalfEdgeMesh.genus(): Int = (2 * islands().size - eulerCharacteristic() - rims().size) / 2

/** the faces next to those of [which] and not of them: what a selection grows by */
fun HalfEdgeMesh.facesAbout(which: Collection<Int>): List<Int> {
    val of = which.toHashSet()
    return which.flatMap { f -> faceEdges(f).flatMap { h -> outgoing(origin[h]).map { face[it] } } }.filter { it >= 0 && it !in of }.distinct()
}

/** the half-edges of the faces [which] along their outline: those with a face not of them, or none, on their other side */
fun HalfEdgeMesh.outline(which: Collection<Int>): List<Int> {
    val of = which.toHashSet()
    return which.flatMap { faceEdges(it) }.filter { face[twin(it)] !in of }
}

/**
 * where the line from [from] along [way] first meets this: the face and how far along the line, in lengths of way,
 * or null where it meets none. It tries every triangle: for many lines, ask an [index] of this
 */
fun HalfEdgeMesh.raycast(from: Vector3, way: Vector3): Pair<Int, Double>? {
    var best: Pair<Int, Double>? = null
    for (f in faceList) ears(f) { x, y, z ->
        val a = position(origin[x]); val e1 = position(origin[y]) - a; val e2 = position(origin[z]) - a
        val p = way.cross(e2); val det = e1.dot(p)
        if (kotlin.math.abs(det) > 1e-14) {
            val t = from - a; val u = t.dot(p) / det
            val q = t.cross(e1); val v = way.dot(q) / det
            val far = e2.dot(q) / det
            if (u >= 0.0 && v >= 0.0 && u + v <= 1.0 && far > 0.0 && far < (best?.second ?: Double.MAX_VALUE)) best = f to far
        }
    }
    return best
}

/** whether a place is inside this, a closed surface: a line from it goes out through it an odd number of times */
fun HalfEdgeMesh.contains(place: Vector3): Boolean = index().contains(place)

/** the place on this nearest to [place], and the face it is on. It tries every triangle: for many places, ask an [index] of this */
fun HalfEdgeMesh.nearest(place: Vector3): Pair<Vector3, Int> {
    var best = Vector3.ZERO; var of = -1; var least = Double.MAX_VALUE
    for (f in faceList) ears(f) { x, y, z ->
        val q = nearestOnTriangle(place, position(origin[x]), position(origin[y]), position(origin[z]))
        val d = (q - place).squaredLength
        if (d < least) { least = d; best = q; of = f }
    }
    return best to of
}

// the place of a triangle nearest to p: in it, on an edge of it or at a corner, as Ericson has it in Real-Time Collision Detection
internal fun nearestOnTriangle(p: Vector3, a: Vector3, b: Vector3, c: Vector3): Vector3 {
    val ab = b - a; val ac = c - a; val ap = p - a
    val d1 = ab.dot(ap); val d2 = ac.dot(ap)
    if (d1 <= 0.0 && d2 <= 0.0) return a
    val bp = p - b; val d3 = ab.dot(bp); val d4 = ac.dot(bp)
    if (d3 >= 0.0 && d4 <= d3) return b
    val vc = d1 * d4 - d3 * d2
    if (vc <= 0.0 && d1 >= 0.0 && d3 <= 0.0) return a + ab * (d1 / (d1 - d3))
    val cp = p - c; val d5 = ab.dot(cp); val d6 = ac.dot(cp)
    if (d6 >= 0.0 && d5 <= d6) return c
    val vb = d5 * d2 - d1 * d6
    if (vb <= 0.0 && d2 >= 0.0 && d6 <= 0.0) return a + ac * (d2 / (d2 - d6))
    val va = d3 * d6 - d5 * d4
    if (va <= 0.0 && d4 - d3 >= 0.0 && d5 - d6 >= 0.0) return b + (c - b) * ((d4 - d3) / ((d4 - d3) + (d5 - d6)))
    val sum = va + vb + vc
    return a + ab * (vb / sum) + ac * (vc / sum)
}

// how much the place of the face f nearest to p is of each of three of its vertices: those of the triangle of it that place is on, the weights adding up to 1
internal fun HalfEdgeMesh.weightsOnFace(f: Int, p: Vector3): Pair<IntArray, DoubleArray> {
    var corners = intArrayOf(origin[edge[f]], origin[edge[f]], origin[edge[f]]); var weights = doubleArrayOf(1.0, 0.0, 0.0)
    var least = Double.MAX_VALUE
    ears(f) { x, y, z ->
        val a = position(origin[x]); val b = position(origin[y]); val c = position(origin[z])
        val q = nearestOnTriangle(p, a, b, c)
        val d = (q - p).squaredLength
        val u = b - a; val v = c - a; val w = q - a
        val uu = u.dot(u); val uv = u.dot(v); val vv = v.dot(v); val wu = w.dot(u); val wv = w.dot(v)
        val det = uu * vv - uv * uv
        if (d < least && det > 0.0) {
            val s = (vv * wu - uv * wv) / det; val t = (uu * wv - uv * wu) / det
            least = d; corners = intArrayOf(origin[x], origin[y], origin[z]); weights = doubleArrayOf(1.0 - s - t, s, t)
        }
    }
    return corners to weights
}

/**
 * the texture coordinate a place in the plane of a face has: by the straight map from the plane to the texture that
 * fits the corners of the face best, which for a triangle is the one through its three corners
 */
fun HalfEdgeMesh.texCoordAt(f: Int, place: Vector3): Vector2 {
    if (texCoords == null) return Vector2.ZERO
    val n = faceNormal(f).normalized
    val u = (if (kotlin.math.abs(n.x) < 0.9) Vector3.UNIT_X else Vector3.UNIT_Y).cross(n).normalized
    val v = n.cross(u)
    val round = faceEdges(f)
    val at = position(origin[round[0]])
    // for each of its two coordinates a x + b y + c, least squares over the corners
    var xx = 0.0; var xy = 0.0; var yy = 0.0; var x1 = 0.0; var y1 = 0.0
    var sx = Vector2.ZERO; var sy = Vector2.ZERO; var s1 = Vector2.ZERO
    for (h in round) {
        val p = position(origin[h]) - at; val x = p.dot(u); val y = p.dot(v); val t = texCoord(h)
        xx += x * x; xy += x * y; yy += y * y; x1 += x; y1 += y
        sx += t * x; sy += t * y; s1 += t
    }
    val count = round.size.toDouble()
    val det = xx * (yy * count - y1 * y1) - xy * (xy * count - y1 * x1) + x1 * (xy * y1 - yy * x1)
    if (kotlin.math.abs(det) < 1e-18) return s1 / count
    val a = (sx * (yy * count - y1 * y1) - sy * (xy * count - y1 * x1) + s1 * (xy * y1 - yy * x1)) / det
    val b = (sy * (xx * count - x1 * x1) - sx * (xy * count - x1 * y1) + s1 * (x1 * xy - xx * y1)) / det
    val c = (s1 - a * x1 - b * y1) / count
    val p = place - at
    return a * p.dot(u) + b * p.dot(v) + c
}

/**
 * how curved the surface is at a vertex, the way Gauss has it: what the corners of the faces about it lack of a
 * whole turn, over the third of their area that is the vertex's; none on a plane or a cylinder, more than none on a
 * ball, less in a saddle. On a rim, what they lack of a half turn
 */
fun HalfEdgeMesh.gaussianCurvature(v: Int): Double {
    var corners = 0.0; var area = 0.0; var rim = false
    for (h in outgoing(v)) {
        if (face[h] < 0) { rim = true; continue }
        val p = position(v); val a = (position(target(h)) - p).normalized; val b = (position(origin[prev[h]]) - p).normalized
        corners += kotlin.math.acos(a.dot(b).coerceIn(-1.0, 1.0))
        area += faceArea(face[h]) / sides(face[h])
    }
    return ((if (rim) kotlin.math.PI else 2.0 * kotlin.math.PI) - corners) / area.coerceAtLeast(1e-18)
}

/**
 * how curved the surface is at a vertex, the mean of the most and the least it bends: by the cotangents of the
 * angles across its edges, as Meyer, Desbrun, Schröder and Barr have it in Discrete Differential-Geometry
 * Operators for Triangulated 2-Manifolds, 2003. More than none where it bulges out, less where it bulges in. Of
 * triangles; across a face of more sides the edge counts as if the angle were a right one
 */
fun HalfEdgeMesh.meanCurvature(v: Int): Double {
    fun across(h: Int): Double {
        if (face[h] < 0 || next[next[next[h]]] != h) return 0.0
        val k = position(origin[prev[h]])
        val a = position(origin[h]) - k; val b = position(target(h)) - k
        return a.dot(b) / a.cross(b).length.coerceAtLeast(1e-18)
    }
    var sum = Vector3.ZERO; var area = 0.0
    for (h in outgoing(v)) {
        sum += (position(v) - position(target(h))) * (across(h) + across(twin(h)))
        if (face[h] >= 0) area += faceArea(face[h]) / sides(face[h])
    }
    val bend = sum.length / (4.0 * area.coerceAtLeast(1e-18))
    return if (sum.dot(vertexNormal(v)) >= 0.0) bend else -bend
}

/**
 * how far every vertex is from the nearest of the vertices [from], going along edges, as Dijkstra has it: for
 * each number of a vertex the distance, endless for those that cannot be reached
 */
fun HalfEdgeMesh.distances(from: Collection<Int>): DoubleArray = reach(from).first

/** the shortest way along edges from the vertex [from] to the vertex [to], as the half-edges it goes along; none where there is no way */
fun HalfEdgeMesh.path(from: Int, to: Int): List<Int> {
    val (far, by) = reach(listOf(from))
    if (far[to] == Double.POSITIVE_INFINITY) return emptyList()
    val way = ArrayList<Int>()
    var v = to
    while (v != from) { way += by[v]; v = origin[by[v]] }
    return way.reversed()
}

// for each vertex how far it is from the nearest of those of from along edges, and the half-edge it is reached by
private fun HalfEdgeMesh.reach(from: Collection<Int>): Pair<DoubleArray, IntArray> {
    val far = DoubleArray(vertices) { Double.POSITIVE_INFINITY }
    val by = IntArray(vertices) { -1 }
    val queue = DistanceHeap()
    for (v in from) { far[v] = 0.0; queue.add(0.0, v) }
    while (queue.isNotEmpty()) {
        val d = queue.leastDistance(); val v = queue.removeLeast()
        if (d > far[v]) continue
        for (h in outgoing(v)) {
            val w = target(h)
            val to = d + (position(w) - position(v)).length
            if (to < far[w]) { far[w] = to; by[w] = h; queue.add(to, w) }
        }
    }
    return far to by
}

// vertices by their distances, the nearest first, in a binary heap, as java.util.PriorityQueue would have them
internal class DistanceHeap {
    private var distances = DoubleArray(16)
    private var items = IntArray(16)
    private var size = 0

    fun isNotEmpty() = size > 0
    fun leastDistance() = distances[0]

    fun add(distance: Double, item: Int) {
        if (size == items.size) { distances = distances.copyOf(size * 2); items = items.copyOf(size * 2) }
        var i = size++
        while (i > 0) {
            val parent = (i - 1) / 2
            if (distances[parent] <= distance) break
            distances[i] = distances[parent]; items[i] = items[parent]; i = parent
        }
        distances[i] = distance; items[i] = item
    }

    fun removeLeast(): Int {
        val least = items[0]
        size--
        val distance = distances[size]; val item = items[size]
        var i = 0
        while (true) {
            var child = 2 * i + 1
            if (child >= size) break
            if (child + 1 < size && distances[child + 1] < distances[child]) child++
            if (distances[child] >= distance) break
            distances[i] = distances[child]; items[i] = items[child]; i = child
        }
        distances[i] = distance; items[i] = item
        return least
    }
}
