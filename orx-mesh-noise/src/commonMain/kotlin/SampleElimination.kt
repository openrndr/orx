/*
 * Weighted sample elimination, as Cem Yuksel has it in Sample Elimination for Generating Poisson Disk Sample Sets,
 * Computer Graphics Forum 34, 2, 2015, and in cySampleElim.h of his cyCodeBase, written anew in Kotlin, under its
 * license:
 *
 * Copyright (c) 2016, Cem Yuksel <cem@cemyuksel.com>
 * All rights reserved.
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy of this software and associated
 * documentation files (the "Software"), to deal in the Software without restriction, including without limitation the
 * rights to use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of the Software, and to
 * permit persons to whom the Software is furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all copies or substantial portions of the
 * Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE
 * WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR
 * COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR
 * OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.
 */
package org.openrndr.extra.mesh.noise

import org.openrndr.extra.mesh.IIndexedPolygon
import org.openrndr.extra.mesh.IMeshData
import org.openrndr.extra.mesh.IVertexData
import org.openrndr.extra.mesh.Point
import org.openrndr.extra.mesh.position
import org.openrndr.math.Vector2
import org.openrndr.math.Vector3
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.random.Random

/*
 * Points spread as blue noise, as a Poisson disk sample set is, none too near another, by weighted sample elimination:
 * of many more points thrown at random, the one most crowded by its neighbours taken away, again and again, until as
 * many as are wanted are left; on the surface of a mesh, or in the unit square, tiling it
 */

/**
 * A sample on the surface of a mesh
 *
 * @property triangle the index of the triangle the sample is on, in the polygons of the triangulated mesh,
 *                    `triangulate().polygons`
 * @property barycentric where on the triangle the sample is, by the weights of its corners
 * @property position the position of the sample
 * @property normal the normal at the sample, interpolated from the normals of the mesh when it has them, the normal of
 *                  the triangle when it has not
 */
data class SurfaceSample(
    val triangle: Int,
    val barycentric: Barycentric,
    val position: Vector3,
    val normal: Vector3
)

/**
 * Generates [count] points spread over the surface of the mesh as blue noise: no two of them much nearer to each other
 * than the others are. [oversample] times as many points are thrown uniformly over the surface, of which the most
 * crowded are eliminated one by one, by the weighted sample elimination of Cem Yuksel, Sample Elimination for
 * Generating Poisson Disk Sample Sets, 2015. Neighbours are found in space, so points close across a thin gap count as
 * close.
 *
 * @param count the number of points to generate
 * @param oversample how many times as many points are thrown before elimination, 5 is usually enough
 * @param progressive when true the points are in an order in which every first part of them is spread out as well,
 *                    such that the first n of them can be used for any n
 * @param random the random number generator for the points that are thrown
 * @return a list of [SurfaceSample], each with its triangle, barycentric coordinates, position and normal
 */
fun IMeshData.blueNoiseSamples(
    count: Int,
    oversample: Int = 5,
    progressive: Boolean = false,
    random: Random = Random.Default
): List<SurfaceSample> = blueNoiseEx(count, oversample, progressive, random) { index, triangle, vertexData, b ->
    val normal = if (triangle.normals.isNotEmpty() && vertexData.normals.isNotEmpty()) {
        val n = vertexData.normals
        (n[triangle.normals[0]] * b.x + n[triangle.normals[1]] * b.y + n[triangle.normals[2]] * b.z).normalized
    } else {
        triangle.faceNormal(vertexData)
    }
    SurfaceSample(index, b, triangle.position(vertexData, b), normal)
}

/**
 * Generates [count] positions spread over the surface of the mesh as blue noise, see [blueNoiseSamples].
 */
fun IMeshData.blueNoise(
    count: Int,
    oversample: Int = 5,
    progressive: Boolean = false,
    random: Random = Random.Default
): List<Vector3> = blueNoiseEx(count, oversample, progressive, random) { _, triangle, vertexData, b ->
    positionSampleFunction(triangle, vertexData, b)
}

/**
 * Generates [count] points, with all attributes of the mesh interpolated, spread over the surface of the mesh as blue
 * noise, see [blueNoiseSamples].
 */
fun IMeshData.blueNoisePoints(
    count: Int,
    oversample: Int = 5,
    progressive: Boolean = false,
    random: Random = Random.Default
): List<Point> = blueNoiseEx(count, oversample, progressive, random) { _, triangle, vertexData, b ->
    pointSampleFunction(triangle, vertexData, b)
}

/**
 * Generates [count] samples spread over the surface of the mesh as blue noise, see [blueNoiseSamples], each made by
 * [sampleFunction] from the index of its triangle in the triangulated mesh, the triangle, the vertex data and the
 * barycentric coordinates of the sample.
 */
fun <T> IMeshData.blueNoiseEx(
    count: Int,
    oversample: Int = 5,
    progressive: Boolean = false,
    random: Random = Random.Default,
    sampleFunction: (index: Int, triangle: IIndexedPolygon, vertexData: IVertexData, barycentric: Barycentric) -> T
): List<T> {
    require(count >= 0) { "count must not be negative" }
    if (count == 0) return emptyList()
    val triangles = triangulate().polygons
    require(triangles.isNotEmpty()) { "the mesh has no triangles" }

    val cumulative = DoubleArray(triangles.size)
    var total = 0.0
    for ((i, triangle) in triangles.withIndex()) {
        total += triangle.area(vertexData)
        cumulative[i] = total
    }
    require(total > 0.0) { "the mesh has no area" }

    // uniformly over the surface: a triangle by its area, a place on it by uniform barycentric coordinates
    val thrownTriangles = IntArray(count * max(oversample, 1))
    val thrown = List(thrownTriangles.size) {
        val t = firstAtLeast(cumulative, random.nextDouble() * total)
        thrownTriangles[it] = t
        uniformBarycentric(random.nextDouble(), random.nextDouble())
    }
    val positions = List(thrown.size) { triangles[thrownTriangles[it]].position(vertexData, thrown[it]) }

    val kept = if (thrown.size > count) {
        // the largest disk radius for so many on so much surface, packed hexagonally, and the reach of weights twice
        val reach = 2.0 * sqrt(total / (count * 2.0 * sqrt(3.0)))
        val order = eliminate(thrown.size, count, reach, Neighbours3D(positions, reach)::near).take(count)
        if (progressive) progressively(order, reach, sqrt(2.0)) { subset, r ->
            Neighbours3D(subset.map { positions[it] }, r)::near
        } else order
    } else {
        thrown.indices.toList()
    }
    return kept.map { sampleFunction(thrownTriangles[it], triangles[thrownTriangles[it]], vertexData, thrown[it]) }
}

/**
 * Generates [count] positions in the unit square as blue noise that tiles it: the positions of one square and those of
 * the next are as far apart across their shared edge as they are within. [oversample] times as many positions are
 * thrown at random, of which the most crowded are eliminated one by one, with distances wrapping around the square, by
 * the weighted sample elimination of Cem Yuksel, Sample Elimination for Generating Poisson Disk Sample Sets, 2015.
 * The positions are in an order in which every first part of them is spread out as well.
 *
 * @param count the number of positions to generate
 * @param oversample how many times as many positions are thrown before elimination
 * @param random the random number generator for the positions that are thrown
 * @return a list of positions in [0, 1) x [0, 1)
 */
fun tiledBlueNoise(count: Int, oversample: Int = 5, random: Random = Random.Default): List<Vector2> {
    require(count >= 0) { "count must not be negative" }
    val thrown = List(count * max(oversample, 1)) { Vector2(random.nextDouble(), random.nextDouble()) }
    if (thrown.size <= count) return thrown

    fun neighbours(subset: List<Int>, reach: Double): (Int, (Int, Double) -> Unit) -> Unit {
        // a grid over the square, wrapping, of cells at least the reach wide
        val n = max(1, (1.0 / reach).toInt())
        val cells = Array(n * n) { mutableListOf<Int>() }
        fun cell(v: Double) = (v * n).toInt().coerceIn(0, n - 1)
        for ((k, i) in subset.withIndex()) cells[cell(thrown[i].y) * n + cell(thrown[i].x)] += k
        // the cells around a cell, each once also when the grid is narrower than three cells
        val around = IntArray(9)
        return { k, visit ->
            val p = thrown[subset[k]]
            val cx = cell(p.x)
            val cy = cell(p.y)
            var arounds = 0
            for (dy in -1..1) for (dx in -1..1) {
                val c = ((cy + dy + n) % n) * n + (cx + dx + n) % n
                var seen = false
                for (a in 0 until arounds) if (around[a] == c) seen = true
                if (!seen) around[arounds++] = c
            }
            for (a in 0 until arounds) {
                for (j in cells[around[a]]) {
                    val q = thrown[subset[j]]
                    var ax = abs(p.x - q.x)
                    var ay = abs(p.y - q.y)
                    ax = min(ax, 1.0 - ax)
                    ay = min(ay, 1.0 - ay)
                    val d = sqrt(ax * ax + ay * ay)
                    if (d < reach) visit(j, d)
                }
            }
        }
    }

    val reach = 2.0 * sqrt(1.0 / (count * 2.0 * sqrt(3.0)))
    val all = thrown.indices.toList()
    val kept = eliminate(thrown.size, count, reach, neighbours(all, reach)).take(count)
    return progressively(kept, reach, sqrt(2.0), ::neighbours).map { thrown[it] }
}

/** the index of the first of the ascending [values] that is at least [value], the last index when none is */
private fun firstAtLeast(values: DoubleArray, value: Double): Int {
    var lo = 0
    var hi = values.lastIndex
    while (lo < hi) {
        val mid = (lo + hi) ushr 1
        if (values[mid] < value) lo = mid + 1 else hi = mid
    }
    return lo
}

/** the normal of a triangle, the y axis for a triangle without area */
private fun IIndexedPolygon.faceNormal(vertexData: IVertexData): Vector3 {
    val p = vertexData.positions
    val n = (p[positions[1]] - p[positions[0]]).cross(p[positions[2]] - p[positions[0]])
    return if (n.squaredLength > 1E-40) n.normalized else Vector3.UNIT_Y
}

/**
 * Which [keep] of [count] points to keep, eliminating the rest, the most crowded first: each weighed by its neighbours
 * within [reach], as [near] gives them for a point with their distances, by (1 - d / reach) to the power 8, nearer than
 * a little of reach counted as that near, as Yuksel limits weights.
 *
 * @return the indices of the points, the kept first, then the eliminated, the last eliminated first
 */
private fun eliminate(count: Int, keep: Int, reach: Double, near: (Int, (Int, Double) -> Unit) -> Unit): IntArray {
    require(keep in 1 until count) { "keep fewer than there are, and some" }
    val limit = reach * (1.0 - (keep.toDouble() / count).pow(1.5)) * 0.65
    fun weight(d: Double) = (1.0 - max(d, limit) / reach).coerceAtLeast(0.0).pow(8.0)
    val w = DoubleArray(count)
    for (i in 0 until count) near(i) { j, d -> if (j != i) w[i] += weight(d) }

    // a heap of the points by their weights, the heaviest on top, with where each is in it
    val heap = IntArray(count) { it }
    val at = IntArray(count) { it }
    fun swap(a: Int, b: Int) {
        val t = heap[a]
        heap[a] = heap[b]
        heap[b] = t
        at[heap[a]] = a
        at[heap[b]] = b
    }

    var size = count
    fun down(start: Int) {
        var i = start
        while (true) {
            val l = 2 * i + 1
            val r = l + 1
            var top = i
            if (l < size && w[heap[l]] > w[heap[top]]) top = l
            if (r < size && w[heap[r]] > w[heap[top]]) top = r
            if (top == i) return
            swap(i, top)
            i = top
        }
    }
    for (i in count / 2 - 1 downTo 0) down(i)

    val gone = BooleanArray(count)
    while (size > keep) {
        val i = heap[0]
        size--
        swap(0, size)
        down(0)
        gone[i] = true
        // its neighbours less crowded by it, lower in the heap
        near(i) { j, d ->
            if (j != i && !gone[j]) {
                w[j] -= weight(d)
                down(at[j])
            }
        }
    }
    return heap
}

/**
 * [kept] ordered such that every first half of it is spread out too: half of it eliminated with a reach larger by
 * [grow], the rest after it, the last eliminated first, and so on down
 *
 * @param neighboursOf the neighbours of the points of a subset of [kept], by their indices in the subset
 */
private fun progressively(
    kept: List<Int>,
    reach: Double,
    grow: Double,
    neighboursOf: (List<Int>, Double) -> (Int, (Int, Double) -> Unit) -> Unit
): List<Int> {
    var current = kept
    var r = reach
    val tail = ArrayDeque<List<Int>>()
    while (current.size >= 3) {
        r *= grow
        val order = eliminate(current.size, current.size / 2, r, neighboursOf(current, r)).map { current[it] }
        tail.addFirst(order.drop(current.size / 2))
        current = order.take(current.size / 2)
    }
    return current + tail.flatten()
}

/**
 * The neighbours of [points] within [reach], by a grid of cells at least that wide, at most 1000 cells along the
 * longest side of the bounds of the points, such that the index of a cell fits an Int
 */
private class Neighbours3D(private val points: List<Vector3>, private val reach: Double) {
    private val origin: Vector3
    private val size: Double
    private val nx: Int
    private val ny: Int
    private val nz: Int
    private val cells = HashMap<Int, MutableList<Int>>()

    init {
        var lo = Vector3(Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY)
        var hi = Vector3(Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY)
        for (p in points) {
            lo = Vector3(min(lo.x, p.x), min(lo.y, p.y), min(lo.z, p.z))
            hi = Vector3(max(hi.x, p.x), max(hi.y, p.y), max(hi.z, p.z))
        }
        origin = lo
        val extent = hi - lo
        size = max(reach, max(extent.x, max(extent.y, extent.z)) / 1000.0)
        nx = ceil(extent.x / size).toInt() + 1
        ny = ceil(extent.y / size).toInt() + 1
        nz = ceil(extent.z / size).toInt() + 1
        for ((i, p) in points.withIndex()) {
            cells.getOrPut(key(cell(p.x - origin.x), cell(p.y - origin.y), cell(p.z - origin.z))) { mutableListOf() } += i
        }
    }

    private fun cell(v: Double) = floor(v / size).toInt()
    private fun key(x: Int, y: Int, z: Int) = x + nx * (y + ny * z)

    fun near(i: Int, visit: (Int, Double) -> Unit) {
        val p = points[i]
        val x = cell(p.x - origin.x)
        val y = cell(p.y - origin.y)
        val z = cell(p.z - origin.z)
        for (c in max(z - 1, 0)..min(z + 1, nz - 1)) {
            for (b in max(y - 1, 0)..min(y + 1, ny - 1)) {
                for (a in max(x - 1, 0)..min(x + 1, nx - 1)) {
                    val inCell = cells[key(a, b, c)] ?: continue
                    for (j in inCell) {
                        val d = (points[j] - p).length
                        if (d < reach) visit(j, d)
                    }
                }
            }
        }
    }
}
