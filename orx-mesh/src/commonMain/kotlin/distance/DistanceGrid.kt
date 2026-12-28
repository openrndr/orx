package org.openrndr.extra.mesh.distance

import org.openrndr.extra.mesh.IMeshData
import org.openrndr.math.Vector3
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.sqrt

/*
 * Distance grids: signed distances sampled on a grid, of a mesh or of a distance function, from which shapes are made
 * again: the mesh itself, smoothed, grown or shrunk, see orx-mesh-generators' implicit meshing
 */

/**
 * Signed distances on a grid of [nx] by [ny] by [nz] points [cell] apart from [min], [values] by x, then y, then z;
 * negative inside, no further than [band] either way
 */
class DistanceGrid(
    val min: Vector3,
    val cell: Double,
    val nx: Int,
    val ny: Int,
    val nz: Int,
    val values: DoubleArray,
    val band: Double = Double.POSITIVE_INFINITY
) {
    init {
        require(values.size == nx * ny * nz) { "${values.size} values for a grid of $nx by $ny by $nz" }
    }

    val max: Vector3 get() = min + Vector3((nx - 1) * cell, (ny - 1) * cell, (nz - 1) * cell)

    /** the distance at grid point [i], [j], [k] */
    operator fun get(i: Int, j: Int, k: Int): Double = values[(k * ny + j) * nx + i]

    /** where grid point [i], [j], [k] is */
    fun point(i: Int, j: Int, k: Int) = min + Vector3(i * cell, j * cell, k * cell)

    /** the distance at [p], between the grid points about it, as far as the band outside the grid */
    fun at(p: Vector3): Double {
        val x = ((p.x - min.x) / cell).coerceIn(0.0, nx - 1.0001)
        val y = ((p.y - min.y) / cell).coerceIn(0.0, ny - 1.0001)
        val z = ((p.z - min.z) / cell).coerceIn(0.0, nz - 1.0001)
        val i = x.toInt(); val j = y.toInt(); val k = z.toInt()
        val u = x - i; val v = y - j; val w = z - k
        fun l(a: Double, b: Double, t: Double) = a + (b - a) * t
        val inside = l(
            l(l(this[i, j, k], this[i + 1, j, k], u), l(this[i, j + 1, k], this[i + 1, j + 1, k], u), v),
            l(l(this[i, j, k + 1], this[i + 1, j, k + 1], u), l(this[i, j + 1, k + 1], this[i + 1, j + 1, k + 1], u), v), w
        )
        // outside the grid, at least as far as from it
        val max = max
        val outside = Vector3(
            (min.x - p.x).coerceAtLeast(p.x - max.x).coerceAtLeast(0.0),
            (min.y - p.y).coerceAtLeast(p.y - max.y).coerceAtLeast(0.0),
            (min.z - p.z).coerceAtLeast(p.z - max.z).coerceAtLeast(0.0)
        ).length
        return inside + outside
    }

    /** this smoothed, by a gaussian of [sigma] along each axis in turn */
    fun blurred(sigma: Double): DistanceGrid {
        val radius = ceil(2.5 * sigma / cell).toInt()
        val kernel = DoubleArray(2 * radius + 1) { exp(-0.5 * ((it - radius) * cell / sigma).let { d -> d * d }) }
            .let { k -> val s = k.sum(); DoubleArray(k.size) { k[it] / s } }
        var a = values.copyOf()
        val strides = listOf(Triple(1, nx, 0), Triple(nx, ny, 1), Triple(nx * ny, nz, 2))
        for ((stride, count, axis) in strides) {
            val b = DoubleArray(a.size)
            for (k in 0 until nz) for (j in 0 until ny) for (i in 0 until nx) {
                val at = (k * ny + j) * nx + i
                val along = when (axis) {
                    0 -> i; 1 -> j; else -> k
                }
                var sum = 0.0
                for (o in -radius..radius) sum += kernel[o + radius] * a[at + ((along + o).coerceIn(0, count - 1) - along) * stride]
                b[at] = sum
            }
            a = b
        }
        return DistanceGrid(min, cell, nx, ny, nz, a, band)
    }
}

/**
 * The distances of [field] sampled on a grid from [min] to at least [max], [cell] apart, kept within [band] either
 * way
 */
fun distanceGrid(
    min: Vector3,
    max: Vector3,
    cell: Double,
    band: Double = Double.POSITIVE_INFINITY,
    field: (Vector3) -> Double
): DistanceGrid {
    val nx = ceil((max.x - min.x) / cell).toInt() + 1
    val ny = ceil((max.y - min.y) / cell).toInt() + 1
    val nz = ceil((max.z - min.z) / cell).toInt() + 1
    val values = DoubleArray(nx * ny * nz)
    for (k in 0 until nz) for (j in 0 until ny) for (i in 0 until nx) {
        values[(k * ny + j) * nx + i] = field(min + Vector3(i * cell, j * cell, k * cell)).coerceIn(-band, band)
    }
    return DistanceGrid(min, cell, nx, ny, nz, values, band)
}

/** the distance from [p] to the triangle [a], [b], [c], as Ericson has it in Real-Time Collision Detection */
fun triangleDistance(p: Vector3, a: Vector3, b: Vector3, c: Vector3): Double {
    val ab = b - a; val ac = c - a; val ap = p - a
    val d1 = ab.dot(ap); val d2 = ac.dot(ap)
    if (d1 <= 0.0 && d2 <= 0.0) return ap.length
    val bp = p - b
    val d3 = ab.dot(bp); val d4 = ac.dot(bp)
    if (d3 >= 0.0 && d4 <= d3) return bp.length
    val vc = d1 * d4 - d3 * d2
    if (vc <= 0.0 && d1 >= 0.0 && d3 <= 0.0) return (p - (a + ab * (d1 / (d1 - d3)))).length
    val cp = p - c
    val d5 = ab.dot(cp); val d6 = ac.dot(cp)
    if (d6 >= 0.0 && d5 <= d6) return cp.length
    val vb = d5 * d2 - d1 * d6
    if (vb <= 0.0 && d2 >= 0.0 && d6 <= 0.0) return (p - (a + ac * (d2 / (d2 - d6)))).length
    val va = d3 * d6 - d5 * d4
    if (va <= 0.0 && (d4 - d3) >= 0.0 && (d5 - d6) >= 0.0) return (p - (b + (c - b) * ((d4 - d3) / ((d4 - d3) + (d5 - d6))))).length
    val denom = 1.0 / (va + vb + vc)
    return (p - (a + ab * (vb * denom) + ac * (vc * denom))).length
}

/** runs the layers of [signedDistanceGrid] one after the other */
val sequentialLayers: (count: Int, layer: (k: Int) -> Unit) -> Unit = { count, layer -> for (k in 0 until count) layer(k) }

/**
 * the signed distance to [mesh] on a grid [cell] apart about it, [band] beyond it on each side: the distance to its
 * nearest triangle, worked out for the grid points within the band of each; the sign by a flood fill from the edges of
 * the grid over the points not next to the surface, those it does not reach inside, so that small holes in the mesh,
 * smaller than the cell, do not let the outside in; no further than the band either way.
 *
 * The distances and the signs next to the surface are worked out a layer of the grid along z at a time, each layer
 * writing only its own points, by [forEachLayer]: one after the other, or on the JVM in parallel by `parallelLayers`
 */
fun signedDistanceGrid(
    mesh: IMeshData,
    cell: Double,
    band: Double,
    forEachLayer: (count: Int, layer: (k: Int) -> Unit) -> Unit = sequentialLayers
): DistanceGrid {
    val positions = mesh.vertexData.positions
    require(positions.isNotEmpty()) { "the mesh has no positions" }
    // the corners of the triangles as plain numbers, x, y and z of each
    val corners = mesh.triangulate().polygons.flatMap { it.positions.take(3) }
    val p = DoubleArray(corners.size * 3)
    for ((at, index) in corners.withIndex()) {
        val c = positions[index]
        p[at * 3] = c.x; p[at * 3 + 1] = c.y; p[at * 3 + 2] = c.z
    }
    val n = corners.size / 3
    val lowest = positions.reduce { a, b -> org.openrndr.math.min(a, b) }
    val highest = positions.reduce { a, b -> org.openrndr.math.max(a, b) }
    val min = lowest - Vector3.ONE * (band + cell)
    val size = highest - lowest + Vector3.ONE * (2 * (band + cell))
    val nx = ceil(size.x / cell).toInt() + 1; val ny = ceil(size.y / cell).toInt() + 1; val nz = ceil(size.z / cell).toInt() + 1
    // the grid points each triangle is in the band of, from and to along each axis
    val from = IntArray(n * 3); val to = IntArray(n * 3)
    val low = doubleArrayOf(min.x, min.y, min.z); val last = intArrayOf(nx - 1, ny - 1, nz - 1)
    for (f in 0 until n) for (axis in 0 until 3) {
        val a = p[f * 9 + axis]; val b = p[f * 9 + 3 + axis]; val c = p[f * 9 + 6 + axis]
        from[f * 3 + axis] = ((minOf(a, b, c) - band - low[axis]) / cell).toInt().coerceAtLeast(0)
        to[f * 3 + axis] = floor((maxOf(a, b, c) + band - low[axis]) / cell).toInt().coerceAtMost(last[axis])
    }
    // squared until the end of each layer
    val distance = DoubleArray(nx * ny * nz) { band * band }
    forEachLayer(nz) { k ->
        val z = min.z + k * cell
        for (f in 0 until n) {
            if (k < from[f * 3 + 2] || k > to[f * 3 + 2]) continue
            val ax = p[f * 9]; val ay = p[f * 9 + 1]; val az = p[f * 9 + 2]
            val bx = p[f * 9 + 3] - ax; val by = p[f * 9 + 4] - ay; val bz = p[f * 9 + 5] - az
            val cx = p[f * 9 + 6] - ax; val cy = p[f * 9 + 7] - ay; val cz = p[f * 9 + 8] - az
            for (j in from[f * 3 + 1]..to[f * 3 + 1]) {
                val y = min.y + j * cell
                val row = (k * ny + j) * nx
                for (i in from[f * 3]..to[f * 3]) {
                    val d = squaredTriangleDistance(min.x + i * cell - ax, y - ay, z - az, bx, by, bz, cx, cy, cz)
                    if (d < distance[row + i]) distance[row + i] = d
                }
            }
        }
        for (at in k * ny * nx until (k + 1) * ny * nx) distance[at] = sqrt(distance[at])
    }
    // the outside: reached from the edges without passing a point by the surface
    val wall = 0.87 * cell
    val outside = BooleanArray(distance.size)
    val queue = IntArray(distance.size)
    var first = 0
    var end = 0
    fun reach(at: Int) {
        if (!outside[at]) { outside[at] = true; queue[end++] = at }
    }
    for (k in 0 until nz) for (j in 0 until ny) for (i in 0 until nx)
        if (i == 0 || j == 0 || k == 0 || i == nx - 1 || j == ny - 1 || k == nz - 1) reach((k * ny + j) * nx + i)
    while (first < end) {
        val at = queue[first++]
        val i = at % nx; val j = (at / nx) % ny; val k = at / (nx * ny)
        if (i + 1 < nx && distance[at + 1] >= wall) reach(at + 1)
        if (i > 0 && distance[at - 1] >= wall) reach(at - 1)
        if (j + 1 < ny && distance[at + nx] >= wall) reach(at + nx)
        if (j > 0 && distance[at - nx] >= wall) reach(at - nx)
        if (k + 1 < nz && distance[at + nx * ny] >= wall) reach(at + nx * ny)
        if (k > 0 && distance[at - nx * ny] >= wall) reach(at - nx * ny)
    }
    // the points by the surface take the sign of their neighbours further from it
    val values = DoubleArray(distance.size)
    forEachLayer(nz) { k ->
        for (j in 0 until ny) for (i in 0 until nx) {
            val at = (k * ny + j) * nx + i
            if (distance[at] >= wall) {
                values[at] = if (outside[at]) distance[at] else -distance[at]
                continue
            }
            var out = 0.0
            for (c in maxOf(k - 1, 0)..minOf(k + 1, nz - 1)) for (b in maxOf(j - 1, 0)..minOf(j + 1, ny - 1)) for (a in maxOf(i - 1, 0)..minOf(i + 1, nx - 1)) {
                val o = (c * ny + b) * nx + a
                if (distance[o] >= wall) out += if (outside[o]) distance[o] else -distance[o]
            }
            values[at] = if (out >= 0.0) distance[at] else -distance[at]
        }
    }
    return DistanceGrid(min, cell, nx, ny, nz, values, band)
}

/**
 * the square of the distance from a place to a triangle, as [triangleDistance], all of it from the first corner of the
 * triangle: the place [px], [py], [pz], and the other two corners [bx], [by], [bz] and [cx], [cy], [cz]
 */
private fun squaredTriangleDistance(px: Double, py: Double, pz: Double, bx: Double, by: Double, bz: Double, cx: Double, cy: Double, cz: Double): Double {
    // to the point s of the way to b and r of the way to c
    fun to(s: Double, r: Double): Double {
        val x = px - bx * s - cx * r; val y = py - by * s - cy * r; val z = pz - bz * s - cz * r
        return x * x + y * y + z * z
    }
    val d1 = bx * px + by * py + bz * pz; val d2 = cx * px + cy * py + cz * pz
    if (d1 <= 0.0 && d2 <= 0.0) return to(0.0, 0.0)
    val qx = px - bx; val qy = py - by; val qz = pz - bz
    val d3 = bx * qx + by * qy + bz * qz; val d4 = cx * qx + cy * qy + cz * qz
    if (d3 >= 0.0 && d4 <= d3) return to(1.0, 0.0)
    val vc = d1 * d4 - d3 * d2
    if (vc <= 0.0 && d1 >= 0.0 && d3 <= 0.0) return to(d1 / (d1 - d3), 0.0)
    val rx = px - cx; val ry = py - cy; val rz = pz - cz
    val d5 = bx * rx + by * ry + bz * rz; val d6 = cx * rx + cy * ry + cz * rz
    if (d6 >= 0.0 && d5 <= d6) return to(0.0, 1.0)
    val vb = d5 * d2 - d1 * d6
    if (vb <= 0.0 && d2 >= 0.0 && d6 <= 0.0) return to(0.0, d2 / (d2 - d6))
    val va = d3 * d6 - d5 * d4
    if (va <= 0.0 && d4 - d3 >= 0.0 && d5 - d6 >= 0.0) {
        val s = (d4 - d3) / ((d4 - d3) + (d5 - d6))
        return to(1.0 - s, s)
    }
    val all = 1.0 / (va + vb + vc)
    return to(vb * all, vc * all)
}
