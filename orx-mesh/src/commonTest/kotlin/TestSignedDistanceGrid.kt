import org.openrndr.extra.mesh.IMeshData
import org.openrndr.extra.mesh.csg.solidOf
import org.openrndr.extra.mesh.distance.DistanceGrid
import org.openrndr.extra.mesh.distance.signedDistanceGrid
import org.openrndr.extra.mesh.distance.triangleDistance
import org.openrndr.extra.mesh.transform
import org.openrndr.math.Vector3
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TestSignedDistanceGrid {
    @Test
    fun theDistanceGridByLayersIsThatWorkedOutPointByPoint() {
        val ball = sphere(0.3, 48, 24)
        val shaft = cube(1.0).transform(org.openrndr.math.transforms.buildTransform { scale(0.15, 4.0, 0.15) })
        for (mesh in listOf(ball, (solidOf(ball) - solidOf(shaft)).toMeshData(), cube(0.5, Vector3(0.1, -0.2, 0.3)))) {
            assertSameGrid(pointByPoint(mesh, 0.03, 0.09), signedDistanceGrid(mesh, 0.03, 0.09))
        }
    }
}

/** that [b] is [a], its grid and its values to within [tolerance] */
internal fun assertSameGrid(a: DistanceGrid, b: DistanceGrid, tolerance: Double = 1e-9) {
    assertEquals(a.min, b.min)
    assertEquals(Triple(a.nx, a.ny, a.nz), Triple(b.nx, b.ny, b.nz))
    val most = a.values.indices.maxOf { abs(a.values[it] - b.values[it]) }
    assertTrue(most <= tolerance, "values apart by as much as $most")
}

/**
 * the signed distance grid as it was worked out before it went by layers, a grid point and a [Vector3] at a time, to
 * hold it to
 */
internal fun pointByPoint(mesh: IMeshData, cell: Double, band: Double): DistanceGrid {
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
