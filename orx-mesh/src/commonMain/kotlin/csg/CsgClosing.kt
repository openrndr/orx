package org.openrndr.extra.mesh.csg

import org.openrndr.extra.mesh.IndexedPolygon
import org.openrndr.extra.mesh.MeshData
import org.openrndr.extra.mesh.VertexData
import org.openrndr.math.Vector2
import org.openrndr.math.Vector3
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sqrt

/*
 * Closing the result of a CSG operation. The trees of csg.js leave its polygons a soup: corners that should be one
 * differ by rounding, a polygon split along an edge leaves its neighbour whole, with a corner on its edge, points within
 * the epsilon of a plane count as on it without being moved there, and splits leave slivers thinner than the epsilon.
 * [closedPolygons] mends these in doubles: it welds corners within the epsilon into one, moves each onto the planes of
 * its polygons, puts every corner that lies on an edge of a polygon into it, and drops polygons thinner than the
 * epsilon, so that a solid made of closed meshes is made a closed mesh again, every edge shared by two polygons that
 * run along it the opposite way.
 */

/** polygons by the indices of their corners in [positions], and the corners themselves, with normals and coordinates */
private class ClosedPolygons(
    val positions: List<Vector3>,
    val indices: List<IntArray>,
    val corners: List<List<CsgVertex>>,
    val planes: List<CsgPlane>
)

/** a grid of cells of [size] in which points are found by where they are */
private class PointGrid(val size: Double) {
    private val cells = HashMap<Long, MutableList<Int>>()

    private fun cell(v: Double) = floor(v / size).toLong()
    private fun key(x: Long, y: Long, z: Long) = (x * 73856093L) xor (y * 19349663L) xor (z * 83492791L)

    fun add(index: Int, p: Vector3) {
        cells.getOrPut(key(cell(p.x), cell(p.y), cell(p.z))) { ArrayList(2) } += index
    }

    /** every point in the cells that [min] to [max] overlaps, and possibly some others */
    fun near(min: Vector3, max: Vector3, action: (Int) -> Unit) {
        for (x in cell(min.x)..cell(max.x)) for (y in cell(min.y)..cell(max.y)) for (z in cell(min.z)..cell(max.z)) {
            cells[key(x, y, z)]?.forEach(action)
        }
    }
}

/** the root of [i] in the forest of [parent], its path shortened on the way */
private fun root(parent: IntArray, i: Int): Int {
    var r = i
    while (parent[r] != r) r = parent[r]
    var j = i
    while (parent[j] != r) { val next = parent[j]; parent[j] = r; j = next }
    return r
}

/** the points of [p] within [epsilon] of each other, also through others, as one: for each its group, and the groups */
private fun weld(p: List<Vector3>, epsilon: Double): Pair<IntArray, Int> {
    val parent = IntArray(p.size) { it }
    val grid = PointGrid(epsilon)
    val reach = Vector3(epsilon, epsilon, epsilon)
    val e2 = epsilon * epsilon
    for (i in p.indices) {
        grid.near(p[i] - reach, p[i] + reach) { j ->
            if (p[i].squaredDistanceTo(p[j]) <= e2) {
                val a = root(parent, i); val b = root(parent, j)
                if (a != b) parent[max(a, b)] = minOf(a, b)
            }
        }
        grid.add(i, p[i])
    }
    val group = IntArray(p.size) { -1 }
    var groups = 0
    val ofRoot = IntArray(p.size) { -1 }
    for (i in p.indices) {
        val r = root(parent, i)
        if (ofRoot[r] < 0) ofRoot[r] = groups++
        group[i] = ofRoot[r]
    }
    return group to groups
}

/** [corners] without corners that repeat the one before, nor spikes that go out and back along one edge */
private fun withoutRepeats(indices: List<Int>, corners: List<CsgVertex>): Pair<List<Int>, List<CsgVertex>> {
    val i = indices.toMutableList()
    val c = corners.toMutableList()
    var changed = true
    while (changed && i.size >= 3) {
        changed = false
        for (k in i.indices) {
            val next = (k + 1) % i.size
            if (i[k] == i[next]) { i.removeAt(next); c.removeAt(next); changed = true; break }
            val after = (k + 2) % i.size
            if (i.size > 3 && i[k] == i[after]) {
                // k, next, k: the spike to next and back is no part of the polygon
                val drop = listOf(next, after).sortedDescending()
                for (d in drop) { i.removeAt(d); c.removeAt(d) }
                changed = true
                break
            }
        }
    }
    return i to c
}

/**
 * The point closest to [p] that is on all of [planes] as far as they agree, by least squares, held to [p] where they
 * leave it free; null when that is further than [limit] from [p]
 */
private fun onPlanes(p: Vector3, planes: List<CsgPlane>, limit: Double): Vector3? {
    // minimise the sum of (n.x - w)^2 + lambda |x - p|^2, in x - p
    val lambda = 1e-3
    var a00 = lambda; var a01 = 0.0; var a02 = 0.0; var a11 = lambda; var a12 = 0.0; var a22 = lambda
    var b0 = 0.0; var b1 = 0.0; var b2 = 0.0
    for (plane in planes) {
        val n = plane.normal
        val r = plane.w - n.dot(p)
        a00 += n.x * n.x; a01 += n.x * n.y; a02 += n.x * n.z
        a11 += n.y * n.y; a12 += n.y * n.z; a22 += n.z * n.z
        b0 += n.x * r; b1 += n.y * r; b2 += n.z * r
    }
    val c00 = a11 * a22 - a12 * a12
    val c01 = a02 * a12 - a01 * a22
    val c02 = a01 * a12 - a02 * a11
    val det = a00 * c00 + a01 * c01 + a02 * c02
    if (abs(det) < 1e-30) return null
    val c11 = a00 * a22 - a02 * a02
    val c12 = a01 * a02 - a00 * a12
    val c22 = a00 * a11 - a01 * a01
    val d = Vector3(
        (c00 * b0 + c01 * b1 + c02 * b2) / det,
        (c01 * b0 + c11 * b1 + c12 * b2) / det,
        (c02 * b0 + c12 * b1 + c22 * b2) / det
    )
    return if (d.length <= limit) p + d else null
}

/** whether the corners [indices] of [positions] lie within [epsilon] of a line: a polygon thinner than that */
private fun isThin(indices: List<Int>, positions: List<Vector3>, epsilon: Double): Boolean {
    var a = 0; var b = 0; var longest = -1.0
    for (i in indices.indices) for (j in i + 1 until indices.size) {
        val d = positions[indices[i]].squaredDistanceTo(positions[indices[j]])
        if (d > longest) { longest = d; a = i; b = j }
    }
    if (longest <= epsilon * epsilon) return true
    val pa = positions[indices[a]]
    val axis = (positions[indices[b]] - pa) / sqrt(longest)
    return indices.all { val v = positions[it] - pa; (v - axis * v.dot(axis)).length < epsilon }
}

/** the polygons of [solid] closed, see above */
private fun closedPolygons(solid: Solid, epsilon: Double): ClosedPolygons {
    val source = solid.polygons
    val points = ArrayList<Vector3>()
    for (p in source) for (v in p.vertices) points += v.position
    val (group, groups) = weld(points, epsilon)

    // the place of a group: the mean of its points
    val sum = Array(groups) { Vector3.ZERO }
    val count = IntArray(groups)
    for (i in points.indices) { sum[group[i]] += points[i]; count[group[i]]++ }
    val positions = MutableList(groups) { sum[it] / count[it].toDouble() }

    var indices = ArrayList<List<Int>>()
    var corners = ArrayList<List<CsgVertex>>()
    var planes = ArrayList<CsgPlane>()
    var k = 0
    for (p in source) {
        val (i, c) = withoutRepeats(p.vertices.indices.map { group[k + it] }, p.vertices)
        k += p.vertices.size
        if (i.size >= 3) { indices += i; corners += c; planes += p.plane }
    }

    // each place moved onto the planes of its polygons that it lies on, within the epsilon
    val planesAt = Array(groups) { ArrayList<CsgPlane>(4) }
    for (n in indices.indices) for (i in indices[n]) {
        val plane = planes[n]
        if (planesAt[i].none { it.normal.squaredDistanceTo(plane.normal) < 1e-18 && abs(it.w - plane.w) < 1e-12 }) {
            planesAt[i] += plane
        }
    }
    for (i in 0 until groups) {
        val on = planesAt[i].filter { abs(it.normal.dot(positions[i]) - it.w) <= 2 * epsilon }
        if (on.isNotEmpty()) onPlanes(positions[i], on, 2 * epsilon)?.let { positions[i] = it }
    }

    // the places that lie on an edge of a polygon put into it, in order along it
    var lengths = 0.0
    var edges = 0
    for (i in indices) for (n in i.indices) { lengths += positions[i[n]].distanceTo(positions[i[(n + 1) % i.size]]); edges++ }
    val grid = PointGrid(max(lengths / max(edges, 1), 4 * epsilon))
    val used = BooleanArray(groups)
    for (i in indices) for (v in i) used[v] = true
    for (v in 0 until groups) if (used[v]) grid.add(v, positions[v])
    val reach = Vector3(epsilon, epsilon, epsilon)
    val onEdge = HashMap<Long, List<Pair<Int, Double>>>()
    fun between(a: Int, b: Int): List<Pair<Int, Double>> = onEdge.getOrPut(a.toLong() * groups + b) {
        val pa = positions[a]; val pb = positions[b]
        val ab = pb - pa
        val length2 = ab.squaredLength
        val min = Vector3(minOf(pa.x, pb.x), minOf(pa.y, pb.y), minOf(pa.z, pb.z)) - reach
        val max = Vector3(maxOf(pa.x, pb.x), maxOf(pa.y, pb.y), maxOf(pa.z, pb.z)) + reach
        val found = ArrayList<Pair<Int, Double>>()
        if (length2 > 0.0) grid.near(min, max) { v ->
            if (v != a && v != b) {
                val t = (positions[v] - pa).dot(ab) / length2
                if (t > 0.0 && t < 1.0 &&
                    positions[v].distanceTo(pa) > epsilon && positions[v].distanceTo(pb) > epsilon &&
                    positions[v].distanceTo(pa + ab * t) < epsilon
                ) found += v to t
            }
        }
        found.sortedBy { it.second }
    }
    val splitIndices = ArrayList<List<Int>>(indices.size)
    val splitCorners = ArrayList<List<CsgVertex>>(indices.size)
    for (n in indices.indices) {
        val i = indices[n]; val c = corners[n]
        val ni = ArrayList<Int>(i.size); val nc = ArrayList<CsgVertex>(i.size)
        for (e in i.indices) {
            val f = (e + 1) % i.size
            ni += i[e]; nc += c[e]
            for ((v, t) in between(i[e], i[f])) {
                ni += v
                nc += c[e].towards(c[f], t)
            }
        }
        splitIndices += ni; splitCorners += nc
    }
    indices = splitIndices; corners = splitCorners

    // polygons thinner than the epsilon dropped, their corners are in the edges of their neighbours now
    val keptIndices = ArrayList<IntArray>(indices.size)
    val keptCorners = ArrayList<List<CsgVertex>>(indices.size)
    val keptPlanes = ArrayList<CsgPlane>(indices.size)
    for (n in indices.indices) {
        val (i, c) = withoutRepeats(indices[n], corners[n])
        if (i.size >= 3 && !isThin(i, positions, epsilon)) {
            keptIndices += i.toIntArray()
            keptCorners += c.mapIndexed { m, v -> CsgVertex(positions[i[m]], v.normal, v.texCoord) }
            keptPlanes += planes[n]
        }
    }
    planes = keptPlanes
    return ClosedPolygons(positions, keptIndices, keptCorners, planes)
}

/**
 * This solid closed: corners within [epsilon] of each other made one, at one place in doubles, each moved onto the
 * planes of its polygons, every corner that lies on an edge of a polygon put into that polygon, and polygons thinner
 * than [epsilon] dropped. Where the solids combined were closed, every edge of the result is then shared by two of
 * its polygons, along it the opposite way, at exactly the same places. Polygons stay whole, with the corners put into
 * their edges, which lie in a line with their neighbours.
 */
fun Solid.closed(epsilon: Double = 1e-5): Solid {
    val c = closedPolygons(this, epsilon)
    return Solid(c.corners.indices.map { CsgPolygon(c.corners[it], c.planes[it]) })
}

/**
 * This solid as a closed mesh, see [closed]: one position for each place, shared by the polygons that meet there, in
 * doubles, and the normals and texture coordinates of the corners of each polygon its own; every polygon of the
 * solid one polygon of the mesh, not triangulated
 */
fun Solid.toClosedMeshData(epsilon: Double = 1e-5): MeshData {
    val c = closedPolygons(this, epsilon)
    // the places no polygon kept are left out
    val index = IntArray(c.positions.size) { -1 }
    val positions = ArrayList<Vector3>()
    for (i in c.indices) for (v in i) if (index[v] < 0) { index[v] = positions.size; positions += c.positions[v] }
    val normals = ArrayList<Vector3>()
    val textureCoords = ArrayList<Vector2>()
    val polygons = ArrayList<IndexedPolygon>(c.indices.size)
    for (n in c.indices.indices) {
        val corners = List(c.indices[n].size) { normals.size + it }
        for (v in c.corners[n]) {
            normals += v.normal.let { if (it.squaredLength > 1e-24) it.normalized else c.planes[n].normal }
            textureCoords += v.texCoord
        }
        polygons += IndexedPolygon(c.indices[n].map { index[it] }, corners, emptyList(), corners, emptyList(), emptyList())
    }
    return MeshData(VertexData(positions, textureCoords, emptyList(), normals), polygons)
}
