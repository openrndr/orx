package org.openrndr.extra.mesh.halfedge

import org.openrndr.math.Vector2
import org.openrndr.math.Vector3

/*
 * Moving the vertices of a [HalfEdgeMesh]: smoothing, relaxing, noise, twisting, bending, tapering, offsetting, and a lattice to bend it by
 */

/** every vertex moved out along its normal by anything up to [distance], as [random] has it. As HEM_RadialNoise of HE_Mesh does */
fun HalfEdgeMesh.noise(distance: Double, random: kotlin.random.Random) {
    val all = vertexList
    val to = all.map { position(it) + vertexNormal(it) * (random.nextDouble() * distance) }
    for ((i, v) in all.withIndex()) position(v, to[i])
}

/**
 * its vertices moved towards the middle of those next to them, [lambda] of the way, [iterations] times, all at once
 * each time; and after each such step by [mu] of the way where it is not 0: with a mu a little further below 0 than
 * lambda is above it, it is smoothed without shrinking, as Taubin has it in A Signal Processing Approach to Fair
 * Surface Design, 1995. The vertices along its rim stay where [keepBoundary], else move along the rim, towards the
 * middle of those next to them on it. With [which], only those vertices move, and only towards each other. With
 * [cotangent] those next to a vertex count by the cotangents of the angles across the edges to them, as Desbrun,
 * Meyer, Schröder and Barr have it in Implicit Fairing of Irregular Meshes using Diffusion and Curvature Flow, 1999,
 * so that a vertex moves along its normal by how curved the surface is there and hardly within the surface, and
 * triangles of all shapes are smoothed alike; of angles past a right one nothing is counted. With [keepSharp] the
 * edges across which the surface turns by more than that many degrees stay sharp: a vertex on such an edge moves
 * along it only, and one where three or more meet, or where one ends, not at all. A lambda below 0 does the
 * opposite of smoothing: it brings out what smoothing takes away
 */
fun HalfEdgeMesh.smooth(iterations: Int = 1, lambda: Double = 0.5, mu: Double = 0.0, keepBoundary: Boolean = false, which: Collection<Int>? = null, cotangent: Boolean = false, keepSharp: Double? = null) {
    // the cotangent of the angle across h in its face, where that is a triangle
    fun across(h: Int): Double {
        if (face[h] < 0 || next[next[next[h]]] != h) return 0.5
        val k = position(origin[prev[h]])
        val a = position(origin[h]) - k; val b = position(target(h)) - k
        return (a.dot(b) / a.cross(b).length.coerceAtLeast(1e-12)).coerceIn(0.0, 100.0)
    }
    val all = which?.toList() ?: vertexList
    val among = which?.toHashSet()
    val least = keepSharp?.let { kotlin.math.cos(radians(it)) }
    fun sharp(h: Int) = least != null && face[h] >= 0 && face[twin(h)] >= 0 && faceNormal(face[h]).normalized.dot(faceNormal(face[twin(h)]).normalized) < least
    repeat(iterations) {
        for (k in listOf(lambda, mu)) if (k != 0.0) {
            val moved = all.map { v ->
                val o = outgoing(v).filter { among == null || target(it) in among }
                val rim = o.filter { isBoundary(it) }
                val creases = o.filter { sharp(it) }
                val near = when {
                    rim.isNotEmpty() -> if (keepBoundary) emptyList() else rim
                    creases.size == 2 -> creases
                    creases.isNotEmpty() -> emptyList()
                    else -> o
                }
                if (near.isEmpty()) position(v)
                else if (!cotangent || rim.isNotEmpty() || creases.isNotEmpty()) position(v) * (1.0 - k) + near.fold(Vector3.ZERO) { m, h -> m + position(target(h)) } * (k / near.size)
                else {
                    val weights = near.map { across(it) + across(twin(it)) + 1e-9 }
                    position(v) * (1.0 - k) + near.indices.fold(Vector3.ZERO) { m, i -> m + position(target(near[i])) * weights[i] } * (k / weights.sum())
                }
            }
            for ((i, v) in all.withIndex()) position(v, moved[i])
        }
    }
}

/**
 * smoothed all at once, however much: each vertex to where it is as far from where it was as [lambda] times as far
 * from the middle of those next to it, all of them together, found by going towards that [iterations] times. Where
 * [smooth] with a large lambda overshoots, this does not; with a large lambda it is as many small steps of that.
 * The vertices along a rim stay
 */
fun HalfEdgeMesh.smoothImplicit(lambda: Double = 1.0, iterations: Int = 30) {
    val all = vertexList
    val free = all.filter { v -> !isOnRim(v) }
    val was = free.map { position(it) }
    repeat(iterations) {
        val to = free.mapIndexed { i, v -> outgoing(v).let { o -> (was[i] + o.fold(Vector3.ZERO) { m, h -> m + position(target(h)) } * (lambda / o.size)) / (1.0 + lambda) } }
        for ((i, v) in free.withIndex()) position(v, to[i])
    }
}

/**
 * its vertices, or those of [which], put on [other]: each at the place of other nearest to it, and [offset] off
 * that along the face there. By an [index] of other, made for it
 */
fun HalfEdgeMesh.shrinkwrap(other: HalfEdgeMesh, offset: Double = 0.0, which: Collection<Int>? = null) {
    val index = other.index()
    for (v in which ?: vertexList) {
        val (place, f) = index.nearest(position(v))
        if (f >= 0) position(v, place + other.faceNormal(f).normalized * offset)
    }
}

/** every vertex moved along its normal by what [amount] gives for it: by a texture, by noise, by where it is */
fun HalfEdgeMesh.displace(amount: (Int) -> Double) {
    val all = vertexList
    val to = all.map { position(it) + vertexNormal(it) * amount(it) }
    for ((i, v) in all.withIndex()) position(v, to[i])
}

/**
 * the vertices [which] moved by [by], and those within [radius] of any of them moved along, the nearer the more:
 * all the way next to them, falling off smoothly to nothing at the radius
 */
fun HalfEdgeMesh.moveSoft(which: Collection<Int>, by: Vector3, radius: Double) {
    val held = which.map { position(it) }
    val of = which.toHashSet()
    for (v in vertexList) {
        val p = position(v)
        val far = if (v in of) 0.0 else held.minOf { (it - p).length } / radius
        if (far < 1.0) position(v, p + by * ((1.0 - far * far) * (1.0 - far * far)))
    }
}

/**
 * the way a vertex goes for its faces to go out by [distance]: along its normal, that far; or, when [even],
 * to where the planes of the faces about it meet when each is moved out that far, further at an edge and
 * further still at a corner, so that every face keeps its place but for that distance. Of the planes of a
 * vertex that are nearly one, one is taken; three or more that do not meet in a point, as about a vertex of a
 * round surface, are met as nearly as can be; and it goes no further than four times the distance, however
 * sharp the corner
 */
fun HalfEdgeMesh.offsetOf(v: Int, distance: Double, even: Boolean = true): Vector3 {
    if (!even) return vertexNormal(v) * distance
    return meet(outgoing(v).filter { face[it] >= 0 }.map { faceNormal(face[it]).normalized }, distance)
}

// where planes that face along [normals] meet when each is moved out by distance from where they all meet now: the way there
internal fun meet(normals: List<Vector3>, distance: Double): Vector3 {
    val planes = mutableListOf<Vector3>()
    for (n in normals) if (planes.none { it.dot(n) > 0.9999 }) planes += n
    fun kept(way: Vector3) = if (way.length > 4.0 * kotlin.math.abs(distance)) way.normalized * (4.0 * kotlin.math.abs(distance)) else way
    if (planes.isEmpty()) return Vector3.ZERO
    if (planes.size == 1) return planes[0] * distance
    if (planes.size == 2) return kept((planes[0] + planes[1]) * (distance / (1.0 + planes[0].dot(planes[1]))))
    // the place nearest to being that far from each of the planes: where the sum of the squares of what it is off is least
    var xx = 0.0; var xy = 0.0; var xz = 0.0; var yy = 0.0; var yz = 0.0; var zz = 0.0; var b = Vector3.ZERO
    for (n in planes) { xx += n.x * n.x; xy += n.x * n.y; xz += n.x * n.z; yy += n.y * n.y; yz += n.y * n.z; zz += n.z * n.z; b += n * distance }
    val det = xx * (yy * zz - yz * yz) - xy * (xy * zz - yz * xz) + xz * (xy * yz - yy * xz)
    // planes that all but share a line do not say how far along it: then as for two, between the two furthest apart
    if (kotlin.math.abs(det) < 1e-6) {
        val (p, q) = planes.flatMap { a -> planes.map { a to it } }.minBy { (a, c) -> a.dot(c) }
        return kept((p + q) * (distance / (1.0 + p.dot(q))))
    }
    return kept(Vector3(
        (b.x * (yy * zz - yz * yz) - xy * (b.y * zz - yz * b.z) + xz * (b.y * yz - yy * b.z)) / det,
        (xx * (b.y * zz - b.z * yz) - b.x * (xy * zz - yz * xz) + xz * (xy * b.z - b.y * xz)) / det,
        (xx * (yy * b.z - yz * b.y) - xy * (xy * b.z - b.y * xz) + b.x * (xy * yz - yy * xz)) / det
    ))
}

/**
 * every vertex moved so that its faces go out by [distance], or in by one under nothing, see [offsetOf]: the
 * surface a distance off this one. With [limit] it is kept from going through itself as far as this can: no vertex
 * goes further than nearly half of the way to what of this lies across from it, so that two sides that go
 * towards each other do not pass, and where a face is turned over by it, as where the surface is bent inwards more
 * tightly than the distance, its vertices go half as far, and half of that, until none is; and a vertex held back
 * holds those about it back with it, less the further they are, so that the surface stays even. Where it is so
 * held back it is nearer than the distance; see [selfIntersections] for whether it is sound
 */
fun HalfEdgeMesh.offset(distance: Double, even: Boolean = true, limit: Boolean = true) {
    val all = vertexList
    val from = all.map { position(it) }
    val whole = all.map { offsetOf(it, distance, even) }
    if (!limit) { for ((i, v) in all.withIndex()) position(v, from[i] + whole[i]); return }
    val number = IntArray(vertices) { -1 }.also { for ((i, v) in all.withIndex()) it[v] = i }
    val ways = whole.toMutableList()
    limitWays(all, ways, 0.45)
    // of its way each goes a part: no more than what it is held to, nor than those next to it go together
    val part = DoubleArray(all.size) { i -> whole[i].length.let { if (it < 1e-12) 1.0 else ways[i].length / it } }
    fun evened() = repeat(4) {
        val mean = DoubleArray(all.size) { i -> var sum = 0.0; var n = 0; forOutgoing(all[i]) { h -> sum += part[number[target(h)]]; n++ }; sum / n }
        for (i in part.indices) part[i] = minOf(part[i], mean[i])
    }
    evened()
    val kept = faceList
    val before = kept.map { faceNormal(it) }
    repeat(8) {
        for ((i, v) in all.withIndex()) position(v, from[i] + whole[i] * part[i])
        val turned = kept.indices.filter { before[it].length > 1e-18 && faceNormal(kept[it]).dot(before[it]) <= 1e-9 * before[it].squaredLength }
        if (turned.isEmpty()) return
        for (v in turned.flatMap { faceVertices(kept[it]) }.distinct()) part[number[v]] *= 0.5
        evened()
    }
    for ((i, v) in all.withIndex()) position(v, from[i] + whole[i] * part[i])
}

// the ways the vertices [all] are to go made shorter where they would go through this: none further than [share] of the way to what it meets
internal fun HalfEdgeMesh.limitWays(all: List<Int>, ways: MutableList<Vector3>, share: Double) {
    val index = index()
    val size = bounds().let { (lo, hi) -> (hi - lo).length }
    for ((i, v) in all.withIndex()) {
        val length = ways[i].length
        if (length < 1e-12) continue
        val along = ways[i] / length
        // from a little off the vertex, so that its own faces are behind
        val off = size * 1e-7
        var most = length
        index.raycast(position(v) + along * off, along)?.let { most = minOf(most, (it.second + off) * share) }
        // and no further the way each of its faces faces than that share of what is across from the face there, as at an
        // edge, where it goes askew and past what the faces beside it come up against
        forOutgoing(v) { h ->
            if (face[h] >= 0) {
                val n = faceNormal(face[h]).normalized
                val facing = if (ways[i].dot(n) >= 0.0) n else -n
                val part = along.dot(facing)
                if (part > 1e-6) index.raycast(position(v) + along * (off * 10.0), facing)?.let { most = minOf(most, it.second * share / part) }
            }
        }
        if (most < length) ways[i] = along * most
    }
}

/**
 * its vertices moved towards the middle of those next to them, [lambda] of the way, but only within the surface,
 * the plane across the normal at each, [iterations] times: its shape stays and its faces become more alike. The
 * vertices on a rim stay; the texture goes along
 */
fun HalfEdgeMesh.relax(iterations: Int = 1, lambda: Double = 0.5) {
    val free = vertexList.filter { v -> !isOnRim(v) }
    repeat(iterations) {
        moveWithTexCoords(free.map { v ->
            val near = outgoing(v)
            val by = near.fold(Vector3.ZERO) { m, h -> m + position(target(h)) } / near.size.toDouble() - position(v)
            val n = vertexNormal(v)
            v to position(v) + (by - n * n.dot(by)) * lambda
        })
    }
}

/**
 * this twisted about the line through [at] along [axis]: each vertex turned about it by as much of [degrees] as
 * it is of the way from [from] to [to] along the axis, measured from at; before from not at all, beyond to by
 * all of it. To the left seen from where the axis points
 */
fun HalfEdgeMesh.twist(at: Vector3, axis: Vector3, degrees: Double, from: Double, to: Double) {
    val along = axis.normalized
    for (v in vertexList) {
        val p = position(v) - at
        val a = radians(degrees) * ((p.dot(along) - from) / (to - from)).coerceIn(0.0, 1.0)
        position(v, at + p * kotlin.math.cos(a) + along.cross(p) * kotlin.math.sin(a) + along * (along.dot(p) * (1.0 - kotlin.math.cos(a))))
    }
}

/**
 * this bent: what runs along [along] from [at] is laid round an arc that turns towards [toward], by [degrees]
 * over the stretch from [from] to [to] along it; before from it stays as it is, beyond to it goes on straight
 * the way the arc ends. The line through at along along keeps its length; what is to the side the arc turns to
 * is pressed together, what is to the other drawn out
 */
fun HalfEdgeMesh.bend(at: Vector3, along: Vector3, toward: Vector3, degrees: Double, from: Double, to: Double) {
    if (degrees == 0.0) return
    val a = along.normalized
    val t = (toward - a * toward.dot(a)).normalized
    val across = a.cross(t)
    // how much it turns for each meter along, and so how far off the middle of the arc is
    val turn = radians(degrees) / (to - from)
    val radius = 1.0 / turn
    for (v in vertexList) {
        val p = position(v) - at
        val s = p.dot(a); val d = p.dot(t); val w = p.dot(across)
        if (s <= from) continue
        val angle = turn * (kotlin.math.min(s, to) - from)
        // on the arc, as far from its middle as it was from the line; and on from its end
        val on = a * (from + (radius - d) * kotlin.math.sin(angle)) + t * (radius - (radius - d) * kotlin.math.cos(angle))
        val beyond = (a * kotlin.math.cos(angle) + t * kotlin.math.sin(angle)) * kotlin.math.max(s - to, 0.0)
        position(v, at + on + beyond + across * w)
    }
}

/**
 * this tapered about the line through [at] along [axis]: each vertex brought towards it, or away, to [scale]
 * times as far from it at [to] along the axis, by as much of that as it is of the way from [from]
 */
fun HalfEdgeMesh.taper(at: Vector3, axis: Vector3, scale: Double, from: Double, to: Double) {
    val along = axis.normalized
    for (v in vertexList) {
        val p = position(v) - at
        val s = p.dot(along)
        val k = 1.0 + (scale - 1.0) * ((s - from) / (to - from)).coerceIn(0.0, 1.0)
        position(v, at + along * s + (p - along * s) * k)
    }
}

/**
 * A lattice to bend what is in it by: a box from [min] to [max] with a grid of points in it, [nx] by [ny] by [nz] of
 * them and no fewer than two each way, at first evenly through the box. Each place in the box is the mean of the points,
 * each counting by how near it is, as the polynomials of Bernstein have it; with the points where they are at first
 * that is the place itself, and as they are moved, [point], what is in the box goes with them, smoothly. The free-form
 * deformation of Sederberg and Parry, Free-Form Deformation of Solid Geometric Models, 1986
 */
class Lattice(val min: Vector3, val max: Vector3, val nx: Int = 2, val ny: Int = 2, val nz: Int = 2) {
    init { require(nx >= 2 && ny >= 2 && nz >= 2) { "two points or more each way" } }
    private val points = Array(nx * ny * nz) { n -> rest(n % nx, n / nx % ny, n / (nx * ny)) }

    /** where the point [i], [j], [k] is when nothing is moved */
    fun rest(i: Int, j: Int, k: Int) = min + (max - min) * Vector3(i / (nx - 1.0), j / (ny - 1.0), k / (nz - 1.0))
    fun point(i: Int, j: Int, k: Int) = points[(k * ny + j) * nx + i]
    fun point(i: Int, j: Int, k: Int, to: Vector3) { points[(k * ny + j) * nx + i] = to }

    // how much each of n points counts at t of the way: the polynomials of Bernstein of degree n - 1
    internal fun weights(n: Int, t: Double): DoubleArray {
        val w = DoubleArray(n); w[0] = 1.0
        for (d in 1 until n) for (i in d downTo 0) w[i] = w[i] * (1.0 - t) + if (i > 0) w[i - 1] * t else 0.0
        return w
    }

    /** where a place goes: the same if it is outside the box */
    fun deform(p: Vector3): Vector3 {
        val size = max - min
        val u = (p.x - min.x) / size.x; val v = (p.y - min.y) / size.y; val w = (p.z - min.z) / size.z
        if (u < 0.0 || u > 1.0 || v < 0.0 || v > 1.0 || w < 0.0 || w > 1.0) return p
        val a = weights(nx, u); val b = weights(ny, v); val c = weights(nz, w)
        var to = Vector3.ZERO
        for (k in 0 until nz) for (j in 0 until ny) for (i in 0 until nx) to += points[(k * ny + j) * nx + i] * (a[i] * b[j] * c[k])
        return to
    }

    /** the vertices of [mesh] that are in the box moved to where they go */
    fun deform(mesh: HalfEdgeMesh) { for (v in mesh.vertexList) mesh.position(v, deform(mesh.position(v))) }
}

/**
 * this bent as stiffly as it can be: the vertices of [handles] put where those say, and the others to where every
 * small part of the surface is turned and moved but as little stretched or sheared as can be, as Sorkine and Alexa
 * have it in As-Rigid-As-Possible Surface Modeling, 2007. [iterations] times: for each vertex the turn that best
 * takes the edges about it as they were to where they are, and then all vertices to where their edges are nearest
 * to those turned, found by conjugate gradients. The edges count by the cotangents of the angles across them, in
 * triangles; across other faces all alike. With [which], only those vertices move, and the others hold it as
 * they are; without, hold it by handles that stay: a handle at its own place
 */
fun HalfEdgeMesh.deformRigid(handles: Map<Int, Vector3>, iterations: Int = 8, which: Collection<Int>? = null) {
    val all = vertexList
    val number = IntArray(vertices) { -1 }.also { for ((i, v) in all.withIndex()) it[v] = i }
    val n = all.size
    val rest = all.map { position(it) }
    val free = BooleanArray(n) { true }
    if (which != null) { free.fill(false); for (v in which) free[number[v]] = true }
    val now = rest.toTypedArray()
    for ((v, p) in handles) { free[number[v]] = false; now[number[v]] = p }
    // the cotangent of the angle across h in its face, where that is a triangle
    fun across(h: Int): Double {
        if (face[h] < 0) return 0.0
        if (next[next[next[h]]] != h) return 0.5
        val k = position(origin[prev[h]])
        val a = position(origin[h]) - k; val b = position(target(h)) - k
        return (a.dot(b) / a.cross(b).length.coerceAtLeast(1e-12)).coerceIn(-10.0, 100.0)
    }
    val near = all.map { v -> outgoing(v).map { number[target(it)] }.toIntArray() }
    val weight = all.map { v -> outgoing(v).map { (0.5 * (across(it) + across(twin(it)))).coerceAtLeast(1e-4) }.toDoubleArray() }
    // three by three, row after row
    fun times(a: DoubleArray, b: DoubleArray) = DoubleArray(9) { a[it / 3 * 3] * b[it % 3] + a[it / 3 * 3 + 1] * b[3 + it % 3] + a[it / 3 * 3 + 2] * b[6 + it % 3] }
    fun turned(m: DoubleArray, p: Vector3) = Vector3(m[0] * p.x + m[1] * p.y + m[2] * p.z, m[3] * p.x + m[4] * p.y + m[5] * p.z, m[6] * p.x + m[7] * p.y + m[8] * p.z)
    fun inverseTransposed(m: DoubleArray): DoubleArray? {
        val c = doubleArrayOf(m[4] * m[8] - m[5] * m[7], m[5] * m[6] - m[3] * m[8], m[3] * m[7] - m[4] * m[6], m[2] * m[7] - m[1] * m[8], m[0] * m[8] - m[2] * m[6], m[1] * m[6] - m[0] * m[7],
            m[1] * m[5] - m[2] * m[4], m[2] * m[3] - m[0] * m[5], m[0] * m[4] - m[1] * m[3])
        val det = m[0] * c[0] + m[1] * c[1] + m[2] * c[2]
        return if (kotlin.math.abs(det) < 1e-30) null else DoubleArray(9) { c[it] / det }
    }
    // the normal at a vertex by the corners of the faces about it, where the vertices are at [at]
    val corners = all.map { v -> outgoing(v).filter { face[it] >= 0 }.map { h -> number[target(h)] to number[origin[prev[h]]] } }
    fun normalAt(i: Int, at: List<Vector3>) = corners[i].fold(Vector3.ZERO) { sum, (b, c) -> sum + (at[b] - at[i]).cross(at[c] - at[i]) }
    val identity = doubleArrayOf(1.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 1.0)
    val turns = Array(n) { identity }
    // each vertex to where its edges are nearest to those of the rest turned by the turns at their two ends
    fun settle() {
        val b = Array(n) { i ->
            var sum = Vector3.ZERO
            for ((k, j) in near[i].withIndex()) {
                val e = rest[i] - rest[j]
                sum += (turned(turns[i], e) + turned(turns[j], e)) * (0.5 * weight[i][k])
                if (!free[j]) sum += now[j] * weight[i][k]
            }
            sum
        }
        fun applied(x: Array<Vector3>) = Array(n) { i ->
            if (!free[i]) Vector3.ZERO else {
                var sum = Vector3.ZERO
                for ((k, j) in near[i].withIndex()) sum += (x[i] - if (free[j]) x[j] else Vector3.ZERO) * weight[i][k]
                sum
            }
        }
        val x = Array(n) { if (free[it]) now[it] else Vector3.ZERO }
        val ax = applied(x)
        var r = Array(n) { if (free[it]) b[it] - ax[it] else Vector3.ZERO }
        var p = r.copyOf()
        var rr = r.sumOf { it.squaredLength }
        val enough = rr * 1e-14
        var step = 0
        while (step++ < 400 && rr > enough && rr > 1e-28) {
            val ap = applied(p)
            val alpha = rr / p.indices.sumOf { p[it].dot(ap[it]) }.coerceAtLeast(1e-300)
            for (i in 0 until n) if (free[i]) { x[i] = x[i] + p[i] * alpha; r[i] = r[i] - ap[i] * alpha }
            val next = r.sumOf { it.squaredLength }
            val beta = next / rr
            rr = next
            for (i in 0 until n) p[i] = r[i] + p[i] * beta
        }
        for (i in 0 until n) if (free[i]) now[i] = x[i]
    }
    settle()
    repeat(iterations) {
        for (i in 0 until n) {
            // the sum of each edge as it was times the same edge as it is; the turn nearest to it
            val s = DoubleArray(9)
            var scale = 0.0
            for ((k, j) in near[i].withIndex()) {
                val was = rest[i] - rest[j]; val isNow = now[i] - now[j]
                val a = doubleArrayOf(isNow.x, isNow.y, isNow.z); val c = doubleArrayOf(was.x, was.y, was.z)
                for (row in 0 until 3) for (column in 0 until 3) s[row * 3 + column] += weight[i][k] * a[row] * c[column]
                scale += weight[i][k] * was.squaredLength
            }
            // and the normal as it was to the normal as it is, as much as the edges: where the edges lie in a plane, as all do in a flat mesh, they alone leave the turn about it open
            val normalWas = normalAt(i, rest); val normalNow = normalAt(i, now.asList())
            if (normalWas.squaredLength > 0.0 && normalNow.squaredLength > 0.0) {
                val a = normalNow.normalized.let { doubleArrayOf(it.x, it.y, it.z) }; val c = normalWas.normalized.let { doubleArrayOf(it.x, it.y, it.z) }
                for (row in 0 until 3) for (column in 0 until 3) s[row * 3 + column] += scale * a[row] * c[column]
            }
            var q = s
            var sound = true
            for (round in 0 until 30) {
                val back = inverseTransposed(q) ?: run { sound = false; null } ?: break
                val nextQ = DoubleArray(9) { 0.5 * (q[it] + back[it]) }
                val moved = (0 until 9).sumOf { kotlin.math.abs(nextQ[it] - q[it]) }
                q = nextQ
                if (moved < 1e-12) break
            }
            val det = q[0] * (q[4] * q[8] - q[5] * q[7]) - q[1] * (q[3] * q[8] - q[5] * q[6]) + q[2] * (q[3] * q[7] - q[4] * q[6])
            turns[i] = if (sound && det > 0.5) q else identity
        }
        settle()
    }
    for ((i, v) in all.withIndex()) position(v, now[i])
}
