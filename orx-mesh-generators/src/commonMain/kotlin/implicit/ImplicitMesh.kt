package org.openrndr.extra.meshgenerators.implicit

import org.openrndr.extra.mesh.IndexedPolygon
import org.openrndr.extra.mesh.MeshData
import org.openrndr.extra.mesh.VertexData
import org.openrndr.math.Vector2
import org.openrndr.math.Vector3
import org.openrndr.shape.Box
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.sqrt

/**
 * A mesh of the surface where [field] is 0, between [min] and [max], in cells of [cell]: inside where the field is
 * below 0, as a signed distance field is. By surface nets: a vertex in every cell the surface passes through, at the
 * mean of where it crosses the edges of the cell, and a quad, two triangles, across every edge of the grid it crosses,
 * between the four cells around that edge, facing the way the field rises; the normals of the field's gradient there,
 * so that the surface is shaded smooth; texture coordinates of x and y, a repeat a unit. The surface should be closed
 * within the box, or it is open where the box cuts it. The vertices are shared by the triangles around them.
 *
 * When [sharp], by dual contouring, as Ju, Losasso, Schaefer and Warren have it in Dual Contouring of Hermite Data,
 * 2002, with the field itself to ask rather than samples of it only: where the surface crosses each edge found by
 * bisection, its normal there by the gradient of the field, and the vertex of the cell where it best fits the planes
 * through those crossings, square to those normals; least squares, in the directions the planes do not settle kept to
 * the mean of the crossings, and kept in its cell; so that edges and corners where the surface folds sharply are
 * met, rather than rounded off. Its normals then of its faces, each averaged with those around it that turn from it by
 * less than [crease] degrees, so that a sharp edge is shaded sharp and a curve smooth, see [creasedNormals].
 *
 * Surface nets are the fastest and give smooth surfaces; with [sharp] the field is asked more often, for surfaces with
 * edges and corners. When only distances on a grid are known, not the field, use [sdfDualContouring] instead.
 *
 * Without [normals] the mesh has none, sharp or not, and its triangles no normal indices: the field is not asked for
 * its gradient at the vertices, nor are the normals of the faces averaged; the positions, texture coordinates and
 * triangles are the same as with them. For when only the shape is wanted.
 *
 * With a [lipschitz] bound, the most the field changes a unit, it is asked at the corners of every cell only where
 * the surface can be: first at every fourth corner, then at all corners of a block of four by four by four cells only
 * when its eight corners are not all far enough from the surface, by the bound, to be sure that it does not pass
 * through the block. The mesh is then the same as without, but for fewer asks: a signed distance field changes by 1 a
 * unit, one that understates the distance, such as one capped at a band, by less. Warping, twisting or scaling a field
 * can make it steeper; a bound too small loses parts of the surface without warning, thin or small ones first. Without
 * it, null, every corner is asked.
 *
 * [lipschitz] holds outside, where the field is above 0, and inside too unless [lipschitzInside] says otherwise: a
 * bound of its own for the inside, where the field is below 0, or null when none is known there, for blocks inside to
 * be asked in full. For a field whose distance jumps inside, as that of [Sdf.ellipsoid] does, or of a blend of one;
 * each side is left out only by its own bound, so that it is enough that the field, kept at 0 or above, or at 0 or
 * below, changes by no more than it. Without either, every corner is asked.
 *
 * Most of the time goes into asking [field]: at the corners of every cell, along the edges the surface crosses for
 * the vertices, and about the vertices for the normals. [forEachSlice] runs each of those in slices, of constant z
 * for the corners and the vertices, of runs of vertices for the normals: by default one after the other; on the JVM
 * [parallelSlices] runs them on all cores, for a [field] that can be called from several threads at once. The mesh is
 * the same either way.
 */
fun implicitMesh(
    min: Vector3,
    max: Vector3,
    cell: Double,
    sharp: Boolean = false,
    crease: Double = 40.0,
    normals: Boolean = true,
    lipschitz: Double? = null,
    lipschitzInside: Double? = lipschitz,
    forEachSlice: (count: Int, slice: (k: Int) -> Unit) -> Unit = sequentialSlices,
    field: (Vector3) -> Double
): MeshData {
    val nx = ceil((max.x - min.x) / cell).toInt()
    val ny = ceil((max.y - min.y) / cell).toInt()
    val nz = ceil((max.z - min.z) / cell).toInt()
    // the field at the corners of the cells
    fun corner(i: Int, j: Int, k: Int) = Vector3(min.x + i * cell, min.y + j * cell, min.z + k * cell)
    val sx = nx + 1
    val sy = ny + 1
    val values = DoubleArray(sx * sy * (nz + 1))
    if (lipschitz == null && lipschitzInside == null) {
        forEachSlice(nz + 1) { k -> for (j in 0..ny) for (i in 0..nx) values[(k * sy + j) * sx + i] = field(corner(i, j, k)) }
    } else {
        coarseFill(nx, ny, nz, cell, lipschitz, lipschitzInside, values, ::corner, forEachSlice, field)
    }
    fun value(i: Int, j: Int, k: Int) = values[(k * sy + j) * sx + i]

    // a vertex in every cell the surface passes through, at the mean of the crossings of its twelve edges; found a slice
    // of cells of constant z at a time, and numbered in the order of the slices, so that it is the same however they run
    val edges = listOf(
        intArrayOf(0, 0, 0, 1, 0, 0), intArrayOf(0, 1, 0, 1, 1, 0), intArrayOf(0, 0, 1, 1, 0, 1), intArrayOf(0, 1, 1, 1, 1, 1),
        intArrayOf(0, 0, 0, 0, 1, 0), intArrayOf(1, 0, 0, 1, 1, 0), intArrayOf(0, 0, 1, 0, 1, 1), intArrayOf(1, 0, 1, 1, 1, 1),
        intArrayOf(0, 0, 0, 0, 0, 1), intArrayOf(1, 0, 0, 1, 0, 1), intArrayOf(0, 1, 0, 0, 1, 1), intArrayOf(1, 1, 0, 1, 1, 1)
    )
    val foundCells = arrayOfNulls<IntArray>(nz)
    val foundPositions = arrayOfNulls<List<Vector3>>(nz)
    forEachSlice(nz) { k ->
        val cells = ArrayList<Int>()
        val at = ArrayList<Vector3>()
        val crossings = ArrayList<Vector3>(12)
        for (j in 0 until ny) for (i in 0 until nx) {
            crossings.clear()
            for (e in edges) {
                val a = value(i + e[0], j + e[1], k + e[2])
                val b = value(i + e[3], j + e[4], k + e[5])
                if ((a < 0.0) == (b < 0.0)) continue
                val pa = corner(i + e[0], j + e[1], k + e[2])
                val pb = corner(i + e[3], j + e[4], k + e[5])
                crossings += if (sharp) crossing(pa, pb, a, field) else pa + (pb - pa) * (a / (a - b))
            }
            if (crossings.isNotEmpty()) {
                cells += (k * ny + j) * nx + i
                val mean = crossings.fold(Vector3.ZERO) { s, c -> s + c } / crossings.size.toDouble()
                at += if (sharp) fitted(crossings, mean, corner(i, j, k), cell, field) else mean
            }
        }
        foundCells[k] = cells.toIntArray()
        foundPositions[k] = at
    }
    val vertexOf = IntArray(nx * ny * nz) { -1 }
    val positions = ArrayList<Vector3>(foundCells.sumOf { it!!.size })
    for (k in 0 until nz) {
        for ((n, c) in foundCells[k]!!.withIndex()) vertexOf[c] = positions.size + n
        positions += foundPositions[k]!!
    }
    fun vertex(i: Int, j: Int, k: Int) =
        if (i in 0 until nx && j in 0 until ny && k in 0 until nz) vertexOf[(k * ny + j) * nx + i] else -1

    // a quad across every edge of the grid the surface crosses, between the four cells around it, facing the way the
    // field rises along the edge, out of what is inside. The cells go round the edge as the two other axes turn,
    // y to z about x, z to x about y, x to y about z, so that they face along it, and the other way round when the
    // field falls along it
    val indices = mutableListOf<Int>()
    fun quad(a: Int, b: Int, c: Int, d: Int, along: Boolean) {
        if (a < 0 || b < 0 || c < 0 || d < 0) return
        if (along) indices += listOf(a, b, c, a, c, d) else indices += listOf(a, c, b, a, d, c)
    }
    for (k in 0..nz) for (j in 0..ny) for (i in 0..nx) {
        val here = value(i, j, k)
        if (i < nx && (here < 0.0) != (value(i + 1, j, k) < 0.0))
            quad(vertex(i, j - 1, k - 1), vertex(i, j, k - 1), vertex(i, j, k), vertex(i, j - 1, k), here < 0.0)
        if (j < ny && (here < 0.0) != (value(i, j + 1, k) < 0.0))
            quad(vertex(i - 1, j, k - 1), vertex(i - 1, j, k), vertex(i, j, k), vertex(i, j, k - 1), here < 0.0)
        if (k < nz && (here < 0.0) != (value(i, j, k + 1) < 0.0))
            quad(vertex(i - 1, j - 1, k), vertex(i, j - 1, k), vertex(i, j, k), vertex(i - 1, j, k), here < 0.0)
    }

    if (!normals) return MeshData(
        VertexData(positions = positions, textureCoords = positions.map { Vector2(it.x, it.y) }),
        indices.chunked(3).map { IndexedPolygon(it, it, emptyList(), emptyList(), emptyList(), emptyList()) }
    )
    if (sharp) return creased(positions, indices, crease)

    // the normals of the gradient of the field, by central differences a tenth of a cell either way; in runs of
    // vertices, each run as a slice
    val e = cell * 0.1
    val run = 1024
    val gradients = arrayOfNulls<Vector3>(positions.size)
    forEachSlice((positions.size + run - 1) / run) { r ->
        for (n in r * run until minOf(positions.size, (r + 1) * run)) {
            val p = positions[n]
            gradients[n] = Vector3(
                field(p + Vector3(e, 0.0, 0.0)) - field(p - Vector3(e, 0.0, 0.0)),
                field(p + Vector3(0.0, e, 0.0)) - field(p - Vector3(0.0, e, 0.0)),
                field(p + Vector3(0.0, 0.0, e)) - field(p - Vector3(0.0, 0.0, e))
            ).let { if (it.length > 1e-12) it.normalized else Vector3.UNIT_Y }
        }
    }
    return MeshData(
        VertexData(positions = positions, textureCoords = positions.map { Vector2(it.x, it.y) }, normals = gradients.map { it!! }),
        triangles(indices)
    )
}

/**
 * A mesh of the surface where [field] is 0 within [bounds], in cells of [cell], see the [implicitMesh] of a minimum
 * and a maximum.
 */
fun implicitMesh(
    bounds: Box,
    cell: Double,
    sharp: Boolean = false,
    crease: Double = 40.0,
    normals: Boolean = true,
    lipschitz: Double? = null,
    lipschitzInside: Double? = lipschitz,
    forEachSlice: (count: Int, slice: (k: Int) -> Unit) -> Unit = sequentialSlices,
    field: (Vector3) -> Double
): MeshData = implicitMesh(
    bounds.corner, bounds.corner + Vector3(bounds.width, bounds.height, bounds.depth), cell, sharp, crease, normals, lipschitz,
    lipschitzInside, forEachSlice, field
)

/**
 * the field at the corners of the [nx] by [ny] by [nz] cells into [values], asked only where the surface can be: first
 * at every fourth corner along each axis, and the last; then, in each block of four by four by four cells between
 * those, at every corner only when one of its eight corners is within reach of the surface, or they are not all on one
 * side of it. Within a block no corner is further from the nearest of its eight than half its diagonal, 2√3 cells, so
 * that a field that changes by no more than [lipschitz] a unit keeps its sign there when all eight are further than
 * that times [lipschitz] from 0; rounded up to 3.5 cells. Above 0 that is [lipschitz], below it [lipschitzInside],
 * and a side without a bound is always asked. The corners of a block left out are given the value of its
 * first corner, of the same sign, unless a block next to them asks them; as only the signs of those are read, the mesh
 * is the same as when all are asked.
 */
private fun coarseFill(
    nx: Int, ny: Int, nz: Int, cell: Double, lipschitz: Double?, lipschitzInside: Double?, values: DoubleArray,
    corner: (Int, Int, Int) -> Vector3,
    forEachSlice: (count: Int, slice: (k: Int) -> Unit) -> Unit,
    field: (Vector3) -> Double
) {
    require(lipschitz == null || lipschitz > 0.0) { "lipschitz must be above 0" }
    require(lipschitzInside == null || lipschitzInside > 0.0) { "lipschitzInside must be above 0" }
    // how far above 0 and below it all eight corners must be for a block to be left out, never without a bound
    val farOutside = if (lipschitz == null) Double.POSITIVE_INFINITY else 3.5 * lipschitz * cell
    val farInside = if (lipschitzInside == null) Double.POSITIVE_INFINITY else 3.5 * lipschitzInside * cell
    val sx = nx + 1
    val sy = ny + 1
    fun index(i: Int, j: Int, k: Int) = (k * sy + j) * sx + i
    // the blocks along each axis, the last smaller when the cells do not come in fours, and where each begins
    val bx = (nx + 3) / 4
    val by = (ny + 3) / 4
    val bz = (nz + 3) / 4
    fun at(b: Int, n: Int) = minOf(4 * b, n)
    forEachSlice(bz + 1) { c -> val k = at(c, nz); for (b in 0..by) for (a in 0..bx) at(a, nx).let { i -> at(b, ny).let { j -> values[index(i, j, k)] = field(corner(i, j, k)) } } }

    val active = BooleanArray(bx * by * bz)
    forEachSlice(bz) { c ->
        for (b in 0 until by) for (a in 0 until bx) {
            val first = values[index(at(a, nx), at(b, ny), at(c, nz))]
            var on = false
            for (o in 0 until 8) {
                val v = values[index(at(a + (o and 1), nx), at(b + (o shr 1 and 1), ny), at(c + (o shr 2 and 1), nz))]
                if ((v < 0.0) != (first < 0.0) || (if (v < 0.0) -v <= farInside else v <= farOutside)) { on = true; break }
            }
            active[(c * by + b) * bx + a] = on
        }
    }

    // the blocks a corner is in along an axis: the one it begins or lies in, and the one before when it ends that
    fun blocksOf(i: Int, blocks: Int): IntArray {
        val own = minOf(i / 4, blocks - 1)
        return if (i % 4 == 0 && i / 4 - 1 in 0 until own) intArrayOf(own, i / 4 - 1) else intArrayOf(own)
    }
    val blocksX = Array(sx) { blocksOf(it, bx) }
    val blocksY = Array(sy) { blocksOf(it, by) }
    forEachSlice(nz + 1) { k ->
        val inZ = blocksOf(k, bz)
        val coarseK = k % 4 == 0 || k == nz
        for (j in 0..ny) {
            val coarseJK = coarseK && (j % 4 == 0 || j == ny)
            for (i in 0..nx) {
                if (coarseJK && (i % 4 == 0 || i == nx)) continue
                var asked = false
                search@ for (c in inZ) for (b in blocksY[j]) for (a in blocksX[i]) if (active[(c * by + b) * bx + a]) { asked = true; break@search }
                values[index(i, j, k)] = if (asked) field(corner(i, j, k)) else {
                    val c = inZ[0]; val b = blocksY[j][0]; val a = blocksX[i][0]
                    values[index(at(a, nx), at(b, ny), at(c, nz))]
                }
            }
        }
    }
}

/** runs the slices of [implicitMesh] one after the other */
val sequentialSlices: (count: Int, slice: (k: Int) -> Unit) -> Unit = { count, slice -> for (k in 0 until count) slice(k) }

/** the triangles of [indices], three at a time, their positions, texture coordinates and normals all by the same index */
internal fun triangles(indices: List<Int>): List<IndexedPolygon> = indices.chunked(3).map {
    IndexedPolygon(it, it, emptyList(), it, emptyList(), emptyList())
}

/** where the surface crosses the edge from [pa] to [pb], the field [a] at [pa] of the other sign than at [pb]: by bisection */
private fun crossing(pa: Vector3, pb: Vector3, a: Double, field: (Vector3) -> Double): Vector3 {
    var lo = 0.0
    var hi = 1.0
    val inside = a < 0.0
    repeat(12) {
        val t = (lo + hi) * 0.5
        if ((field(pa + (pb - pa) * t) < 0.0) == inside) lo = t else hi = t
    }
    return pa + (pb - pa) * ((lo + hi) * 0.5)
}

/** the gradient of [field] at [p], by central differences [e] either way, of unit length */
private fun gradient(p: Vector3, e: Double, field: (Vector3) -> Double): Vector3 {
    val g = Vector3(
        field(p + Vector3(e, 0.0, 0.0)) - field(p - Vector3(e, 0.0, 0.0)),
        field(p + Vector3(0.0, e, 0.0)) - field(p - Vector3(0.0, e, 0.0)),
        field(p + Vector3(0.0, 0.0, e)) - field(p - Vector3(0.0, 0.0, e))
    )
    return if (g.length > 1e-12) g.normalized else Vector3.ZERO
}

/**
 * the point that best fits the planes through [crossings], square to the normals of the field there: the least
 * squares solution of n · x = n · p for them all, about their [mean], from the eigenvectors of AᵀA, those of
 * eigenvalues below a hundredth of the largest, a tenth in the singular values of A, left at the mean; kept in the
 * cell from [low], [cell] a side
 */
private fun fitted(crossings: List<Vector3>, mean: Vector3, low: Vector3, cell: Double, field: (Vector3) -> Double): Vector3 {
    val m = DoubleArray(9)
    val r = DoubleArray(3)
    for (c in crossings) {
        val n = gradient(c, cell * 0.01, field)
        val d = n.dot(c - mean)
        val nn = doubleArrayOf(n.x, n.y, n.z)
        for (a in 0 until 3) {
            for (b in 0 until 3) m[a * 3 + b] += nn[a] * nn[b]
            r[a] += nn[a] * d
        }
    }
    val (values, vectors) = symmetricEigen(m)
    val largest = values.maxOrNull() ?: 0.0
    var x = Vector3.ZERO
    for (k in 0 until 3) {
        if (values[k] < 0.01 * largest || values[k] <= 1e-12) continue
        val v = Vector3(vectors[k * 3], vectors[k * 3 + 1], vectors[k * 3 + 2])
        x += v * ((v.x * r[0] + v.y * r[1] + v.z * r[2]) / values[k])
    }
    val p = mean + x
    return Vector3(p.x.coerceIn(low.x, low.x + cell), p.y.coerceIn(low.y, low.y + cell), p.z.coerceIn(low.z, low.z + cell))
}

/**
 * the eigenvalues and eigenvectors of the symmetric 3 by 3 matrix [m], by rows, by the rotations of Jacobi: the values,
 * and the vectors, the k-th at 3k
 */
internal fun symmetricEigen(m: DoubleArray): Pair<DoubleArray, DoubleArray> {
    val a = m.copyOf()
    val v = doubleArrayOf(1.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 1.0)
    repeat(24) {
        for ((p, q) in listOf(0 to 1, 0 to 2, 1 to 2)) {
            val apq = a[p * 3 + q]
            if (abs(apq) < 1e-15) continue
            val theta = (a[q * 3 + q] - a[p * 3 + p]) / (2.0 * apq)
            val t = (if (theta >= 0.0) 1.0 else -1.0) / (abs(theta) + sqrt(theta * theta + 1.0))
            val c = 1.0 / sqrt(t * t + 1.0)
            val s = t * c
            for (k in 0 until 3) {
                val akp = a[k * 3 + p]; val akq = a[k * 3 + q]
                a[k * 3 + p] = c * akp - s * akq; a[k * 3 + q] = s * akp + c * akq
            }
            for (k in 0 until 3) {
                val apk = a[p * 3 + k]; val aqk = a[q * 3 + k]
                a[p * 3 + k] = c * apk - s * aqk; a[q * 3 + k] = s * apk + c * aqk
            }
            for (k in 0 until 3) {
                val vkp = v[k * 3 + p]; val vkq = v[k * 3 + q]
                v[k * 3 + p] = c * vkp - s * vkq; v[k * 3 + q] = s * vkp + c * vkq
            }
        }
    }
    // the eigenvectors are the columns of v
    val vectors = DoubleArray(9) { v[(it % 3) * 3 + it / 3] }
    return doubleArrayOf(a[0], a[4], a[8]) to vectors
}
