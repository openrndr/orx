package org.openrndr.extra.mesh.halfedge

import org.openrndr.math.Vector2
import org.openrndr.math.Vector3
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * Surfaces from curves: a skin through sections, a section along a path, a section between two rails. Each is a
 * mesh of quads whose edges go along the sections and along the way from one to the next, a cage for [subdivide]
 * as much as a surface itself: the loops of its edges follow the form, which is what is cut into panels after.
 */

/**
 * [count] points along the smooth curve through [points], evenly far apart along it: a spline of Catmull and Rom
 * through them, centripetal, which does not overshoot where they are unevenly apart; [closed] for a curve that comes
 * back to its first point, which is then not given again at its end
 */
fun curveThrough(points: List<Vector3>, count: Int, closed: Boolean = false): List<Vector3> {
    require(points.size >= 2) { "a curve through two points at least" }
    val n = points.size
    fun p(i: Int) = if (closed) points[floorMod(i, n)] else when {
        // beyond its ends, as far again the way it comes in and goes out
        i < 0 -> points[0] * 2.0 - points[1]
        i >= n -> points[n - 1] * 2.0 - points[n - 2]
        else -> points[i]
    }
    val spans = if (closed) n else n - 1
    val fine = ArrayList<Vector3>()
    val steps = 24
    for (s in 0 until spans) {
        val p0 = p(s - 1); val p1 = p(s); val p2 = p(s + 1); val p3 = p(s + 2)
        // the knots by the root of how far apart the points are
        val t1 = sqrt((p1 - p0).length).coerceAtLeast(1e-6)
        val t2 = t1 + sqrt((p2 - p1).length).coerceAtLeast(1e-6)
        val t3 = t2 + sqrt((p3 - p2).length).coerceAtLeast(1e-6)
        for (k in 0 until steps) {
            val t = t1 + (t2 - t1) * k / steps
            val a1 = p0 * ((t1 - t) / t1) + p1 * (t / t1)
            val a2 = p1 * ((t2 - t) / (t2 - t1)) + p2 * ((t - t1) / (t2 - t1))
            val a3 = p2 * ((t3 - t) / (t3 - t2)) + p3 * ((t - t2) / (t3 - t2))
            val b1 = a1 * ((t2 - t) / t2) + a2 * (t / t2)
            val b2 = a2 * ((t3 - t) / (t3 - t1)) + a3 * ((t - t1) / (t3 - t1))
            fine += b1 * ((t2 - t) / (t2 - t1)) + b2 * ((t - t1) / (t2 - t1))
        }
    }
    if (!closed) fine += points[n - 1]
    return fine.evenly(count, closed)
}

/**
 * [count] points along the line through these, evenly far apart along it, its first and, unless [closed], its last
 * among them; closed, round it and back to the first, which is not given again
 */
fun List<Vector3>.evenly(count: Int, closed: Boolean = false): List<Vector3> {
    require(size >= 2 && count >= 2) { "two points at least, to and from" }
    val line = if (closed) this + first() else this
    val along = DoubleArray(line.size)
    for (i in 1 until line.size) along[i] = along[i - 1] + (line[i] - line[i - 1]).length
    val total = along.last()
    var at = 0
    return List(count) { k ->
        val want = total * k / (if (closed) count else count - 1)
        while (at < line.size - 2 && along[at + 1] < want) at++
        val span = along[at + 1] - along[at]
        if (span <= 0.0) line[at] else line[at] + (line[at + 1] - line[at]) * ((want - along[at]) / span).coerceIn(0.0, 1.0)
    }
}

/**
 * this line of places run out over the ground from where it comes down to it: from its first place where [atStart],
 * else from its last, as many places more as [lengths] has, each that far from the one before, level, at the height
 * [ground], the way the line was going there, seen from above, or the way [way] has it where given. Its end itself
 * is put on the ground. For the sections of a [loft] whose skin is to go on into the ground about it: the skin then
 * comes down onto the ground in a curve, not at an edge, and its rows go on across the ground as they come
 */
fun List<Vector3>.landed(lengths: List<Double>, atStart: Boolean = false, ground: Double = 0.0, way: Vector3? = null): List<Vector3> {
    require(size >= 2) { "a line of two places at least" }
    val end = if (atStart) first() else last()
    val before = if (atStart) this[1] else this[size - 2]
    val out = (way ?: (end - before)).let { Vector3(it.x, 0.0, it.z) }.let { if (it.length < 1e-9) Vector3.UNIT_X else it.normalized }
    var at = Vector3(end.x, ground, end.z)
    val more = lengths.map { l -> at += out * l; at }
    val onGround = Vector3(end.x, ground, end.z)
    return if (atStart) more.reversed() + onGround + drop(1) else dropLast(1) + onGround + more
}

/**
 * a skin through [sections], each as many points, one after another along the way it goes: a quad between every
 * two points next to each other of every two sections next to each other, the faces in rows, a row between two
 * sections, those of the first two first, each row along its section from its first point on. [closed] for sections
 * that are rings, the last point joined to the first; [ring] for the last section joined to the first, as a torus is.
 * With [caps], where the sections are closed and it is no ring, a face over each end. A face is seen from the side
 * that the way along its section crossed with the way to the next section points to: a tube whose sections go
 * counter-clockwise, seen from its end looking back to its start, is seen from outside; [flipped] turns them over.
 * Texture coordinates: across in u and along in v, each by how far along it is on average, from 0 to 1, or where
 * [metres], that far in metres. The group of a face is its row
 */
fun HalfEdgeMesh.Companion.loft(
    sections: List<List<Vector3>>, closed: Boolean = false, ring: Boolean = false, caps: Boolean = false,
    flipped: Boolean = false, metres: Boolean = false,
): HalfEdgeMesh {
    require(sections.size >= 2) { "two sections at least" }
    val n = sections[0].size
    require(n >= 2 && sections.all { it.size == n }) { "sections of as many points each, two at least" }
    require(!ring || sections.size >= 3) { "a ring of three sections at least" }
    val m = sections.size
    val positions = sections.flatten()
    val cols = if (closed) n else n - 1
    val rows = if (ring) m else m - 1
    // how far across each point is, and how far along each section, on average
    val across = DoubleArray(cols + 1)
    for (i in 1..cols) across[i] = across[i - 1] + sections.sumOf { (it[i % n] - it[i - 1]).length } / m
    val along = DoubleArray(rows + 1)
    for (j in 1..rows) along[j] = along[j - 1] + (0 until n).sumOf { (sections[j % m][it] - sections[j - 1][it]).length } / n
    val us = if (metres) 1.0 else 1.0 / across[cols].coerceAtLeast(1e-12)
    val vs = if (metres) 1.0 else 1.0 / along[rows].coerceAtLeast(1e-12)
    val polygons = ArrayList<IntArray>()
    val coords = ArrayList<List<Vector2>>()
    val groups = ArrayList<Int>()
    for (j in 0 until rows) for (i in 0 until cols) {
        val a = j * n + i; val b = j * n + (i + 1) % n
        val c = ((j + 1) % m) * n + (i + 1) % n; val d = ((j + 1) % m) * n + i
        val uv = listOf(Vector2(across[i] * us, along[j] * vs), Vector2(across[i + 1] * us, along[j] * vs), Vector2(across[i + 1] * us, along[j + 1] * vs), Vector2(across[i] * us, along[j + 1] * vs))
        if (flipped) { polygons += intArrayOf(a, d, c, b); coords += listOf(uv[0], uv[3], uv[2], uv[1]) }
        else { polygons += intArrayOf(a, b, c, d); coords += uv }
        groups += j
    }
    if (caps && closed && !ring) {
        // the first seen from before it, the last from after it: each its section round the way that faces out
        fun cap(section: Int, forward: Boolean, group: Int) {
            val round = (0 until n).map { section * n + it }.let { if (forward != flipped) it else it.reversed() }
            val middle = sections[section].reduce { x, y -> x + y } / n.toDouble()
            polygons += round.toIntArray()
            coords += round.map { v -> (positions[v] - middle).let { Vector2(it.x, it.z) * (if (metres) 1.0 else us) } }
            groups += group
        }
        cap(0, false, rows)
        cap(m - 1, true, rows + 1)
    }
    return of(positions, polygons, coords, groups)
}

/**
 * a section taken along a path: [profile], in the plane across the path as a section is drawn, seen from the end of
 * the path looking back to its start, x to the right and y up, put at every point of [path] and a skin laid through
 * them, see [loft]: a profile that goes counter-clockwise so drawn is seen from outside. [closed] for a profile that
 * is a ring. The plane stands upright, its y the way of [up] as far as that is across the path, where [upright]; else
 * it is carried along the path turning no more than the path does, which is for paths that loop over. [scale] and
 * [twist], by how far along the path, from 0 at its start to 1 at its end: the profile as many times as large there,
 * and turned by as many degrees about the path. [profileAt], where given, the profile at each such place in place
 * of the one, of as many points each
 */
fun HalfEdgeMesh.Companion.sweep(
    profile: List<Vector2>, path: List<Vector3>, closed: Boolean = true, up: Vector3 = Vector3.UNIT_Y, upright: Boolean = true,
    scale: (Double) -> Double = { 1.0 }, twist: (Double) -> Double = { 0.0 }, profileAt: ((Double) -> List<Vector2>)? = null,
    caps: Boolean = false, metres: Boolean = false,
): HalfEdgeMesh {
    require(path.size >= 2) { "a path of two points at least" }
    val frames = framesAlong(path, up, upright)
    val last = path.size - 1
    val sections = path.indices.map { k ->
        val t = k.toDouble() / last
        val (x, y) = frames[k]
        val turn = radians(twist(t)); val c = cos(turn); val s = sin(turn); val size = scale(t)
        (profileAt?.invoke(t) ?: profile).map { p -> path[k] + (x * (p.x * c - p.y * s) + y * (p.x * s + p.y * c)) * size }
    }
    return loft(sections, closed = closed, caps = caps, metres = metres)
}

/**
 * a section between two rails: at each place along [left] and [right], as many points each, the profile [profileAt]
 * gives for how far along it is, from 0 to 1, laid from the one rail to the other: its x from 0 on the left rail to
 * 1 on the right, its y as far up, the way of [up] as far as that is across the rails, as many times how far apart
 * the rails are there, or where [heights] is given, as many times that. A skin through them, see [loft], seen from
 * above where the rails go on with the left one to the left
 */
fun HalfEdgeMesh.Companion.sweepBetween(
    left: List<Vector3>, right: List<Vector3>, up: Vector3 = Vector3.UNIT_Y, heights: ((Double) -> Double)? = null,
    metres: Boolean = false, profileAt: (Double) -> List<Vector2>,
): HalfEdgeMesh {
    require(left.size == right.size && left.size >= 2) { "rails of as many points each, two at least" }
    val last = left.size - 1
    val sections = left.indices.map { k ->
        val t = k.toDouble() / last
        val span = right[k] - left[k]
        val wide = span.length
        val over = span / wide.coerceAtLeast(1e-12)
        val rise = (up - over * up.dot(over)).let { if (it.length < 1e-9) Vector3.UNIT_Y else it.normalized }
        val high = heights?.invoke(t) ?: wide
        profileAt(t).map { p -> left[k] + span * p.x + rise * (p.y * high) }
    }
    return loft(sections, metres = metres)
}

// the plane across a path at each of its points: its x and y, as sweep has them
private fun framesAlong(path: List<Vector3>, up: Vector3, upright: Boolean): List<Pair<Vector3, Vector3>> {
    val n = path.size
    val tangents = List(n) { k -> (path[minOf(k + 1, n - 1)] - path[maxOf(k - 1, 0)]).let { if (it.length < 1e-12) Vector3.UNIT_Z else it.normalized } }
    fun standing(t: Vector3): Vector3? = up.cross(t).takeIf { it.length > 1e-6 }?.normalized
    var x = standing(tangents[0]) ?: Vector3.UNIT_X.let { if (kotlin.math.abs(it.dot(tangents[0])) > 0.9) Vector3.UNIT_Z else it }.let { (it - tangents[0] * it.dot(tangents[0])).normalized }
    val frames = ArrayList<Pair<Vector3, Vector3>>()
    for (k in 0 until n) {
        val t = tangents[k]
        if (k > 0) {
            // turned as the path turned from the point before, about what is across both ways
            val before = tangents[k - 1]
            val axis = before.cross(t)
            if (axis.length > 1e-9) {
                val a = acos(before.dot(t).coerceIn(-1.0, 1.0))
                val u = axis.normalized
                x = x * cos(a) + u.cross(x) * sin(a) + u * (u.dot(x) * (1.0 - cos(a)))
            }
            if (upright) standing(t)?.let { x = it }
            x = (x - t * x.dot(t)).normalized
        }
        frames += x to t.cross(x)
    }
    return frames
}
