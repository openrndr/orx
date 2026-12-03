package org.openrndr.extra.bvh

import org.openrndr.extra.mesh.IIndexedPolygon
import org.openrndr.extra.mesh.IMeshData
import org.openrndr.math.Vector3
import org.openrndr.shape.Box
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * A hit of a ray on a triangle of a [MeshBVH]
 * @property distance the distance along the ray, in units of the length of its direction
 * @property triangle the index of the triangle in [MeshBVH.triangles]
 * @property barycentric the barycentric coordinates of the hit in the triangle
 * @property position where the ray hits the triangle
 * @property faceNormal the normal of the triangle, by its winding
 * @property normal the normal of the mesh interpolated at the hit, null when the mesh has no normals
 */
data class MeshRayHit(
    val distance: Double,
    val triangle: Int,
    val barycentric: Vector3,
    val position: Vector3,
    val faceNormal: Vector3,
    val normal: Vector3?
)

/**
 * The point of a [MeshBVH] closest to a point
 * @property distance the distance to the point
 * @property triangle the index of the triangle in [MeshBVH.triangles]
 * @property barycentric the barycentric coordinates of the closest point in the triangle
 * @property position the closest point
 */
data class MeshClosestPoint(
    val distance: Double,
    val triangle: Int,
    val barycentric: Vector3,
    val position: Vector3
)

/**
 * A bounding volume hierarchy of the triangles of a mesh, for ray casting, closest points and inside tests.
 * The mesh is triangulated; barycentric coordinates follow the order of the positions of each triangle.
 *
 * @param mesh The mesh.
 */
class MeshBVH(val mesh: IMeshData) {
    private val triangulated = mesh.triangulate()

    /** the triangles of the mesh, which the indices of hits refer to */
    val triangles: List<IIndexedPolygon> = triangulated.polygons

    private val a = Array(triangles.size) { triangulated.vertexData.positions[triangles[it].positions[0]] }
    private val b = Array(triangles.size) { triangulated.vertexData.positions[triangles[it].positions[1]] }
    private val c = Array(triangles.size) { triangulated.vertexData.positions[triangles[it].positions[2]] }

    /** the tree of the bounding boxes of the triangles, null when the mesh has none */
    val root: BVHNode3D? = if (triangles.isEmpty()) null else BVHNode3D.build(triangles.indices.toList()) { i ->
        val lo = Vector3(min(min(a[i].x, b[i].x), c[i].x), min(min(a[i].y, b[i].y), c[i].y), min(min(a[i].z, b[i].z), c[i].z))
        val hi = Vector3(max(max(a[i].x, b[i].x), c[i].x), max(max(a[i].y, b[i].y), c[i].y), max(max(a[i].z, b[i].z), c[i].z))
        Box(lo, hi.x - lo.x, hi.y - lo.y, hi.z - lo.z)
    }

    /** the bounding box of the mesh */
    val bounds: Box get() = root?.bounds ?: Box.EMPTY

    /**
     * The first triangle hit by [ray], from either side.
     *
     * @param ray The ray.
     * @param maxDistance The largest distance along the ray to consider.
     * @return The hit, null when the ray misses the mesh within [maxDistance].
     */
    fun intersect(ray: Ray3D, maxDistance: Double = Double.POSITIVE_INFINITY): MeshRayHit? {
        val hit = root?.intersect(ray, maxDistance) { rayTriangle(ray, it)?.x } ?: return null
        return rayHit(ray, hit.index)
    }

    /**
     * All triangles hit by [ray], from either side, nearest first.
     *
     * @param ray The ray.
     * @param maxDistance The largest distance along the ray to consider.
     */
    fun intersectAll(ray: Ray3D, maxDistance: Double = Double.POSITIVE_INFINITY): List<MeshRayHit> =
        root?.intersectAll(ray, maxDistance) { rayTriangle(ray, it)?.x }?.mapNotNull { rayHit(ray, it.index) }
            ?: emptyList()

    /**
     * The point of the mesh closest to [point].
     *
     * @param point The point.
     * @param maxDistance The largest distance to consider.
     * @return The closest point, null when the mesh is empty or farther than [maxDistance].
     */
    fun closestPoint(point: Vector3, maxDistance: Double = Double.POSITIVE_INFINITY): MeshClosestPoint? {
        val nearest = root?.nearest(point, maxDistance) {
            closestOnTriangle(point, a[it], b[it], c[it]).let { w -> point.distanceTo(at(it, w)) }
        } ?: return null
        val w = closestOnTriangle(point, a[nearest.index], b[nearest.index], c[nearest.index])
        return MeshClosestPoint(nearest.distance, nearest.index, w, at(nearest.index, w))
    }

    /**
     * True when [point] is inside the mesh, which should be closed. Counts the crossings of the mesh along three
     * rays in different directions, an odd count meaning inside, and takes the majority, such that a ray that grazes
     * an edge or a vertex does not decide on its own.
     *
     * @param point The point.
     */
    fun contains(point: Vector3): Boolean {
        val root = root ?: return false
        if (!root.bounds.containsClosed(point)) return false
        val inside = insideDirections.count { direction ->
            val ray = Ray3D(point, direction)
            val distances = root.intersectAll(ray) { rayTriangle(ray, it)?.x }.map { it.distance }
            // a crossing on an edge is a hit on the two triangles that share it
            var crossings = 0
            var last = Double.NEGATIVE_INFINITY
            for (t in distances) {
                if (t - last > 1E-9 * max(1.0, abs(t))) crossings++
                last = t
            }
            crossings % 2 == 1
        }
        return inside >= 2
    }

    private fun at(triangle: Int, w: Vector3): Vector3 = a[triangle] * w.x + b[triangle] * w.y + c[triangle] * w.z

    private fun rayHit(ray: Ray3D, triangle: Int): MeshRayHit? {
        val (t, u, v) = rayTriangle(ray, triangle) ?: return null
        val w = Vector3(1.0 - u - v, u, v)
        val faceNormal = (b[triangle] - a[triangle]).cross(c[triangle] - a[triangle]).normalized
        val polygon = triangles[triangle]
        val normals = triangulated.vertexData.normals
        val normal = if (polygon.normals.size == 3 && normals.isNotEmpty()) {
            (normals[polygon.normals[0]] * w.x + normals[polygon.normals[1]] * w.y + normals[polygon.normals[2]] * w.z).normalized
        } else null
        return MeshRayHit(t, triangle, w, ray.at(t), faceNormal, normal)
    }

    /** Möller–Trumbore: (t, u, v) of the hit of [ray] on [triangle] from either side, null when it misses */
    private fun rayTriangle(ray: Ray3D, triangle: Int): Vector3? {
        val e1 = b[triangle] - a[triangle]
        val e2 = c[triangle] - a[triangle]
        val p = ray.direction.cross(e2)
        val det = e1.dot(p)
        if (abs(det) < 1E-14 * e1.length * e2.length * ray.direction.length) return null
        val inverse = 1.0 / det
        val s = ray.origin - a[triangle]
        val u = s.dot(p) * inverse
        if (u < 0.0 || u > 1.0) return null
        val q = s.cross(e1)
        val v = ray.direction.dot(q) * inverse
        if (v < 0.0 || u + v > 1.0) return null
        val t = e2.dot(q) * inverse
        return if (t >= 0.0) Vector3(t, u, v) else null
    }

    private companion object {
        val insideDirections = listOf(
            Vector3(0.5773, 0.5774, 0.5772),
            Vector3(-0.7071, 0.0012, 0.7071),
            Vector3(0.0021, -0.8944, -0.4472)
        )
    }
}

/** A [MeshBVH] of the mesh, for ray casting, closest points and inside tests */
fun IMeshData.bvh(): MeshBVH = MeshBVH(this)

/**
 * The barycentric coordinates of the point of the triangle [a], [b], [c] closest to [p], after Ericson, Real-Time
 * Collision Detection, 5.1.5
 */
internal fun closestOnTriangle(p: Vector3, a: Vector3, b: Vector3, c: Vector3): Vector3 {
    val ab = b - a
    val ac = c - a
    val ap = p - a
    val d1 = ab.dot(ap)
    val d2 = ac.dot(ap)
    if (d1 <= 0.0 && d2 <= 0.0) return Vector3(1.0, 0.0, 0.0)

    val bp = p - b
    val d3 = ab.dot(bp)
    val d4 = ac.dot(bp)
    if (d3 >= 0.0 && d4 <= d3) return Vector3(0.0, 1.0, 0.0)

    val vc = d1 * d4 - d3 * d2
    if (vc <= 0.0 && d1 >= 0.0 && d3 <= 0.0) {
        val v = d1 / (d1 - d3)
        return Vector3(1.0 - v, v, 0.0)
    }

    val cp = p - c
    val d5 = ab.dot(cp)
    val d6 = ac.dot(cp)
    if (d6 >= 0.0 && d5 <= d6) return Vector3(0.0, 0.0, 1.0)

    val vb = d5 * d2 - d1 * d6
    if (vb <= 0.0 && d2 >= 0.0 && d6 <= 0.0) {
        val w = d2 / (d2 - d6)
        return Vector3(1.0 - w, 0.0, w)
    }

    val va = d3 * d6 - d5 * d4
    if (va <= 0.0 && (d4 - d3) >= 0.0 && (d5 - d6) >= 0.0) {
        val w = (d4 - d3) / ((d4 - d3) + (d5 - d6))
        return Vector3(0.0, 1.0 - w, w)
    }

    val denominator = 1.0 / (va + vb + vc)
    val v = vb * denominator
    val w = vc * denominator
    return Vector3(1.0 - v - w, v, w)
}
