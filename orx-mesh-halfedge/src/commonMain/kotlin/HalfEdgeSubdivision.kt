package org.openrndr.extra.mesh.halfedge

import org.openrndr.math.Vector2
import org.openrndr.math.Vector3

/*
 * Subdividing a [HalfEdgeMesh]
 */

/**
 * every face of n sides made n quads about its middle, and when [smooth] its vertices put where the surface of
 * Catmull and Clark has them, Recursively Generated B-Spline Surfaces on Arbitrary Topological Meshes, 1978: a
 * vertex in each face at its middle, one on each edge at the mean of its ends and the two faces' vertices, the
 * old ones towards the means of those about them; along the rim as the curve through it, a cubic B-spline. Without
 * smooth they stay, and the new are at the middles. The edges [sharp] are creases: the surface is not rounded
 * across them, they are smoothed along themselves as a rim is, and a vertex where three or more of them meet, or
 * one ends, stays; it gives the edges they are after, two for each, to hand to the next time. Texture coordinates
 * are not smoothed: the new ones are in the middle of those of their edge and of their face. By [splitEdge] of
 * every edge, then in each face a [splitFace] between two of the new vertices, a splitEdge of that for the middle,
 * and a splitFace to it from each of the others. A face with a hole has no middle to be about: such are made
 * triangles first
 */
fun HalfEdgeMesh.subdivide(smooth: Boolean = true, sharp: Collection<Int> = emptyList()): List<Int> {
    val hard = sharp.map { it and 1.inv() }.toHashSet()
    return subdivideBy(smooth) { if (it in hard) Double.POSITIVE_INFINITY else 0.0 }.keys.toList()
}

/**
 * [subdivide] with creases that are sharp as far as [sharpness] has it of an edge, by either of its half-edges, as
 * DeRose, Kass and Truong have them, Subdivision Surfaces in Character Animation, 1998: an edge of 1 or more is a
 * crease this time, as the sharp edges of subdivide are, and the two it becomes are creases one less sharp the next
 * time; an edge of less than 1 is between smooth and a crease by as much, and smooth after. So an edge of 3 is
 * sharp three times over and then rounded: the more, the tighter the fold. Along a crease the sharpness of the two
 * an edge becomes is drawn towards that of the edges it goes on into, three parts its own to one of the next, so that
 * a crease whose edges are less and less sharp along it fades evenly, not in steps. It gives the sharpness of the
 * edges they are after, to hand to the next time; those no longer sharp are not among them
 */
fun HalfEdgeMesh.subdivide(sharpness: Map<Int, Double>, smooth: Boolean = true): Map<Int, Double> {
    val given = HashMap<Int, Double>().also { m -> for ((h, v) in sharpness) if (v > 0.0) m[h and 1.inv()] = v }
    return subdivideBy(smooth) { given[it] ?: 0.0 }
}

// subdivide, each edge as sharp as [sharpnessOf] has it of its even half-edge, without end for one always sharp; gives
// the edges that are still sharp after and how sharp
private fun HalfEdgeMesh.subdivideBy(smooth: Boolean, sharpnessOf: (Int) -> Double): Map<Int, Double> {
    triangulate(faceList.filter { f -> faceEdges(f).any { isBridge(it) } })
    // a rim is a crease without end
    fun sharp(h: Int) = if (isBoundary(h)) Double.POSITIVE_INFINITY else sharpnessOf(h and 1.inv())
    val oldVertices = vertices
    val oldFaces = faceList
    val oldEdges = edgeList
    val middles = HashMap<Int, Vector3>().also { m -> for (f in oldFaces) m[f] = faceMiddle(f) }
    val cornersOf = oldFaces.associateWith { faceVertices(it) }
    val uvMiddles = oldFaces.associateWith { f -> faceEdges(f).let { hs -> hs.fold(Vector2.ZERO) { m, h -> m + texCoord(h) } / hs.size.toDouble() } }
    fun mid(h: Int) = (position(origin[h]) + position(target(h))) * 0.5
    val onEdges = oldEdges.map { h ->
        val s = sharp(h)
        if (!smooth || s >= 1.0) mid(h)
        else ((position(origin[h]) + position(target(h)) + middles.getValue(face[h]) + middles.getValue(face[twin(h)])) * 0.25).let { round -> if (s <= 0.0) round else round + (mid(h) - round) * s }
    }
    val onVertices = if (!smooth) emptyList() else vertexList.map { v ->
        val o = outgoing(v)
        val n = o.size.toDouble()
        val creases = o.filter { sharp(it) > 0.0 }
        // as sharp there as the creases that meet there are on average, no more than wholly
        val much = if (creases.isEmpty()) 0.0 else creases.sumOf { minOf(sharp(it), 1.0) } / creases.size
        fun round() = (o.fold(Vector3.ZERO) { m, h -> m + middles.getValue(face[h]) + mid(h) * 2.0 } / n + position(v) * (n - 3.0)) / n
        fun between(to: Vector3) = if (much >= 1.0) to else round().let { it + (to - it) * much }
        val rim = o.filter { isBoundary(it) }
        v to when {
            // on a rim: along the rim as the curve through it, and held where creases come to it, as much as they are sharp
            rim.size == 2 -> (position(v) * 0.75 + (position(target(rim[0])) + position(target(rim[1]))) * 0.125).let { along ->
                val coming = creases.filter { !isBoundary(it) }
                if (coming.isEmpty()) along else along + (position(v) - along) * (coming.sumOf { minOf(sharp(it), 1.0) } / coming.size)
            }
            rim.isNotEmpty() -> position(v)
            creases.size == 2 -> between(position(v) * 0.75 + (position(target(creases[0])) + position(target(creases[1]))) * 0.125)
            creases.isNotEmpty() -> between(position(v))
            else -> round()
        }
    }
    // how sharp the two an edge becomes are: one less, and along a crease drawn towards the edge it goes on into
    fun after(h: Int, at: Int): Double {
        val s = sharp(h)
        if (s == Double.POSITIVE_INFINITY) return s
        val others = outgoing(at).filter { (it and 1.inv()) != (h and 1.inv()) && sharp(it) > 0.0 }
        val on = if (others.size == 1 && sharp(others[0]) != Double.POSITIVE_INFINITY) sharp(others[0]) else s
        return (0.75 * s + 0.25 * on) - 1.0
    }
    val still = oldEdges.filter { !isBoundary(it) && sharp(it) > 0.0 }.associateWith { h -> after(h, origin[h]) to after(h, target(h)) }
    val kept = LinkedHashMap<Int, Double>()
    for ((i, h) in oldEdges.withIndex()) {
        position(splitEdge(h), onEdges[i])
        // the two it is now: the one that kept its number, at its far end, and the one before that in its face, at its near end
        still[h]?.let { (near, far) ->
            if (far > 0.0) kept[h] = far
            if (near > 0.0) kept[prev[h] and 1.inv()] = near
        }
    }
    for (f in oldFaces) {
        val fromNew = faceEdges(f).filter { origin[it] >= oldVertices }
        var spoke = splitFace(fromNew[0], fromNew[1])
        val middle = splitEdge(spoke)
        position(middle, middles.getValue(f))
        blendVertex(middle, cornersOf.getValue(f))
        for (j in 2 until fromNew.size) spoke = splitFace(spoke, fromNew[j])
        for (h in outgoing(middle)) texCoord(h, uvMiddles.getValue(f))
    }
    for ((v, p) in onVertices) position(v, p)
    return kept
}

/**
 * every triangle made four, across the middles of its edges, and its vertices put where the surface of Loop has
 * them, Smooth Subdivision Surfaces Based on Triangles, 1987: a vertex on each edge at three eighths of each of
 * its ends and an eighth of each of the two vertices across from it, the old ones towards those next to them;
 * along a rim as the curve through it. By [splitEdge] of every edge and a [splitFace] across each corner. A mesh
 * not of triangles is made so first
 */
fun HalfEdgeMesh.subdivideLoop() {
    triangulate()
    val old = vertices
    val oldFaces = faceList
    val oldEdges = edgeList
    val onEdges = oldEdges.map { h ->
        val a = position(origin[h]); val b = position(target(h))
        if (isBoundary(h)) (a + b) * 0.5 else (a + b) * 0.375 + (position(target(next[h])) + position(target(next[twin(h)]))) * 0.125
    }
    val onVertices = vertexList.map { v ->
        val o = outgoing(v)
        val rim = o.filter { isBoundary(it) }
        v to when {
            rim.size == 2 -> position(v) * 0.75 + (position(target(rim[0])) + position(target(rim[1]))) * 0.125
            rim.isNotEmpty() -> position(v)
            else -> {
                val n = o.size
                val beta = (0.625 - (0.375 + 0.25 * kotlin.math.cos(2.0 * kotlin.math.PI / n)).let { it * it }) / n
                position(v) * (1.0 - n * beta) + o.fold(Vector3.ZERO) { m, h -> m + position(target(h)) } * beta
            }
        }
    }
    for ((i, h) in oldEdges.withIndex()) position(splitEdge(h), onEdges[i])
    for (f in oldFaces) for (h in faceEdges(f).filter { origin[it] >= old }) splitFace(h, next[next[h]])
    for ((v, p) in onVertices) position(v, p)
}

/**
 * every triangle made three about its middle and every edge there was flipped, so that the triangles are turned
 * and there are three times as many, not four; the vertices there were drawn towards those next to them, as
 * Kobbelt has it in √3-Subdivision, 2000. Done twice, every triangle is nine the way it lay. By [poke] and
 * [flipEdge]. The edges along a rim stay. A mesh not of triangles is made so first
 */
fun HalfEdgeMesh.subdivideSqrt3() {
    triangulate()
    val oldEdges = edgeList.filter { !isBoundary(it) }
    val onVertices = vertexList.filter { v -> !isOnRim(v) }.map { v ->
        val o = outgoing(v)
        val alpha = (4.0 - 2.0 * kotlin.math.cos(2.0 * kotlin.math.PI / o.size)) / 9.0
        v to position(v) * (1.0 - alpha) + o.fold(Vector3.ZERO) { m, h -> m + position(target(h)) } * (alpha / o.size)
    }
    for (f in faceList) poke(f)
    for (h in oldEdges) flipEdge(h)
    for ((v, p) in onVertices) position(v, p)
}

/**
 * the surface of Doo and Sabin of this, Behaviour of Recursive Division Surfaces near Extraordinary Points, 1978:
 * a new mesh with a face for each face, smaller within it, a quad for each edge and a face for each vertex, of as
 * many sides as it has edges; each corner of each face at the mean of its vertex, the middle of the face and the
 * middles of its two edges there. Where this is open, the edges and vertices on its rim get no face, and it
 * draws in from the rim
 */
fun HalfEdgeMesh.dooSabin(): HalfEdgeMesh {
    val kept = faceList
    val at = IntArray(halfEdges) { -1 }
    val positions = ArrayList<Vector3>()
    for (f in kept) {
        val middle = faceMiddle(f)
        for (h in faceEdges(f)) {
            val p = position(origin[h])
            at[h] = positions.size
            positions += (p + middle + (p + position(target(h))) * 0.5 + (p + position(origin[prev[h]])) * 0.5) * 0.25
        }
    }
    val polygons = ArrayList<IntArray>(); val groupOf = ArrayList<Int>()
    val paint = colors?.let { kept.flatMap { f -> faceEdges(f).map { h -> color(origin[h]) } } }
    for (f in kept) { polygons += faceEdges(f).map { at[it] }.toIntArray(); groupOf += groups[f] }
    for (h in edgeList) if (!isBoundary(h)) { val t = twin(h); polygons += intArrayOf(at[next[h]], at[h], at[next[t]], at[t]); groupOf += groups[face[h]] }
    for (v in vertexList) outgoing(v).let { o -> if (o.none { isBoundary(it) }) { polygons += o.map { at[it] }.toIntArray(); groupOf += groups[face[o[0]]] } }
    return HalfEdgeMesh.of(positions, polygons, groups = groupOf, colors = paint).also { it.tolerance = tolerance }
}
