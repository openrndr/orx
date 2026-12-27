package org.openrndr.extra.mesh.halfedge

import org.openrndr.math.Vector2
import org.openrndr.math.Vector3
import kotlin.math.floor

/*
 * Surfaces from a network of curves: where [loft] takes sections one after another along one way, a form that
 * branches, loops over or comes to a point is drawn as curves that meet, and filled between them. Each field of the
 * network, the curves round it, is filled with a patch, a grid of points, [between]; patches that share a curve are
 * one mesh along it, [patches]. The mesh is a cage for [subdivide], which rounds it across the curves, unless they are
 * given as sharp, [edgesAlong]; and [pullThrough] has the rounded surface go through the curves as they were drawn,
 * not inside of them.
 */

/**
 * the field between the curves [sides] filled: the curves round it one after another, each from either end, each as
 * the points along it, the ends of one where the next begins. Between four, a patch of Coons, a grid of points whose
 * rims are the curves and which within is as far between them as it is across: the two across from one another of
 * as many points. Between three, five or more, a patch for each corner, from it to the middles of the two curves that
 * meet there and to the middle of the field: all the curves then of as many points, an odd number, that they have a
 * middle. A curve may be one point given as often as the curve across from it has points: a field that comes to a
 * point there. Each patch as its rows, for [patches]
 */
fun between(sides: List<List<Vector3>>, merge: Double = 1e-6): List<List<List<Vector3>>> {
    require(sides.size >= 3) { "a field between three curves at least" }
    require(sides.all { it.size >= 2 }) { "curves of two points at least" }
    // round it, each curve turned so that it begins where the one before ends
    val round = ArrayList<List<Vector3>>()
    val n = sides.size
    val scale = sides.flatten().let { all -> all.maxOf { (it - all[0]).length } }.coerceAtLeast(1e-12)
    fun same(a: Vector3, b: Vector3) = (a - b).length <= maxOf(merge, 1e-9 * scale)
    // the first so that its end is an end of the second
    round += sides[0].let { s -> if (same(s.last(), sides[1].first()) || same(s.last(), sides[1].last())) s else s.reversed() }
    for (k in 1 until n) {
        val s = sides[k]
        val from = round[k - 1].last()
        round += when {
            same(s.first(), from) -> s
            same(s.last(), from) -> s.reversed()
            else -> throw IllegalArgumentException("curve $k does not begin where curve ${k - 1} ends")
        }
    }
    require(same(round.last().last(), round[0].first())) { "the curves do not come round to where they began" }
    if (n == 4) {
        val south = round[0]; val east = round[1]; val north = round[2].reversed(); val west = round[3].reversed()
        require(south.size == north.size && east.size == west.size) { "curves across from one another of as many points: ${south.size} and ${north.size}, ${east.size} and ${west.size}" }
        return listOf(coons(south, east, north, west))
    }
    val count = round[0].size
    require(round.all { it.size == count } && count % 2 == 1) { "between ${n} curves, all of as many points, an odd number: ${round.map { it.size }}" }
    val half = count / 2
    val corners = round.map { it.first() }
    val middles = round.map { it[half] }
    // the middle of the field as that of a patch of Coons is: twice the mean of the middles of its sides less the mean of its corners
    val middle = middles.reduce { a, b -> a + b } / n.toDouble() * 2.0 - corners.reduce { a, b -> a + b } / n.toDouble()
    val spokes = middles.map { m -> (0..half).map { m + (middle - m) * (it.toDouble() / half) } }
    return (0 until n).map { k ->
        val before = (k + n - 1) % n
        // from the corner along its curve to that curve's middle, on to the middle of the field, and from the corner back along the curve before
        coons(round[k].subList(0, half + 1), spokes[k], spokes[before], round[before].subList(half, count).reversed())
    }
}

/**
 * the patch of Coons between four curves: [south] and [north] from west to east, [west] and [east] from south to
 * north, meeting at the corners; its rows from south to north, each from west to east. A point of it is that far
 * between south and north, and that far between west and east, less what the corners alone would have there
 */
fun coons(south: List<Vector3>, east: List<Vector3>, north: List<Vector3>, west: List<Vector3>): List<List<Vector3>> {
    require(south.size == north.size && east.size == west.size) { "curves across from one another of as many points" }
    val nu = south.size - 1; val nv = west.size - 1
    // how far along each point is, by the mean of the two curves across from one another, so that points crowded on both stay crowded between
    fun along(a: List<Vector3>, b: List<Vector3>): DoubleArray {
        val t = DoubleArray(a.size)
        for (i in 1 until a.size) t[i] = t[i - 1] + ((a[i] - a[i - 1]).length + (b[i] - b[i - 1]).length)
        val whole = t.last()
        return if (whole <= 1e-12) DoubleArray(a.size) { it.toDouble() / (a.size - 1) } else DoubleArray(a.size) { t[it] / whole }
    }
    val us = along(south, north); val vs = along(west, east)
    val sw = south[0]; val se = south[nu]; val nw = north[0]; val ne = north[nu]
    return (0..nv).map { j ->
        val v = vs[j]
        (0..nu).map { i ->
            val u = us[i]
            when {
                j == 0 -> south[i]
                j == nv -> north[i]
                i == 0 -> west[j]
                i == nu -> east[j]
                else -> south[i] * (1.0 - v) + north[i] * v + west[j] * (1.0 - u) + east[j] * u -
                    (sw * ((1.0 - u) * (1.0 - v)) + se * (u * (1.0 - v)) + nw * ((1.0 - u) * v) + ne * (u * v))
            }
        }
    }
}

/**
 * one mesh of the patches [grids], each a grid of points as its rows: points of theirs within [merge] of one another
 * are one vertex, so that patches with a curve in common, point for point, are joined along it, and a row or a side
 * that is one point given over and over is a point the patch comes to, its faces there triangles. The patches are
 * turned to face the same way across the curves they share, the first as [loft] has it: seen from the side that
 * along its rows crossed with from row to row points to; [flipped] turns all of them over. The group of a face is
 * the number of its patch; texture coordinates across each patch from 0 to 1 along its rows and from row to row
 */
fun HalfEdgeMesh.Companion.patches(grids: List<List<List<Vector3>>>, merge: Double = 1e-6, flipped: Boolean = false): HalfEdgeMesh {
    require(grids.isNotEmpty()) { "a patch at least" }
    for (g in grids) require(g.size >= 2 && g[0].size >= 2 && g.all { it.size == g[0].size }) { "patches of two rows of two points at least, rows of as many points" }
    // the vertices: a point within merge of one before it is that one
    val positions = ArrayList<Vector3>()
    val cells = HashMap<Triple<Long, Long, Long>, MutableList<Int>>()
    val cell = merge.coerceAtLeast(1e-12) * 2.0
    fun key(p: Vector3) = Triple(floor(p.x / cell).toLong(), floor(p.y / cell).toLong(), floor(p.z / cell).toLong())
    fun vertex(p: Vector3): Int {
        val (cx, cy, cz) = key(p)
        for (dx in -1L..1L) for (dy in -1L..1L) for (dz in -1L..1L)
            cells[Triple(cx + dx, cy + dy, cz + dz)]?.firstOrNull { (positions[it] - p).length <= merge }?.let { return it }
        positions += p
        cells.getOrPut(Triple(cx, cy, cz)) { ArrayList() } += positions.size - 1
        return positions.size - 1
    }
    class Face(val corners: IntArray, val coords: List<Vector2>, val patch: Int)
    val faces = ArrayList<Face>()
    val ofPatch = grids.indices.map { ArrayList<Face>() }
    for ((k, g) in grids.withIndex()) {
        val ids = g.map { row -> row.map { vertex(it) } }
        val m = g.size - 1; val n = g[0].size - 1
        for (j in 0 until m) for (i in 0 until n) {
            val round = listOf(Triple(ids[j][i], i, j), Triple(ids[j][i + 1], i + 1, j), Triple(ids[j + 1][i + 1], i + 1, j + 1), Triple(ids[j + 1][i], i, j + 1))
            // corners made one where the patch comes to a point
            val kept = round.filterIndexed { c, t -> t.first != round[(c + 3) % 4].first }.distinctBy { it.first }
            if (kept.size < 3) continue
            val f = Face(kept.map { it.first }.toIntArray(), kept.map { Vector2(it.second.toDouble() / n, it.third.toDouble() / m) }, k)
            faces += f; ofPatch[k] += f
        }
    }
    // turned the same way: two patches along an edge go along it opposite ways
    val along = HashMap<Pair<Int, Int>, MutableList<Pair<Int, Boolean>>>()
    for ((k, fs) in ofPatch.withIndex()) for (f in fs) for (c in f.corners.indices) {
        val a = f.corners[c]; val b = f.corners[(c + 1) % f.corners.size]
        along.getOrPut(minOf(a, b) to maxOf(a, b)) { ArrayList() } += k to (a < b)
    }
    val turned = arrayOfNulls<Boolean>(grids.size)
    val next = HashMap<Int, MutableList<Pair<Int, Boolean>>>()
    for (users in along.values) for (x in users) for (y in users) if (x.first != y.first)
        // the same way along it as given: one of the two is to be turned
        next.getOrPut(x.first) { ArrayList() } += y.first to (x.second == y.second)
    for (start in grids.indices) {
        if (turned[start] != null) continue
        turned[start] = false
        val queue = ArrayDeque(listOf(start))
        while (queue.isNotEmpty()) {
            val k = queue.removeFirst()
            for ((other, differs) in next[k].orEmpty()) {
                val to = turned[k]!! != differs
                when (turned[other]) {
                    null -> { turned[other] = to; queue += other }
                    to -> {}
                    else -> throw IllegalArgumentException("patches $k and $other cannot face the same way: a surface with one side only")
                }
            }
        }
    }
    val polygons = ArrayList<IntArray>(); val coords = ArrayList<List<Vector2>>(); val groups = ArrayList<Int>()
    for (f in faces) {
        if (turned[f.patch]!! != flipped) { polygons += f.corners.reversedArray(); coords += f.coords.reversed() }
        else { polygons += f.corners; coords += f.coords }
        groups += f.patch
    }
    return of(positions, polygons, coords, groups)
}

/**
 * the edges of the mesh that lie along [curve], the line through its points: those whose two ends and whose middle
 * are within [within] of it, a half-edge of each. For the edges of a cage of [patches] along one of the curves it was
 * drawn from, to have [subdivide] keep it as a crease
 */
fun HalfEdgeMesh.edgesAlong(curve: List<Vector3>, within: Double = 1e-4): List<Int> {
    require(curve.size >= 2) { "a curve of two points at least" }
    fun far(p: Vector3): Double = (0 until curve.size - 1).minOf { k ->
        val a = curve[k]; val d = curve[k + 1] - a
        val t = if (d.squaredLength <= 1e-24) 0.0 else ((p - a).dot(d) / d.squaredLength).coerceIn(0.0, 1.0)
        (p - (a + d * t)).length
    }
    val near = vertexList.filter { far(position(it)) <= within }.toHashSet()
    return edgeList.filter { h -> origin[h] in near && target(h) in near && far((position(origin[h]) + position(target(h))) * 0.5) <= within }
}

/**
 * the vertices moved so that the surface [subdivide] makes of the mesh goes through where they are now: a cage drawn
 * along curves is rounded to inside of them, and after this through them. By moving each by as much as the surface
 * misses it, the surface taken as the mesh subdivided [times] times, with the creases [sharpness] has, and that
 * [rounds] times over; it gives by how much the surface still misses, at most
 */
fun HalfEdgeMesh.pullThrough(times: Int = 3, rounds: Int = 30, sharpness: Map<Int, Double> = emptyMap()): Double {
    val own = vertexList
    val through = own.map { position(it) }
    var miss = 0.0
    for (round in 0..rounds) {
        val fine = copy()
        var s = sharpness
        repeat(times) { s = fine.subdivide(s) }
        miss = own.indices.maxOf { (through[it] - fine.position(own[it])).length }
        if (round == rounds || miss <= 1e-9) break
        for ((i, v) in own.withIndex()) position(v, position(v) + (through[i] - fine.position(v)))
    }
    return miss
}
