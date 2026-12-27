package org.openrndr.extra.mesh.halfedge

import org.openrndr.math.Vector3

/**
 * The triangles of a [HalfEdgeMesh] sorted into a tree of boxes, each box around those of the two within it, for
 * asking much of it: where lines meet it, what of it is nearest to a place, whether a place is inside it. A question
 * looks only into the boxes it can have an answer in, so that it takes about as long as the tree is deep and not as
 * long as the mesh is large. It is of the mesh as it was when this was made: made anew after the mesh is changed
 */
class SurfaceIndex(mesh: HalfEdgeMesh) {
    // the corners of each triangle, nine doubles, and the face it is of
    private val corners: DoubleArray
    private val faceOf: IntArray
    // and the three vertices it is of
    private val vertexOf: IntArray
    // the boxes: the least and most of each, their two halves or, for a leaf, the first of its triangles and how many
    private var least = DoubleArray(0)
    private var most = DoubleArray(0)
    private var first = IntArray(0)
    private var count = IntArray(0)
    private var second = IntArray(0)
    private var boxes = 0
    private val order: Array<Int>

    /** how many triangles it has */
    val triangles: Int

    init {
        val c = ArrayList<Double>(); val f = ArrayList<Int>(); val of = ArrayList<Int>()
        for (face in mesh.faceList) mesh.ears(face) { x, y, z ->
            for (h in intArrayOf(x, y, z)) { val p = mesh.position(mesh.origin[h]); c += p.x; c += p.y; c += p.z; of += mesh.origin[h] }
            f += face
        }
        corners = c.toDoubleArray(); faceOf = f.toIntArray(); vertexOf = of.toIntArray(); triangles = faceOf.size
        order = Array(triangles) { it }
        val room = (2 * triangles).coerceAtLeast(1)
        least = DoubleArray(room * 3); most = DoubleArray(room * 3); first = IntArray(room); count = IntArray(room); second = IntArray(room)
        if (triangles > 0) build(0, triangles)
    }

    private fun middle(t: Int, axis: Int) = (corners[t * 9 + axis] + corners[t * 9 + 3 + axis] + corners[t * 9 + 6 + axis]) / 3.0

    // the box of the triangles from..to of the order, and those within it; gives its number
    private fun build(from: Int, to: Int): Int {
        val box = boxes++
        for (axis in 0 until 3) { least[box * 3 + axis] = Double.MAX_VALUE; most[box * 3 + axis] = -Double.MAX_VALUE }
        val low = DoubleArray(3) { Double.MAX_VALUE }; val high = DoubleArray(3) { -Double.MAX_VALUE }
        for (i in from until to) {
            val t = order[i]
            for (k in 0 until 9) { val axis = k % 3; val x = corners[t * 9 + k]; if (x < least[box * 3 + axis]) least[box * 3 + axis] = x; if (x > most[box * 3 + axis]) most[box * 3 + axis] = x }
            for (axis in 0 until 3) { val m = middle(t, axis); if (m < low[axis]) low[axis] = m; if (m > high[axis]) high[axis] = m }
        }
        if (to - from <= 4) { first[box] = from; count[box] = to - from; return box }
        // in two halves along the way their middles are spread furthest
        val axis = (0 until 3).maxBy { high[it] - low[it] }
        order.copyOfRange(from, to).sortedBy { middle(it, axis) }.forEachIndexed { i, t -> order[from + i] = t }
        val half = (from + to) / 2
        count[box] = 0
        build(from, half)
        second[box] = build(half, to)
        return box
    }

    private fun corner(t: Int, k: Int) = Vector3(corners[t * 9 + k * 3], corners[t * 9 + k * 3 + 1], corners[t * 9 + k * 3 + 2])

    // how far along the line from [from] along [way] it enters the box, or endless where it misses it or enters it past [limit]
    private fun enters(box: Int, from: DoubleArray, inverse: DoubleArray, limit: Double): Double {
        var near = 0.0; var far = limit
        for (axis in 0 until 3) {
            // a line that goes nowhere this way is between the two sides of the box all along, or never
            if (inverse[axis].isInfinite()) { if (from[axis] < least[box * 3 + axis] || from[axis] > most[box * 3 + axis]) return Double.POSITIVE_INFINITY; continue }
            val a = (least[box * 3 + axis] - from[axis]) * inverse[axis]; val b = (most[box * 3 + axis] - from[axis]) * inverse[axis]
            val lo = if (a < b) a else b; val hi = if (a < b) b else a
            if (lo > near) near = lo
            if (hi < far) far = hi
        }
        return if (near <= far) near else Double.POSITIVE_INFINITY
    }

    // how far along the line triangle t is met, or endless
    private fun meets(t: Int, from: Vector3, way: Vector3): Double {
        val a = corner(t, 0); val e1 = corner(t, 1) - a; val e2 = corner(t, 2) - a
        val p = way.cross(e2); val det = e1.dot(p)
        if (kotlin.math.abs(det) < 1e-14) return Double.POSITIVE_INFINITY
        val s = from - a; val u = s.dot(p) / det
        val q = s.cross(e1); val v = way.dot(q) / det
        val far = e2.dot(q) / det
        return if (u >= 0.0 && v >= 0.0 && u + v <= 1.0 && far > 0.0) far else Double.POSITIVE_INFINITY
    }

    // every triangle the line may meet nearer than what [limit] gives, nearest boxes first
    private inline fun along(from: Vector3, way: Vector3, limit: () -> Double, met: (Int) -> Unit) {
        if (triangles == 0) return
        val origin = doubleArrayOf(from.x, from.y, from.z); val inverse = doubleArrayOf(1.0 / way.x, 1.0 / way.y, 1.0 / way.z)
        val stack = IntArray(64); var top = 0
        stack[top++] = 0
        while (top > 0) {
            val box = stack[--top]
            if (enters(box, origin, inverse, limit()) == Double.POSITIVE_INFINITY) continue
            if (count[box] > 0) { for (i in first[box] until first[box] + count[box]) met(order[i]); continue }
            val a = box + 1; val b = second[box]
            // the nearer of the two looked into first
            if (enters(a, origin, inverse, limit()) <= enters(b, origin, inverse, limit())) { stack[top++] = b; stack[top++] = a } else { stack[top++] = a; stack[top++] = b }
        }
    }

    /** where the line from [from] along [way] first meets the mesh: the face and how far along the line, in lengths of way, or null where it meets none */
    fun raycast(from: Vector3, way: Vector3): Pair<Int, Double>? {
        var best = Double.POSITIVE_INFINITY; var of = -1
        along(from, way, { best }) { t -> val far = meets(t, from, way); if (far < best) { best = far; of = faceOf[t] } }
        return if (of < 0) null else of to best
    }

    /** whether a place is inside the mesh, a closed surface: a line from it goes out through it an odd number of times */
    fun contains(place: Vector3): Boolean {
        var times = 0
        along(place, INSIDE_WAY, { Double.POSITIVE_INFINITY }) { t -> if (meets(t, place, INSIDE_WAY) < Double.POSITIVE_INFINITY) times++ }
        return times % 2 == 1
    }

    /** the place on the mesh nearest to [place], and the face it is on */
    fun nearest(place: Vector3): Pair<Vector3, Int> {
        var best = Vector3.ZERO; var of = -1; var leastSquare = Double.MAX_VALUE
        if (triangles == 0) return best to of
        // how far a place is from a box, squared
        fun away(box: Int): Double {
            var d = 0.0
            val p = doubleArrayOf(place.x, place.y, place.z)
            for (axis in 0 until 3) { val x = p[axis]; val lo = least[box * 3 + axis]; val hi = most[box * 3 + axis]; val off = if (x < lo) lo - x else if (x > hi) x - hi else 0.0; d += off * off }
            return d
        }
        val stack = IntArray(64); var top = 0
        stack[top++] = 0
        while (top > 0) {
            val box = stack[--top]
            if (away(box) >= leastSquare) continue
            if (count[box] > 0) {
                for (i in first[box] until first[box] + count[box]) {
                    val t = order[i]
                    val q = nearestOnTriangle(place, corner(t, 0), corner(t, 1), corner(t, 2))
                    val d = (q - place).squaredLength
                    if (d < leastSquare) { leastSquare = d; best = q; of = faceOf[t] }
                }
                continue
            }
            val a = box + 1; val b = second[box]
            if (away(a) <= away(b)) { stack[top++] = b; stack[top++] = a } else { stack[top++] = a; stack[top++] = b }
        }
        return best to of
    }

    // whether the stretch from p to q goes through triangle t, not at its rim nor at its own ends
    private fun through(p: Vector3, q: Vector3, t: Int): Boolean {
        val a = corner(t, 0); val e1 = corner(t, 1) - a; val e2 = corner(t, 2) - a
        val way = q - p
        val x = way.cross(e2); val det = e1.dot(x)
        if (kotlin.math.abs(det) < 1e-14) return false
        val s = p - a; val u = s.dot(x) / det
        val y = s.cross(e1); val v = way.dot(y) / det
        val far = e2.dot(y) / det
        val e = 1e-9
        return u > e && v > e && u + v < 1.0 - e && far > e && far < 1.0 - e
    }

    /**
     * where the mesh goes through itself: the pairs of faces of which an edge of a triangle of the one goes through a
     * triangle of the other. Faces next to each other along an edge are not asked; nor is it found where two lie
     * in one plane over each other, or where an edge of the one only meets an edge of the other
     */
    fun selfIntersections(): List<Pair<Int, Int>> {
        val found = LinkedHashSet<Pair<Int, Int>>()
        val stack = IntArray(64)
        for (t in 0 until triangles) {
            val lo = DoubleArray(3) { axis -> minOf(corners[t * 9 + axis], corners[t * 9 + 3 + axis], corners[t * 9 + 6 + axis]) }
            val hi = DoubleArray(3) { axis -> maxOf(corners[t * 9 + axis], corners[t * 9 + 3 + axis], corners[t * 9 + 6 + axis]) }
            var top = 0
            stack[top++] = 0
            while (top > 0) {
                val box = stack[--top]
                if ((0 until 3).any { least[box * 3 + it] > hi[it] || most[box * 3 + it] < lo[it] }) continue
                if (count[box] == 0) { stack[top++] = box + 1; stack[top++] = second[box]; continue }
                for (i in first[box] until first[box] + count[box]) {
                    val s = order[i]
                    if (s <= t || faceOf[s] == faceOf[t]) continue
                    val same = (0 until 3).count { a -> (0 until 3).any { b -> vertexOf[t * 3 + a] == vertexOf[s * 3 + b] } }
                    if (same >= 2) continue
                    // the edges of each that do not end at a vertex of the other
                    fun crosses(x: Int, y: Int) = (0 until 3).any { k ->
                        val a = vertexOf[x * 3 + k]; val b = vertexOf[x * 3 + (k + 1) % 3]
                        (0 until 3).none { vertexOf[y * 3 + it] == a || vertexOf[y * 3 + it] == b } && through(corner(x, k), corner(x, (k + 1) % 3), y)
                    }
                    if (crosses(t, s) || crosses(s, t)) found += minOf(faceOf[t], faceOf[s]) to maxOf(faceOf[t], faceOf[s])
                }
            }
        }
        return found.toList()
    }

    private companion object {
        // a way no edge of a mesh that is made by hand is likely to lie along
        val INSIDE_WAY = Vector3(0.5773, 0.2113, 0.7887).normalized
    }
}

/** this sorted for asking much of it, see [SurfaceIndex]; of it as it is now */
fun HalfEdgeMesh.index() = SurfaceIndex(this)

/** where this goes through itself: the pairs of faces that do, see [SurfaceIndex.selfIntersections]; none where it is sound */
fun HalfEdgeMesh.selfIntersections(): List<Pair<Int, Int>> = index().selfIntersections()
