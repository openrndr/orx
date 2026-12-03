package org.openrndr.extra.meshgenerators.implicit

import org.openrndr.extra.mesh.MeshData
import org.openrndr.extra.mesh.distance.DistanceGrid
import org.openrndr.math.Vector3
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.sqrt

/*
 * Dual contouring of signed distance data, as Carrera, Wang, Batty, Stein and Sellán have it in Dual Contouring of
 * Signed Distance Data, SIGGRAPH 2026: the surface of distances known only at the points of a grid, its sharp edges
 * and corners found without the field to ask for where it crosses the edges of the grid or which way it faces there.
 * Those are guessed first, from the grid, then corrected again and again by how well the surface they make fits the
 * distances: each sample a sphere the surface should touch.
 */

/**
 * the surface of [grid] by dual contouring of its signed distances: a vertex in each cell the surface passes through,
 * quads between them across the edges of the grid it crosses, as [implicitMesh] has them, the vertices placed where
 * the surface they make best touches the spheres of the samples about it:
 *
 * where the surface crosses each edge guessed by the line between the samples at its ends, which way it faces there
 * by the gradient of the grid, each vertex begun at the mean of the crossings of its cell; then [outer] times: the
 * samples within [reach] diagonals of a cell of the surface each given to the cell nearest to which the surface comes
 * to it; each vertex moved, [inner] times at most, to where a small surface of the cell, of its vertex, its crossings
 * and where the surface leaves through its faces, best touches the spheres of its samples, the distance to each taken
 * only towards its middle, with the planes of its crossings weighed by [hermiteWeight] squared and its last place by
 * [damping], free to leave its cell, as sharp features want, but by no more than [escape] of a cell; and each crossing
 * and the way it faces moved [update] of the way to those of the plane through the four vertices about its edge. Its
 * normals those of its faces, each averaged with those around it that turn from it by less than [crease] degrees, see
 * [creasedNormals].
 *
 * It overlaps with the [implicitMesh] of surface nets and of dual contouring of a field: those ask the field wherever
 * they need it and are much faster, so use them when there is a field to ask; this when there are only distances on a
 * grid, such as from a scan or from distances to a mesh, of which it still finds sharp edges and corners. The values
 * should be true distances, the spheres the surface touches: fields made by `min` and `max` of distances are not, away
 * from the surface, and come out torn.
 */
fun sdfDualContouring(
    grid: DistanceGrid, outer: Int = 80, inner: Int = 10, hermiteWeight: Double = 0.02, update: Double = 0.2,
    damping: Double = 0.1, reach: Double = 2.0, escape: Double = 0.5, crease: Double = 40.0
): MeshData {
    val nx = grid.nx; val ny = grid.ny; val nz = grid.nz
    val cx = nx - 1; val cy = ny - 1; val cz = nz - 1
    val cell = grid.cell
    val diagonal = cell * sqrt(3.0)
    fun cellOf(i: Int, j: Int, k: Int) = (k * cy + j) * cx + i

    // the gradient of the trilinear interpolant of the cell [i], [j], [k] at [p]
    fun gradient(i: Int, j: Int, k: Int, p: Vector3): Vector3 {
        val o = grid.point(i, j, k)
        val u = ((p.x - o.x) / cell).coerceIn(0.0, 1.0); val v = ((p.y - o.y) / cell).coerceIn(0.0, 1.0); val w = ((p.z - o.z) / cell).coerceIn(0.0, 1.0)
        fun f(a: Int, b: Int, c: Int) = grid[i + a, j + b, k + c]
        val gx = (1 - v) * (1 - w) * (f(1, 0, 0) - f(0, 0, 0)) + v * (1 - w) * (f(1, 1, 0) - f(0, 1, 0)) + (1 - v) * w * (f(1, 0, 1) - f(0, 0, 1)) + v * w * (f(1, 1, 1) - f(0, 1, 1))
        val gy = (1 - u) * (1 - w) * (f(0, 1, 0) - f(0, 0, 0)) + u * (1 - w) * (f(1, 1, 0) - f(1, 0, 0)) + (1 - u) * w * (f(0, 1, 1) - f(0, 0, 1)) + u * w * (f(1, 1, 1) - f(1, 0, 1))
        val gz = (1 - u) * (1 - v) * (f(0, 0, 1) - f(0, 0, 0)) + u * (1 - v) * (f(1, 0, 1) - f(1, 0, 0)) + (1 - u) * v * (f(0, 1, 1) - f(0, 1, 0)) + u * v * (f(1, 1, 1) - f(1, 1, 0))
        return Vector3(gx, gy, gz) / cell
    }

    // the edges the surface crosses: their ends, the four cells about each, in turn about it, facing as the field
    // rises along it, and their crossings, where and which way the surface faces
    val ends = mutableListOf<Pair<Vector3, Vector3>>()
    val around = mutableListOf<IntArray>()
    val along = mutableListOf<Boolean>()
    val h = mutableListOf<Vector3>()
    val n = mutableListOf<Vector3>()
    for (k in 0 until nz) for (j in 0 until ny) for (i in 0 until nx) {
        val here = grid[i, j, k]
        for (axis in 0 until 3) {
            val a = i + if (axis == 0) 1 else 0; val b = j + if (axis == 1) 1 else 0; val c = k + if (axis == 2) 1 else 0
            if (a >= nx || b >= ny || c >= nz) continue
            val there = grid[a, b, c]
            if ((here < 0.0) == (there < 0.0)) continue
            // the cells about the edge, as implicitMesh goes round them
            val cells = when (axis) {
                0 -> listOf(Triple(i, j - 1, k - 1), Triple(i, j, k - 1), Triple(i, j, k), Triple(i, j - 1, k))
                1 -> listOf(Triple(i - 1, j, k - 1), Triple(i - 1, j, k), Triple(i, j, k), Triple(i, j, k - 1))
                else -> listOf(Triple(i - 1, j - 1, k), Triple(i, j - 1, k), Triple(i, j, k), Triple(i - 1, j, k))
            }
            if (cells.any { (x, y, z) -> x !in 0 until cx || y !in 0 until cy || z !in 0 until cz }) continue
            val pa = grid.point(i, j, k); val pb = grid.point(a, b, c)
            val crossing = pa + (pb - pa) * (abs(here) / (abs(here) + abs(there)))
            // which way it faces, the gradients of the cells about it there, averaged
            val g = cells.fold(Vector3.ZERO) { s, (x, y, z) -> s + gradient(x, y, z, crossing) }
            ends += pa to pb
            around += IntArray(4) { cellOf(cells[it].first, cells[it].second, cells[it].third) }
            along += here < 0.0
            h += crossing
            n += if (g.length > 1e-12) g.normalized else (pb - pa).normalized * (if (here < 0.0) 1.0 else -1.0)
        }
    }
    // a vertex for each cell about a crossed edge, begun at the mean of the crossings of its edges
    val vertexOf = HashMap<Int, Int>()
    val cellsOf = mutableListOf<Int>()
    val edgesOf = mutableListOf<MutableList<Int>>()
    for ((e, cells) in around.withIndex()) for (c in cells) {
        val v = vertexOf.getOrPut(c) { cellsOf.add(c); edgesOf.add(mutableListOf()); cellsOf.size - 1 }
        edgesOf[v] += e
    }
    val x = Array(cellsOf.size) { v -> edgesOf[v].fold(Vector3.ZERO) { s, e -> s + h[e] } / edgesOf[v].size.toDouble() }
    val quads = around.map { cells -> IntArray(4) { vertexOf.getValue(cells[it]) } }
    fun cellIndex(v: Int) = cellsOf[v].let { Triple(it % cx, (it / cx) % cy, it / (cx * cy)) }

    // the samples near enough the surface to tell where it is, not cut off by the band of the grid
    val samples = mutableListOf<Pair<Vector3, Double>>()
    for (k in 0 until nz) for (j in 0 until ny) for (i in 0 until nx) {
        val s = grid[i, j, k]
        if (abs(s) <= reach * diagonal && abs(s) < grid.band * 0.999) samples += grid.point(i, j, k) to abs(s)
    }

    repeat(outer) {
        // the triangles of the surface as it is, each quad by its first diagonal, by the cells their boxes touch
        val triangles = quads.flatMap { q -> listOf(intArrayOf(q[0], q[1], q[2]), intArrayOf(q[0], q[2], q[3])) }
        val byCell = HashMap<Int, MutableList<Int>>()
        fun cellAt(p: Vector3) = Triple(floor((p.x - grid.min.x) / cell).toInt(), floor((p.y - grid.min.y) / cell).toInt(), floor((p.z - grid.min.z) / cell).toInt())
        for ((t, tri) in triangles.withIndex()) {
            val a = x[tri[0]]; val b = x[tri[1]]; val c = x[tri[2]]
            val lo = cellAt(org.openrndr.math.min(a, org.openrndr.math.min(b, c)))
            val hi = cellAt(org.openrndr.math.max(a, org.openrndr.math.max(b, c)))
            for (kk in lo.third..hi.third) for (jj in lo.second..hi.second) for (ii in lo.first..hi.first)
                byCell.getOrPut((kk * (cy + 2) + jj) * (cx + 2) + ii) { mutableListOf() } += t
        }
        // each sample to the cell of the vertex nearest which the surface comes to it, as far as the cell and its
        // distance reach
        val owner = IntArray(samples.size) { -1 }
        for (index in samples.indices) {
            val (u, s) = samples[index]
            val r = ceil((s + diagonal) / cell).toInt()
            val at = cellAt(u)
            var best = Double.MAX_VALUE
            var nearest = Vector3.ZERO
            val seen = HashSet<Int>()
            // ring by ring of cells about it, until no ring further out can come nearer than the nearest yet
            for (ring in 0..r) {
                if (best <= (ring - 1) * cell) break
                for (kk in at.third - ring..at.third + ring) for (jj in at.second - ring..at.second + ring) for (ii in at.first - ring..at.first + ring) {
                    if (maxOf(abs(kk - at.third), abs(jj - at.second), abs(ii - at.first)) != ring) continue
                    for (t in byCell[(kk * (cy + 2) + jj) * (cx + 2) + ii] ?: continue) {
                        if (!seen.add(t)) continue
                        val tri = triangles[t]
                        val (p, _) = closestOnTriangle(u, x[tri[0]], x[tri[1]], x[tri[2]])
                        val d = (p - u).length
                        if (d < best) { best = d; nearest = p }
                    }
                }
            }
            if (best > diagonal + s) continue
            val (ci, cj, ck) = cellAt(nearest)
            if (ci !in 0 until cx || cj !in 0 until cy || ck !in 0 until cz) continue
            owner[index] = vertexOf[cellOf(ci, cj, ck)] ?: -1
        }
        val assigned = Array(x.size) { mutableListOf<Pair<Vector3, Double>>() }
        for ((index, v) in owner.withIndex()) if (v >= 0) assigned[v] += samples[index]
        // where the surface leaves each cell through its faces, towards the vertices of the cells beside it about each
        // of its edges; the two of each edge of each cell
        fun leaving(v: Int, w: Int): Vector3 {
            val (a, b, c) = cellIndex(v); val (d, e, f) = cellIndex(w)
            val axis = if (a != d) 0 else if (b != e) 1 else 2
            val plane = when (axis) { 0 -> grid.min.x + maxOf(a, d) * cell; 1 -> grid.min.y + maxOf(b, e) * cell; else -> grid.min.z + maxOf(c, f) * cell }
            fun of(p: Vector3) = when (axis) { 0 -> p.x; 1 -> p.y; else -> p.z }
            val span = of(x[w]) - of(x[v])
            val t = if (abs(span) < 1e-12) 0.5 else ((plane - of(x[v])) / span).coerceIn(0.0, 1.0)
            return x[v] + (x[w] - x[v]) * t
        }
        val next = arrayOfNulls<Vector3>(x.size)
        for (v in x.indices) {
            // the small surface of the cell: for each of its edges, from where the surface leaves through one face, to
            // the crossing, to where it leaves through the other, each corner joined to the vertex
            val fixed = edgesOf[v].map { e ->
                val q = quads[e]
                val at = q.indexOf(v)
                Triple(leaving(v, q[(at + 3) % 4]), h[e], leaving(v, q[(at + 1) % 4]))
            }
            val pieces = fixed.flatMap { (p0, crossing, p1) -> listOf(p0 to crossing, crossing to p1) }
            // free to leave its cell, as sharp features want, but no further than [escape] of a cell beyond it
            val (ci, cj, ck) = cellIndex(v)
            val lo = grid.point(ci, cj, ck) - Vector3.ONE * (escape * cell)
            val hi = grid.point(ci, cj, ck) + Vector3.ONE * ((1 + escape) * cell)
            var here = x[v]
            for (r in 0 until inner) {
                // the sums of the normal equations: the distances to the spheres, towards their middles, the planes of
                // the crossings, and the last place
                val m = DoubleArray(9)
                val rhs = DoubleArray(3)
                fun add(dir: Vector3, weight: Double, value: Double) {
                    val d = doubleArrayOf(dir.x, dir.y, dir.z)
                    for (a in 0 until 3) {
                        for (b in 0 until 3) m[a * 3 + b] += weight * d[a] * d[b]
                        rhs[a] += weight * d[a] * value
                    }
                }
                for ((u, s) in assigned[v]) {
                    // the nearest point of the small surface, by its weight on the vertex
                    var best = Double.MAX_VALUE
                    var near = here; var alpha = 0.0; var rest = Vector3.ZERO
                    for ((a, b) in pieces) {
                        val (p, bary) = closestOnTriangle(u, here, a, b)
                        val d = (p - u).length
                        if (d < best) { best = d; near = p; alpha = bary.x; rest = a * bary.y + b * bary.z }
                    }
                    if (alpha < 1e-6) continue
                    val toward = near - u
                    if (toward.length < 1e-12) continue
                    val dir = toward.normalized
                    // the nearest point of the sphere, and the distance to it along the way to its middle, linear in
                    // the vertex: alpha x + rest
                    val onSphere = u + dir * s
                    add(dir * alpha, 1.0, dir.dot(onSphere - rest))
                }
                for (e in edgesOf[v]) add(n[e], hermiteWeight * hermiteWeight, n[e].dot(h[e]))
                for (a in 0 until 3) m[a * 3 + a] += damping
                rhs[0] += damping * here.x; rhs[1] += damping * here.y; rhs[2] += damping * here.z
                val moved = solve3(m, rhs)?.let { Vector3(it.x.coerceIn(lo.x, hi.x), it.y.coerceIn(lo.y, hi.y), it.z.coerceIn(lo.z, hi.z)) } ?: break
                val step = (moved - here).length
                here = moved
                if (step < 1e-5 * cell) break
            }
            next[v] = here
        }
        for (v in x.indices) x[v] = next[v]!!
        // each crossing and the way it faces moved some of the way to those of the plane through the four vertices
        // about its edge
        for ((e, q) in quads.withIndex()) {
            val points = q.map { x[it] }
            val middle = points.fold(Vector3.ZERO) { s, p -> s + p } / 4.0
            val cov = DoubleArray(9)
            for (p in points) {
                val d = doubleArrayOf(p.x - middle.x, p.y - middle.y, p.z - middle.z)
                for (a in 0 until 3) for (b in 0 until 3) cov[a * 3 + b] += d[a] * d[b]
            }
            val (values, vectors) = symmetricEigen(cov)
            val least = (0 until 3).minBy { values[it] }
            var normal = Vector3(vectors[least * 3], vectors[least * 3 + 1], vectors[least * 3 + 2])
            if (normal.length < 1e-12) continue
            normal = normal.normalized
            if (normal.dot(n[e]) < 0.0) normal = -normal
            val (pa, pb) = ends[e]
            val across = (pb - pa).dot(normal)
            if (abs(across) > 1e-12) {
                val y = pa + (pb - pa) * ((middle - pa).dot(normal) / across).coerceIn(0.0, 1.0)
                h[e] = h[e] + (y - h[e]) * update
            }
            n[e] = (n[e] + (normal - n[e]) * update).let { if (it.length > 1e-12) it.normalized else n[e] }
        }
    }

    val indices = mutableListOf<Int>()
    for ((e, q) in quads.withIndex()) {
        if (along[e]) indices += listOf(q[0], q[1], q[2], q[0], q[2], q[3]) else indices += listOf(q[0], q[2], q[1], q[0], q[3], q[2])
    }
    return creased(x.toList(), indices, crease)
}

/** the point of the triangle [a], [b], [c] nearest [p], and its weights on the corners, as Ericson has it */
private fun closestOnTriangle(p: Vector3, a: Vector3, b: Vector3, c: Vector3): Pair<Vector3, Vector3> {
    val ab = b - a; val ac = c - a; val ap = p - a
    val d1 = ab.dot(ap); val d2 = ac.dot(ap)
    if (d1 <= 0.0 && d2 <= 0.0) return a to Vector3(1.0, 0.0, 0.0)
    val bp = p - b
    val d3 = ab.dot(bp); val d4 = ac.dot(bp)
    if (d3 >= 0.0 && d4 <= d3) return b to Vector3(0.0, 1.0, 0.0)
    val vc = d1 * d4 - d3 * d2
    if (vc <= 0.0 && d1 >= 0.0 && d3 <= 0.0) { val v = d1 / (d1 - d3); return (a + ab * v) to Vector3(1 - v, v, 0.0) }
    val cp = p - c
    val d5 = ab.dot(cp); val d6 = ac.dot(cp)
    if (d6 >= 0.0 && d5 <= d6) return c to Vector3(0.0, 0.0, 1.0)
    val vb = d5 * d2 - d1 * d6
    if (vb <= 0.0 && d2 >= 0.0 && d6 <= 0.0) { val w = d2 / (d2 - d6); return (a + ac * w) to Vector3(1 - w, 0.0, w) }
    val va = d3 * d6 - d5 * d4
    if (va <= 0.0 && (d4 - d3) >= 0.0 && (d5 - d6) >= 0.0) {
        val w = (d4 - d3) / ((d4 - d3) + (d5 - d6))
        return (b + (c - b) * w) to Vector3(0.0, 1 - w, w)
    }
    val denom = 1.0 / (va + vb + vc)
    val v = vb * denom; val w = vc * denom
    return (a + ab * v + ac * w) to Vector3(1 - v - w, v, w)
}

/** the solution of the 3 by 3 system [m], by rows, times x is [b], by Cramer's rule; null when it has none */
private fun solve3(m: DoubleArray, b: DoubleArray): Vector3? {
    fun det(a: DoubleArray) = a[0] * (a[4] * a[8] - a[5] * a[7]) - a[1] * (a[3] * a[8] - a[5] * a[6]) + a[2] * (a[3] * a[7] - a[4] * a[6])
    val d = det(m)
    if (abs(d) < 1e-30) return null
    fun with(col: Int) = DoubleArray(9) { if (it % 3 == col) b[it / 3] else m[it] }
    return Vector3(det(with(0)) / d, det(with(1)) / d, det(with(2)) / d)
}
