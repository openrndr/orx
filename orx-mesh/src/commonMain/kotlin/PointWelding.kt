package org.openrndr.extra.mesh

import org.openrndr.math.Vector3
import kotlin.math.floor
import kotlin.math.max

/** a grid of cells of [size] in which points are found by where they are */
internal class PointGrid(val size: Double) {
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

/**
 * The points of [points] within [distance] of each other, also through others, as one: for each point the number of
 * its group, the groups numbered in the order of their first points, and how many groups there are. With a distance
 * of 0 only points at the same place are one, 0.0 and -0.0 the same
 */
fun weldGroups(points: List<Vector3>, distance: Double): Pair<IntArray, Int> {
    if (distance <= 0.0) {
        val first = HashMap<Vector3, Int>()
        // adding 0.0 makes -0.0 0.0
        val group = IntArray(points.size) { first.getOrPut(points[it].let { p -> Vector3(p.x + 0.0, p.y + 0.0, p.z + 0.0) }) { first.size } }
        return group to first.size
    }
    val parent = IntArray(points.size) { it }
    val grid = PointGrid(distance)
    val reach = Vector3(distance, distance, distance)
    val d2 = distance * distance
    for (i in points.indices) {
        grid.near(points[i] - reach, points[i] + reach) { j ->
            if (points[i].squaredDistanceTo(points[j]) <= d2) {
                val a = root(parent, i); val b = root(parent, j)
                if (a != b) parent[max(a, b)] = minOf(a, b)
            }
        }
        grid.add(i, points[i])
    }
    val group = IntArray(points.size) { -1 }
    var groups = 0
    val ofRoot = IntArray(points.size) { -1 }
    for (i in points.indices) {
        val r = root(parent, i)
        if (ofRoot[r] < 0) ofRoot[r] = groups++
        group[i] = ofRoot[r]
    }
    return group to groups
}
