package org.openrndr.extra.bvh

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import org.openrndr.math.Vector3
import org.openrndr.shape.Box
import org.openrndr.shape.bounds
import kotlin.math.max
import kotlin.math.min

/**
 * A ray in 3D, from [origin] along [direction], of which the points are `origin + direction * t` for `t >= 0`.
 * The direction does not need to be normalized; distances along the ray are in units of its length.
 */
data class Ray3D(val origin: Vector3, val direction: Vector3) {
    /** the point at [t] along the ray */
    fun at(t: Double): Vector3 = origin + direction * t
}

/**
 * A hit of a ray on an object in a [BVHNode3D]
 * @property index the index of the object
 * @property distance the distance along the ray, in units of the length of its direction
 */
data class BVHRayHit(val index: Int, val distance: Double)

/**
 * The object nearest to a point in a [BVHNode3D]
 * @property index the index of the object
 * @property distance the distance to the object, as the caller measured it
 */
data class BVHNearest(val index: Int, val distance: Double)

class BVHNode3D(
    var bounds: Box = Box.EMPTY,
    var left: BVHNode3D? = null,
    var right: BVHNode3D? = null,
    var index: Int = -1
) {

    /**
     * Updates the bounding volumes of the nodes by recalculating the bounds based on the provided objects.
     *
     * @param objects The list of objects used to update the bounding volumes of the tree.
     * @param mapper A function that maps an object of type T to its corresponding bounding box.
     * @return The updated bounding box for the current node.
     */
    fun <T> refit(objects: List<T>, mapper: (T) -> Box): Box {
        if (index != -1) {
            bounds = mapper(objects[index])
        } else {
            val leftBounds = left?.refit(objects, mapper) ?: error("no left bounds")
            val rightBounds = right?.refit(objects, mapper) ?: error("no right bounds")
            bounds = listOf(leftBounds, rightBounds).bounds
        }
        return bounds
    }

    /**
     * Queries the tree for all objects of which the bounding box contains the specified point, boundaries included.
     *
     * @param point The point to query within the tree.
     * @param result A mutable list to store the indices of objects containing the point.
     * @return A list containing the indices of objects that contain the given point.
     */
    fun queryPoint(point: Vector3, result: MutableList<Int> = mutableListOf()): MutableList<Int> {
        if (!bounds.containsClosed(point)) return result
        if (index != -1) {
            result.add(index)
            return result
        }
        left?.queryPoint(point, result)
        right?.queryPoint(point, result)
        return result
    }

    /**
     * Queries the tree for all objects of which the bounding box overlaps the given box, touching included.
     *
     * @param box The box used to query intersecting objects.
     * @param result A mutable list that will hold the indices of intersecting objects.
     * @return A list containing the indices of intersecting objects.
     */
    fun queryBox(box: Box, result: MutableList<Int> = mutableListOf()): MutableList<Int> {
        if (!bounds.overlaps(box)) return result
        if (index != -1) {
            result.add(index)
            return result
        }
        left?.queryBox(box, result)
        right?.queryBox(box, result)
        return result
    }

    /**
     * Finds the first object hit by [ray], visiting the boxes front to back and skipping those beyond the best hit.
     *
     * @param ray The ray.
     * @param maxDistance The largest distance along the ray to consider.
     * @param hit The test of an object: the distance along the ray at which it is hit, null when it is not.
     * @return The nearest hit, null when there is none within [maxDistance].
     */
    fun intersect(ray: Ray3D, maxDistance: Double = Double.POSITIVE_INFINITY, hit: (Int) -> Double?): BVHRayHit? {
        val inverse = Vector3(1.0 / ray.direction.x, 1.0 / ray.direction.y, 1.0 / ray.direction.z)
        var best: BVHRayHit? = null
        var limit = maxDistance

        fun visit(node: BVHNode3D, entry: Double) {
            if (entry > limit) return
            if (node.index != -1) {
                val t = hit(node.index)
                if (t != null && t >= 0.0 && t <= limit) {
                    best = BVHRayHit(node.index, t)
                    limit = t
                }
                return
            }
            val left = node.left!!
            val right = node.right!!
            val tl = left.bounds.rayEntry(ray, inverse, limit)
            val tr = right.bounds.rayEntry(ray, inverse, limit)
            if (tl <= tr) {
                if (tl.isFinite()) visit(left, tl)
                if (tr.isFinite()) visit(right, tr)
            } else {
                if (tr.isFinite()) visit(right, tr)
                if (tl.isFinite()) visit(left, tl)
            }
        }

        val entry = bounds.rayEntry(ray, inverse, limit)
        if (entry.isFinite()) visit(this, entry)
        return best
    }

    /**
     * Finds all objects hit by [ray], sorted by distance along the ray.
     *
     * @param ray The ray.
     * @param maxDistance The largest distance along the ray to consider.
     * @param hit The test of an object: the distance along the ray at which it is hit, null when it is not.
     * @return The hits, nearest first.
     */
    fun intersectAll(
        ray: Ray3D,
        maxDistance: Double = Double.POSITIVE_INFINITY,
        hit: (Int) -> Double?
    ): List<BVHRayHit> {
        val inverse = Vector3(1.0 / ray.direction.x, 1.0 / ray.direction.y, 1.0 / ray.direction.z)
        val result = mutableListOf<BVHRayHit>()

        fun visit(node: BVHNode3D) {
            if (!node.bounds.rayEntry(ray, inverse, maxDistance).isFinite()) return
            if (node.index != -1) {
                val t = hit(node.index)
                if (t != null && t >= 0.0 && t <= maxDistance) result.add(BVHRayHit(node.index, t))
                return
            }
            visit(node.left!!)
            visit(node.right!!)
        }
        visit(this)
        result.sortBy { it.distance }
        return result
    }

    /**
     * Finds the object nearest to [point], visiting nearer boxes first and skipping those farther than the best one.
     *
     * @param point The point.
     * @param maxDistance The largest distance to consider.
     * @param distance The distance from the point to an object, never less than the distance to its bounding box.
     * @return The nearest object, null when there is none within [maxDistance].
     */
    fun nearest(
        point: Vector3,
        maxDistance: Double = Double.POSITIVE_INFINITY,
        distance: (Int) -> Double
    ): BVHNearest? {
        var best: BVHNearest? = null
        var limit = maxDistance

        fun visit(node: BVHNode3D, boxDistance: Double) {
            if (boxDistance > limit) return
            if (node.index != -1) {
                val d = distance(node.index)
                if (d <= limit) {
                    best = BVHNearest(node.index, d)
                    limit = d
                }
                return
            }
            val left = node.left!!
            val right = node.right!!
            val dl = left.bounds.distanceTo(point)
            val dr = right.bounds.distanceTo(point)
            if (dl <= dr) {
                visit(left, dl)
                visit(right, dr)
            } else {
                visit(right, dr)
                visit(left, dl)
            }
        }
        visit(this, bounds.distanceTo(point))
        return best
    }

    companion object {

        /**
         * Builds a tree of [objects], in parallel for large numbers of objects.
         *
         * @param objects The objects.
         * @param indices The indices of the objects to put in the tree, all of them by default.
         * @param mapper A function that maps an object to its bounding box.
         */
        suspend fun <T> fromObjects(
            objects: List<T>,
            indices: IntArray = IntArray(objects.size) { it },
            mapper: (T) -> Box
        ): BVHNode3D {
            val node = BVHNode3D()
            val (leftIndices, rightIndices) = split(node, objects, indices, mapper) ?: return node
            if (indices.size > 1000) {
                coroutineScope {
                    val right = async { node.right = fromObjects(objects, rightIndices, mapper) }
                    val left = async { node.left = fromObjects(objects, leftIndices, mapper) }
                    awaitAll(left, right)
                }
            } else {
                node.left = build(objects, leftIndices, mapper)
                node.right = build(objects, rightIndices, mapper)
            }
            return node
        }

        /**
         * Builds a tree of [objects] on the calling thread, without coroutines.
         *
         * @param objects The objects.
         * @param indices The indices of the objects to put in the tree, all of them by default.
         * @param mapper A function that maps an object to its bounding box.
         */
        fun <T> build(
            objects: List<T>,
            indices: IntArray = IntArray(objects.size) { it },
            mapper: (T) -> Box
        ): BVHNode3D {
            val node = BVHNode3D()
            val (leftIndices, rightIndices) = split(node, objects, indices, mapper) ?: return node
            node.left = build(objects, leftIndices, mapper)
            node.right = build(objects, rightIndices, mapper)
            return node
        }

        /**
         * Sets the bounds of [node] and splits [indices] at the median along the longest axis,
         * null when the node is a leaf
         */
        private fun <T> split(
            node: BVHNode3D,
            objects: List<T>,
            indices: IntArray,
            mapper: (T) -> Box
        ): Pair<IntArray, IntArray>? {
            require(indices.isNotEmpty()) { "no objects" }
            if (indices.size == 1) {
                node.index = indices[0]
                node.bounds = mapper(objects[indices[0]])
                return null
            }
            val bounds = indices.map { mapper(objects[it]) }.bounds
            node.bounds = bounds

            val axis = when {
                bounds.width >= bounds.height && bounds.width >= bounds.depth -> 0
                bounds.height >= bounds.depth -> 1
                else -> 2
            }
            fun center(i: Int) = mapper(objects[i]).center[axis]

            val splitIndex = selectNthIndex(indices, indices.size / 2) { center(it) }
            val splitValue = center(indices[splitIndex])
            val leftIndices = IntArray(indices.size)
            val rightIndices = IntArray(indices.size)
            var leftCount = 0
            var rightCount = 0
            for (i in indices) {
                if (center(i) < splitValue) {
                    leftIndices[leftCount++] = i
                } else {
                    rightIndices[rightCount++] = i
                }
            }
            // all centers on one side, the same along the axis: split in half
            if (leftCount == 0 || rightCount == 0) {
                val half = indices.size / 2
                return indices.copyOfRange(0, half) to indices.copyOfRange(half, indices.size)
            }
            return leftIndices.copyOfRange(0, leftCount) to rightIndices.copyOfRange(0, rightCount)
        }
    }
}

/**
 * Finds and collects pairs of intersecting leaf-nodes between two bipartite sets
 *
 * @param a The first BVHNode3D tree to check for intersections.
 * @param b The second BVHNode3D tree to check for intersections.
 * @param result A mutable list where intersecting pairs of indices will be added. Defaults to an empty mutable list.
 * @return A list of pairs of indices representing intersecting bounding volumes.
 */
fun findIntersectingPairs(
    a: BVHNode3D,
    b: BVHNode3D,
    result: MutableList<Pair<Int, Int>> = mutableListOf()
): List<Pair<Int, Int>> {
    if (!a.bounds.overlaps(b.bounds)) {
        return result
    }
    val aLeaf = a.index != -1
    val bLeaf = b.index != -1

    if (aLeaf && bLeaf) {
        result.add(a.index to b.index)
    } else if (aLeaf) {
        findIntersectingPairs(a, b.left!!, result)
        findIntersectingPairs(a, b.right!!, result)
    } else if (bLeaf) {
        findIntersectingPairs(a.left!!, b, result)
        findIntersectingPairs(a.right!!, b, result)
    } else {
        findIntersectingPairs(a.left!!, b.left!!, result)
        findIntersectingPairs(a.left!!, b.right!!, result)
        findIntersectingPairs(a.right!!, b.left!!, result)
        findIntersectingPairs(a.right!!, b.right!!, result)
    }
    return result
}

/**
 * Finds all intersecting pairs of leaf nodes in a 3D Bounding Volume Hierarchy (BVH), each pair once.
 *
 * @param root The root node of the 3D BVH tree to process.
 * @return A list of pairs of integers representing the indices of intersecting leaf nodes in the BVH.
 */
fun findIntersectingPairs(root: BVHNode3D): List<Pair<Int, Int>> {
    val pairs = mutableListOf<Pair<Int, Int>>()

    fun selfPair(node: BVHNode3D) {
        if (node.index != -1) {
            return
        }
        selfPair(node.left!!)
        selfPair(node.right!!)
        findIntersectingPairs(node.left!!, node.right!!, pairs)
    }
    selfPair(root)
    return pairs
}

/** true when the box contains [point], its boundary included */
internal fun Box.containsClosed(point: Vector3): Boolean =
    point.x >= corner.x && point.x <= corner.x + width &&
            point.y >= corner.y && point.y <= corner.y + height &&
            point.z >= corner.z && point.z <= corner.z + depth

/** true when the boxes overlap or touch */
internal fun Box.overlaps(other: Box): Boolean =
    corner.x <= other.corner.x + other.width && other.corner.x <= corner.x + width &&
            corner.y <= other.corner.y + other.height && other.corner.y <= corner.y + height &&
            corner.z <= other.corner.z + other.depth && other.corner.z <= corner.z + depth

/** the distance from [point] to the box, 0 inside */
internal fun Box.distanceTo(point: Vector3): Double {
    val dx = max(max(corner.x - point.x, 0.0), point.x - (corner.x + width))
    val dy = max(max(corner.y - point.y, 0.0), point.y - (corner.y + height))
    val dz = max(max(corner.z - point.z, 0.0), point.z - (corner.z + depth))
    return kotlin.math.sqrt(dx * dx + dy * dy + dz * dz)
}

/**
 * The distance along [ray] at which it enters the box, 0 when it starts inside, infinity when it misses the box or
 * enters it beyond [maxDistance]; the slab test, with [inverse] the reciprocals of the components of the direction
 */
internal fun Box.rayEntry(ray: Ray3D, inverse: Vector3, maxDistance: Double): Double {
    var near = 0.0
    var far = maxDistance
    for (axis in 0 until 3) {
        val origin = ray.origin[axis]
        val lo = corner[axis]
        val hi = lo + when (axis) {
            0 -> width
            1 -> height
            else -> depth
        }
        if (ray.direction[axis] == 0.0) {
            if (origin < lo || origin > hi) return Double.POSITIVE_INFINITY
        } else {
            val t0 = (lo - origin) * inverse[axis]
            val t1 = (hi - origin) * inverse[axis]
            near = max(near, min(t0, t1))
            far = min(far, max(t0, t1))
            if (near > far) return Double.POSITIVE_INFINITY
        }
    }
    return near
}
