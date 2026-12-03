package org.openrndr.extra.mesh.distance

import org.openrndr.extra.mesh.IMeshData
import org.openrndr.math.Vector3
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor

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

/**
 * the signed distance to [mesh] on a grid [cell] apart about it, [band] beyond it on each side: the distance to its
 * nearest triangle, worked out for the grid points within the band of each; the sign by a flood fill from the edges of
 * the grid over the points not next to the surface, those it does not reach inside, so that small holes in the mesh,
 * smaller than the cell, do not let the outside in; no further than the band either way
 */
fun signedDistanceGrid(mesh: IMeshData, cell: Double, band: Double): DistanceGrid {
    val triangles = mesh.triangulate().polygons
    val positions = mesh.vertexData.positions
    require(positions.isNotEmpty()) { "the mesh has no positions" }
    val lowest = positions.reduce { a, b -> org.openrndr.math.min(a, b) }
    val highest = positions.reduce { a, b -> org.openrndr.math.max(a, b) }
    val bounds = org.openrndr.shape.Box(lowest, highest.x - lowest.x, highest.y - lowest.y, highest.z - lowest.z)
    val min = bounds.corner - Vector3.ONE * (band + cell)
    val size = Vector3(bounds.width, bounds.height, bounds.depth) + Vector3.ONE * (2 * (band + cell))
    val nx = ceil(size.x / cell).toInt() + 1; val ny = ceil(size.y / cell).toInt() + 1; val nz = ceil(size.z / cell).toInt() + 1
    val distance = DoubleArray(nx * ny * nz) { band }
    for (triangle in triangles) {
        val a = positions[triangle.positions[0]]; val b = positions[triangle.positions[1]]; val c = positions[triangle.positions[2]]
        val lo = org.openrndr.math.min(a, org.openrndr.math.min(b, c)) - Vector3.ONE * band - min
        val hi = org.openrndr.math.max(a, org.openrndr.math.max(b, c)) + Vector3.ONE * band - min
        for (k in (lo.z / cell).toInt().coerceAtLeast(0)..floor(hi.z / cell).toInt().coerceAtMost(nz - 1))
            for (j in (lo.y / cell).toInt().coerceAtLeast(0)..floor(hi.y / cell).toInt().coerceAtMost(ny - 1))
                for (i in (lo.x / cell).toInt().coerceAtLeast(0)..floor(hi.x / cell).toInt().coerceAtMost(nx - 1)) {
                    val at = (k * ny + j) * nx + i
                    val d = triangleDistance(min + Vector3(i * cell, j * cell, k * cell), a, b, c)
                    if (d < distance[at]) distance[at] = d
                }
    }
    // the outside: reached from the edges without passing a point by the surface
    val wall = 0.87 * cell
    val outside = BooleanArray(distance.size)
    val queue = ArrayDeque<Int>()
    for (k in 0 until nz) for (j in 0 until ny) for (i in 0 until nx)
        if (i == 0 || j == 0 || k == 0 || i == nx - 1 || j == ny - 1 || k == nz - 1) {
            val at = (k * ny + j) * nx + i
            if (!outside[at]) { outside[at] = true; queue += at }
        }
    while (queue.isNotEmpty()) {
        val at = queue.removeFirst()
        val i = at % nx; val j = (at / nx) % ny; val k = at / (nx * ny)
        for ((di, dj, dk) in listOf(Triple(1, 0, 0), Triple(-1, 0, 0), Triple(0, 1, 0), Triple(0, -1, 0), Triple(0, 0, 1), Triple(0, 0, -1))) {
            val a = i + di; val b = j + dj; val c = k + dk
            if (a !in 0 until nx || b !in 0 until ny || c !in 0 until nz) continue
            val next = (c * ny + b) * nx + a
            if (outside[next] || distance[next] < wall) continue
            outside[next] = true
            queue += next
        }
    }
    // the points by the surface take the sign of their neighbours further from it
    val values = DoubleArray(distance.size) { at -> if (outside[at]) distance[at] else -distance[at] }
    for (at in values.indices) {
        if (distance[at] >= wall) continue
        val i = at % nx; val j = (at / nx) % ny; val k = at / (nx * ny)
        var out = 0.0
        for (dk in -1..1) for (dj in -1..1) for (di in -1..1) {
            val a = i + di; val b = j + dj; val c = k + dk
            if (a !in 0 until nx || b !in 0 until ny || c !in 0 until nz) continue
            val n = (c * ny + b) * nx + a
            if (distance[n] < wall) continue
            out += if (outside[n]) distance[n] else -distance[n]
        }
        values[at] = if (out >= 0.0) distance[at] else -distance[at]
    }
    return DistanceGrid(min, cell, nx, ny, nz, values, band)
}
