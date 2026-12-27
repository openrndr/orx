package org.openrndr.extra.mesh.halfedge

import org.openrndr.color.ColorRGBa
import org.openrndr.math.Vector2
import org.openrndr.math.Vector3

/*
 * New meshes of a [HalfEdgeMesh]: with a thickness, its dual, its edges as rods and its vertices as joints, in mirrors
 */

/**
 * this with a thickness: a mesh of its faces, of the same again [depth] behind them, turned about, each vertex
 * moved back along the normals of the faces about it, and of a quad between the two along every edge of its rims.
 * Closed, where this was open. Its faces are those of this and their backs, two for each, and after them the
 * quads along the rims
 */
fun HalfEdgeMesh.solidified(depth: Double, even: Boolean = false): HalfEdgeMesh = solidified(even) { depth }

/**
 * this with a thickness that differs from place to place: [depth] that of each vertex, see [solidified]. With
 * [even] the back is as far behind every face as the depth, and so further behind an edge or a corner, see
 * [offsetOf]; without, it is the depth behind each vertex, and the walls are thinner where the surface turns
 */
fun HalfEdgeMesh.solidified(even: Boolean = false, depth: (Int) -> Double): HalfEdgeMesh {
    val kept = vertexList
    val index = IntArray(vertices) { -1 }.also { for ((i, v) in kept.withIndex()) it[v] = i }
    // the back not through what is across from it
    val ways = kept.map { v -> offsetOf(v, -depth(v), even) }.toMutableList()
    limitWays(kept, ways, 0.9)
    val back = kept.mapIndexed { i, v -> position(v) + ways[i] }
    val polygons = ArrayList<IntArray>(); val uv = ArrayList<List<Vector2>>()
    for (f in faceList) {
        val round = faceEdges(f)
        polygons += IntArray(round.size) { index[origin[round[it]]] }; uv += round.map { texCoord(it) }
        polygons += IntArray(round.size) { index[origin[round[round.size - 1 - it]]] + kept.size }; uv += round.reversed().map { texCoord(it) }
    }
    for (h in 0 until halfEdges) if (origin[h] >= 0 && face[h] < 0) {
        val a = index[origin[h]]; val b = index[target(h)]
        polygons += intArrayOf(a, b, b + kept.size, a + kept.size)
        // down from the edge in the texture, as far as it is thick there, at the size the texture has along the edge
        val from = texCoord(next[twin(h)]); val to = texCoord(twin(h))
        val along = to - from
        val length = (position(target(h)) - position(origin[h])).length
        val down = if (length < 1e-12) Vector2.ZERO else Vector2(-along.y, along.x) / length
        uv += listOf(from, to, to + down * (back[b] - position(target(h))).length, from + down * (back[a] - position(origin[h])).length)
    }
    return HalfEdgeMesh.of(kept.map { position(it) } + back, polygons, uv.takeIf { texCoords != null }, colors = colors?.let { kept.map { v -> color(v) }.let { c -> c + c } })
}

/**
 * this as seen in a kaleidoscope of two mirrors that meet along the line through [origin] along [axis], at an
 * angle that shows it [symmetry] times round and as often mirrored: the wedge of this between the two mirrors,
 * the first [angle] round from where they would be otherwise, by two cuts of [slice], and that wedge and its
 * mirror image again and again round the axis, joined where they meet, at the vertices in the mirrors. A new
 * mesh, this stays. Its faces are those of the wedge, for each time round first as they are and then mirrored, so
 * that as many as [faceList] of the wedge has are of each. As HEM_Kaleidoscope of HE_Mesh does
 */
fun HalfEdgeMesh.kaleidoscope(origin: Vector3, axis: Vector3, symmetry: Int, angle: Double = 0.0): HalfEdgeMesh {
    val along = axis.normalized
    val u = (if (kotlin.math.abs(along.y) < 0.9) Vector3.UNIT_Y else Vector3.UNIT_X).cross(along).normalized
    val w = along.cross(u)
    fun towards(a: Double) = u * kotlin.math.cos(a) + w * kotlin.math.sin(a)
    // the mirrors, each by the way it faces, into the wedge
    val first = towards(angle + kotlin.math.PI / 2.0); val second = towards(angle + kotlin.math.PI / symmetry - kotlin.math.PI / 2.0)
    val wedge = copy()
    val cutFirst = HashSet<Int>(); val cutSecond = HashSet<Int>()
    wedge.slice(origin, first, cap = false, inPlane = cutFirst)
    wedge.slice(origin, second, cap = false, inPlane = cutSecond)
    val kept = wedge.vertexList
    val index = IntArray(wedge.vertices) { -1 }.also { for ((i, v) in kept.withIndex()) it[v] = i }
    // in a mirror are the vertices along the cuts: on the rim, and put in the plane by the cut; of the second cut also in the first those on the axis
    fun onRim(v: Int) = wedge.outgoing(v).any { wedge.face[it] < 0 }
    val inSecond = kept.map { it in cutSecond && onRim(it) }
    val inFirst = kept.map { onRim(it) && (it in cutFirst || (it in cutSecond && kotlin.math.abs((wedge.position(it) - origin).dot(first)) < tolerance)) }
    // each vertex 2 * symmetry times, but those in a mirror are the same in the wedge and its image, and those in both, on the axis, in all
    fun number(v: Int, turn: Int, mirrored: Boolean) = when {
        inFirst[v] && inSecond[v] -> v
        inSecond[v] || !mirrored -> turn * 2 * kept.size + v
        inFirst[v] -> ((turn + 1) % symmetry) * 2 * kept.size + v
        else -> (turn * 2 + 1) * kept.size + v
    }
    val positions = (0 until symmetry).flatMap { turn ->
        val a = turn * 2.0 * kotlin.math.PI / symmetry
        listOf(false, true).flatMap { mirrored ->
            kept.map { v ->
                val p = wedge.position(v) - origin
                val q = if (mirrored) p - second * (2.0 * p.dot(second)) else p
                origin + q * kotlin.math.cos(a) + along.cross(q) * kotlin.math.sin(a) + along * (along.dot(q) * (1.0 - kotlin.math.cos(a)))
            }
        }
    }
    val faces = wedge.faceList.map { wedge.faceEdges(it) }
    val polygons = ArrayList<IntArray>(); val uv = ArrayList<List<Vector2>>()
    for (turn in 0 until symmetry) for (mirrored in listOf(false, true)) for (round in faces) {
        val way = if (mirrored) round.reversed() else round
        polygons += IntArray(way.size) { number(index[wedge.origin[way[it]]], turn, mirrored) }; uv += way.map { wedge.texCoord(it) }
    }
    return HalfEdgeMesh.of(positions, polygons, uv.takeIf { texCoords != null },
        colors = colors?.let { kept.map { v -> wedge.color(v) }.let { c -> (0 until 2 * symmetry).flatMap { c } } })
}

// this and its image in the plane through at that faces along normal, the vertices that inMirror says are in the plane one with their images
internal fun HalfEdgeMesh.withImage(at: Vector3, normal: Vector3, inMirror: (Int) -> Boolean): HalfEdgeMesh {
    val n = normal.normalized
    val kept = vertexList
    val index = IntArray(vertices) { -1 }.also { for ((i, v) in kept.withIndex()) it[v] = i }
    val shared = kept.map(inMirror)
    // those in the mirror are put in it; the image of each other one comes after them all
    val here = kept.mapIndexed { i, v -> position(v).let { p -> if (shared[i]) p - n * (p - at).dot(n) else p } }
    val image = kept.indices.filter { !shared[it] }
    val imageOf = IntArray(kept.size) { it }.also { for ((k, i) in image.withIndex()) it[i] = kept.size + k }
    val polygons = ArrayList<IntArray>(); val uv = ArrayList<List<Vector2>>()
    // a face all in the mirror would lie on its own image: neither is kept
    val faces = faceList.map { faceEdges(it) }.filter { round -> round.any { !shared[index[origin[it]]] } }
    for (round in faces) { polygons += IntArray(round.size) { index[origin[round[it]]] }; uv += round.map { texCoord(it) } }
    for (round in faces) { val back = round.reversed(); polygons += IntArray(back.size) { imageOf[index[origin[back[it]]]] }; uv += back.map { texCoord(it) } }
    return HalfEdgeMesh.of(here + image.map { i -> here[i].let { p -> p - n * (2.0 * (p - at).dot(n)) } }, polygons, uv.takeIf { texCoords != null },
        colors = colors?.let { kept.map { v -> color(v) }.let { c -> c + image.map { i -> c[i] } } })
}

/**
 * this and its mirror image in the plane through [at] that faces along [normal], as one mesh: the vertices
 * nearer the plane than [merge] are put in it and are one with their images, so that an open half with its rim
 * in the plane is closed by its image. This is not cut: what of it is beyond the plane goes through its image.
 * A new mesh; its faces are those of this, and after them their images
 */
fun HalfEdgeMesh.mirrored(at: Vector3, normal: Vector3, merge: Double = tolerance): HalfEdgeMesh =
    withImage(at, normal) { v -> kotlin.math.abs((position(v) - at).dot(normal.normalized)) < merge }

/**
 * this made the same on both sides of the plane through [at] that faces along [normal]: what of it is before
 * the plane, to where the normal points, and the mirror image of that, in place of what was behind; cut at the
 * plane by [slice] and joined to its image along the cut. A new mesh; its faces are those kept of this, and
 * after them their images
 */
fun HalfEdgeMesh.symmetrized(at: Vector3, normal: Vector3): HalfEdgeMesh {
    val half = copy()
    val cut = HashSet<Int>()
    half.slice(at, normal, cap = false, inPlane = cut)
    return half.withImage(at, normal) { v -> v in cut && half.outgoing(v).any { half.face[it] < 0 } }
}

/**
 * the dual of this: a vertex for each of its faces, at its middle, and a face for each of its vertices, round the
 * faces about it; each of its vertices of the mean of the colors of the face it is of. Of a closed mesh; a vertex on a rim gets no face
 */
fun HalfEdgeMesh.dual(): HalfEdgeMesh {
    val kept = faceList
    val index = IntArray(faces) { -1 }.also { for ((i, f) in kept.withIndex()) it[f] = i }
    return HalfEdgeMesh.of(kept.map { faceMiddle(it) }, vertexList.map { outgoing(it) }.filter { o -> o.all { face[it] >= 0 } }.map { o -> IntArray(o.size) { index[face[o[it]]] } },
        colors = colors?.let { kept.map { f -> meanColor(faceVertices(f)) } })
}

/**
 * the texture coordinates of what is made of the edges and the vertices of a mesh, [wireframe], [struts] and
 * [joints]: none; [KEPT], those the mesh has where the edge or the vertex is, so that a rod is of the line of the
 * texture its edge lies along and a joint of the one point its vertex has; or its [OWN], round each rod, once
 * round it and as far along as the texture is as wide as the rod is round, and round each joint as round a globe,
 * once round the upright and from 0 below to 1 above
 */
enum class WireCoords { NONE, KEPT, OWN }

/** the solid a joint is made of, see [joints] and [geodesic]: of four, eight or twenty triangles */
enum class JointBase { TETRA, OCTA, ICOSA }

// two ways across along, at right angles to it and to each other, the second to the left of the first seen against it
private fun acrossOf(along: Vector3): Pair<Vector3, Vector3> {
    val u = (if (kotlin.math.abs(along.y) < 0.9) Vector3.UNIT_Y else Vector3.UNIT_X).cross(along).normalized
    return u to along.cross(u)
}

// the texture coordinates this has at the two ends of the edge h, and at the vertex v
private fun HalfEdgeMesh.coordsAlong(h: Int) = if (face[h] >= 0) texCoord(h) to texCoord(next[h]) else texCoord(next[twin(h)]) to texCoord(twin(h))
private fun HalfEdgeMesh.coordAt(v: Int) = outgoing(v).firstOrNull { face[it] >= 0 }?.let { texCoord(it) } ?: Vector2.ZERO

/**
 * the texture coordinates of the [corners] of a face of what is round [about]: how far round the upright each is,
 * and how far up, both from 0 to 1; all of them on one side of where round begins anew, so that one may be under 0
 * or over 1, and one straight above or below as far round as the others
 */
internal fun roundCoords(about: Vector3, corners: List<Vector3>): List<Vector2> {
    val ways = corners.map { (it - about).normalized }
    val upright = ways.map { kotlin.math.abs(it.y) > 1.0 - 1e-9 }
    val round = ways.map { kotlin.math.atan2(it.z, it.x) / (2.0 * kotlin.math.PI) + 0.5 }.toMutableList()
    val first = round.indices.firstOrNull { !upright[it] } ?: 0
    for (i in round.indices) { if (round[i] - round[first] > 0.5) round[i] -= 1.0; if (round[i] - round[first] < -0.5) round[i] += 1.0 }
    val mean = round.indices.filter { !upright[it] }.map { round[it] }.let { if (it.isEmpty()) 0.0 else it.average() }
    return ways.indices.map { Vector2(if (upright[it]) mean else round[it], 0.5 + kotlin.math.asin(ways[it].y.coerceIn(-1.0, 1.0)) / kotlin.math.PI) }
}

// rods as they are made, one after another: their points, each with its color, and their faces, each with the texture coordinates of its corners where there are any
private class Rods(val facets: Int, val turn: Double, val segments: Int) {
    val positions = ArrayList<Vector3>(); val polygons = ArrayList<IntArray>(); val coords = ArrayList<List<Vector2>>(); val paint = ArrayList<ColorRGBa>()

    // a rod from a to b, as thick and of the color at each as said, open at both ends; coord gives the texture coordinate so far round it and so far along, both 0 to 1. Gives the first point of its ring at a and of that at b
    fun rod(a: Vector3, b: Vector3, ra: Double, rb: Double, ca: ColorRGBa, cb: ColorRGBa, coord: ((Double, Double) -> Vector2)?): Pair<Int, Int> {
        val (u, w) = acrossOf((b - a).normalized)
        val first = positions.size
        for (j in 0..segments) {
            val t = j / segments.toDouble()
            for (k in 0 until facets) (2.0 * kotlin.math.PI * (k + turn) / facets).let { positions += a.mix(b, t) + (u * kotlin.math.cos(it) + w * kotlin.math.sin(it)) * (ra + (rb - ra) * t); paint += ca.mix(cb, t) }
        }
        for (j in 0 until segments) for (k in 0 until facets) {
            val near = first + j * facets; val far = near + facets; val l = (k + 1) % facets
            polygons += intArrayOf(near + k, near + l, far + l, far + k)
            if (coord != null) {
                val k0 = k / facets.toDouble(); val k1 = (k + 1) / facets.toDouble(); val t0 = j / segments.toDouble(); val t1 = (j + 1) / segments.toDouble()
                coords += listOf(coord(k0, t0), coord(k1, t0), coord(k1, t1), coord(k0, t1))
            }
        }
        return first to first + segments * facets
    }

    // the end of a rod closed by one face: the ring from the point ring on, that at the far end of its rod or that at the near one
    fun cap(ring: Int, far: Boolean, coord: ((Int) -> Vector2)?) {
        val round = List(facets) { if (far) it else facets - 1 - it }
        polygons += IntArray(facets) { ring + round[it] }
        if (coord != null) coords += round.map(coord)
    }

    // the texture coordinate of a point of the end of a rod on a round of the texture
    fun onDisc(k: Int) = (2.0 * kotlin.math.PI * (k + turn) / facets).let { Vector2(0.5 + 0.5 * kotlin.math.cos(it), 0.5 + 0.5 * kotlin.math.sin(it)) }
}

/**
 * the edges of this as rods, round ones of [facets] sides and [radius] thick, meeting in a joint at each vertex: a
 * closed mesh. A rod ends before the vertex, as far from it as the others there, far enough that those nearest each
 * other do not run into each other, and the joint is the convex hull of the ends of the rods there, [convexHull],
 * those of its triangles that lie in a plane made one face. Where the edges at a vertex are too short for that, the
 * rods are thinner there, and taper. [turn] turns the sides of the rods about them, as a part of a side. Each end
 * of a rod and each joint is of the color of its vertex. As
 * HEM_Wireframe of HE_Mesh by Frederik Vanhoutte does.
 *
 * Of the edges [edges] only, where given: a vertex that none of them comes to has no joint, and a rod that ends
 * where no other does goes to its vertex and is closed there by a face. Each rod is of [segments] lengths, for what bends it afterwards.
 * With a [joint] the joints are balls that wide to their middle, the hull of the ends of the rods and of a sphere
 * of 42 points, the rods ending outside it; smaller where an edge is too short for it. [coords] gives it texture
 * coordinates, see [WireCoords]. The faces of the rods are of group 0, those of the joints and of the closed ends
 * of group 1, [selectGroup]
 */
fun HalfEdgeMesh.wireframe(radius: Double, facets: Int = 6, turn: Double = 0.0, edges: Collection<Int>? = null, segments: Int = 1, joint: Double = 0.0, coords: WireCoords = WireCoords.NONE): HalfEdgeMesh {
    val rods = (edges ?: edgeList).map { it and 1.inv() }.distinct()
    val mapping = if (coords == WireCoords.KEPT && texCoords == null) WireCoords.NONE else coords
    // the half-edges that leave each vertex along a rod
    val leaving = LinkedHashMap<Int, MutableList<Int>>()
    for (h in rods) { leaving.getOrPut(origin[h]) { mutableListOf() } += h; leaving.getOrPut(target(h)) { mutableListOf() } += twin(h) }
    // how far from each vertex its rods end, how thick they are there, and how large its ball is
    val away = HashMap<Int, Double>(); val thick = HashMap<Int, Double>(); val ball = HashMap<Int, Double>()
    for ((v, out) in leaving) {
        val ways = out.map { position(target(it)) - position(v) }
        val least = ways.indices.minOf { i -> ways.indices.minOf { j -> if (i == j) kotlin.math.PI else kotlin.math.acos(ways[i].normalized.dot(ways[j].normalized).coerceIn(-1.0, 1.0)) } }
        val reach = kotlin.math.tan(least / 2.0) / 1.05
        // no nearer than half as thick as they are, so that two in one line have a joint between them, and outside the ball; one alone and with no ball ends at the vertex
        away[v] = if (out.size == 1 && joint <= 0.0) 0.0 else kotlin.math.min(maxOf(radius / reach, 0.5 * radius, 1.05 * joint), 0.45 * ways.minOf { it.length })
        thick[v] = if (out.size == 1) radius else kotlin.math.min(radius, away.getValue(v) * reach)
        ball[v] = kotlin.math.min(joint, away.getValue(v) / 1.05)
    }
    val made = Rods(facets, turn, segments)
    val ends = LinkedHashMap<Int, MutableList<Int>>(); val farEnds = HashSet<Int>()
    for (h in rods) {
        val a = origin[h]; val b = target(h)
        val along = (position(b) - position(a)).normalized
        val from = position(a) + along * away.getValue(a); val to = position(b) - along * away.getValue(b)
        val coord: ((Double, Double) -> Vector2)? = when (mapping) {
            WireCoords.NONE -> null
            WireCoords.KEPT -> coordsAlong(h).let { (ta, tb) -> { _, t -> ta * (1.0 - t) + tb * t } }
            WireCoords.OWN -> ((to - from).length / (2.0 * kotlin.math.PI * radius)).let { long -> { k, t -> Vector2(k, t * long) } }
        }
        val (first, last) = made.rod(from, to, thick.getValue(a), thick.getValue(b), color(a), color(b), coord)
        ends.getOrPut(a) { mutableListOf() } += first; ends.getOrPut(b) { mutableListOf() } += last; farEnds += last
    }
    val rodFaces = made.polygons.size
    val sphere = geodesic(JointBase.ICOSA, 2).first
    for ((v, rings) in ends) {
        val at = position(v); val r = ball.getValue(v)
        // a rod that ends alone and in no ball is closed
        if (rings.size == 1 && r <= 0.0) {
            made.cap(rings[0], rings[0] in farEnds, when (mapping) { WireCoords.NONE -> null; WireCoords.KEPT -> coordAt(v).let { c -> { _ -> c } }; WireCoords.OWN -> { k -> made.onDisc(k) } })
            continue
        }
        val points = rings.flatMap { ring -> (0 until facets).map { ring + it } }
        val all = points.map { made.positions[it] } + (if (r > 0.0) sphere.map { at + it * r } else emptyList())
        val numbers = points + (points.size until all.size).map { i -> made.positions.size.also { made.positions += all[i]; made.paint += color(v) } }
        // all of the hull but the ends of the rods themselves
        for (t in convexHull(all)) if (t.map { if (it < points.size) it / facets else -it }.distinct().size > 1) {
            made.polygons += IntArray(3) { numbers[t[it]] }
            when (mapping) {
                WireCoords.NONE -> {}
                WireCoords.KEPT -> made.coords += coordAt(v).let { c -> listOf(c, c, c) }
                WireCoords.OWN -> made.coords += roundCoords(at, t.map { all[it] })
            }
        }
    }
    val mesh = HalfEdgeMesh.of(made.positions, made.polygons, made.coords.takeIf { mapping != WireCoords.NONE }, made.polygons.indices.map { if (it < rodFaces) 0 else 1 }, colors = made.paint.takeIf { colors != null })
    for (h in mesh.edgeList) {
        val f = mesh.face[h]; val g = mesh.face[mesh.twin(h)]
        if (f < rodFaces || g < rodFaces || f == g || mesh.faceNormal(f).normalized.dot(mesh.faceNormal(g).normalized) <= 0.9999) continue
        // not where the texture begins anew between the two
        if (mesh.texCoords != null && (mesh.texCoord(h) != mesh.texCoord(mesh.next[mesh.twin(h)]) || mesh.texCoord(mesh.twin(h)) != mesh.texCoord(mesh.next[h]))) continue
        mesh.joinFaces(h)
    }
    return mesh
}

/**
 * the edges of this, or of them [edges], each as a rod of its own from vertex to vertex: round, of [facets] sides,
 * [radius] thick and of [segments] lengths, closed at its ends with [caps]; the rods at a vertex go through each
 * other there, and are not joined, unlike those of [wireframe]. Each end of a rod is of the color of its vertex.
 * [turn] turns the sides about the rod, as a part of a side, and [coords] gives texture coordinates, see
 * [WireCoords]. With [joints] what the Lattice modifier of 3ds Max makes
 */
fun HalfEdgeMesh.struts(radius: Double, facets: Int = 6, turn: Double = 0.0, edges: Collection<Int>? = null, segments: Int = 1, caps: Boolean = true, coords: WireCoords = WireCoords.NONE): HalfEdgeMesh {
    val mapping = if (coords == WireCoords.KEPT && texCoords == null) WireCoords.NONE else coords
    val made = Rods(facets, turn, segments)
    for (h in (edges ?: edgeList).map { it and 1.inv() }.distinct()) {
        val a = origin[h]; val b = target(h)
        val (ta, tb) = coordsAlong(h)
        val coord: ((Double, Double) -> Vector2)? = when (mapping) {
            WireCoords.NONE -> null
            WireCoords.KEPT -> { _, t -> ta * (1.0 - t) + tb * t }
            WireCoords.OWN -> ((position(b) - position(a)).length / (2.0 * kotlin.math.PI * radius)).let { long -> { k, t -> Vector2(k, t * long) } }
        }
        val (first, last) = made.rod(position(a), position(b), radius, radius, color(a), color(b), coord)
        if (caps) for ((ring, far, c) in listOf(Triple(first, false, ta), Triple(last, true, tb))) {
            made.cap(ring, far, when (mapping) { WireCoords.NONE -> null; WireCoords.KEPT -> { _ -> c }; WireCoords.OWN -> { k -> made.onDisc(k) } })
        }
    }
    return HalfEdgeMesh.of(made.positions, made.polygons, made.coords.takeIf { mapping != WireCoords.NONE }, colors = made.paint.takeIf { colors != null })
}

/**
 * a solid at each vertex of this, or at each of [vertices]: the [geodesic] sphere of [base] and [segments],
 * [radius] to its corners, of the color of its vertex. [coords] gives texture coordinates, see [WireCoords]
 */
fun HalfEdgeMesh.joints(radius: Double, base: JointBase = JointBase.OCTA, segments: Int = 1, vertices: Collection<Int>? = null, coords: WireCoords = WireCoords.NONE): HalfEdgeMesh {
    val mapping = if (coords == WireCoords.KEPT && texCoords == null) WireCoords.NONE else coords
    val (points, triangles) = geodesic(base, segments)
    val positions = ArrayList<Vector3>(); val polygons = ArrayList<IntArray>(); val uv = ArrayList<List<Vector2>>(); val paint = ArrayList<ColorRGBa>()
    for (v in vertices ?: vertexList) {
        val at = position(v); val first = positions.size
        for (p in points) { positions += at + p * radius; paint += color(v) }
        for (t in triangles) {
            polygons += IntArray(3) { first + t[it] }
            when (mapping) {
                WireCoords.NONE -> {}
                WireCoords.KEPT -> uv += coordAt(v).let { c -> listOf(c, c, c) }
                WireCoords.OWN -> uv += roundCoords(Vector3.ZERO, t.map { points[it] })
            }
        }
    }
    return HalfEdgeMesh.of(positions, polygons, uv.takeIf { mapping != WireCoords.NONE }, colors = paint.takeIf { colors != null })
}

/**
 * a sphere of triangles, 1 to its points: the tetrahedron, the octahedron or the icosahedron, [base], each of its
 * triangles made [segments] times [segments] of them, evenly, and their corners put on the sphere. Gives the points
 * and the triangles, each three of their numbers, going round to the left seen from outside
 */
fun geodesic(base: JointBase, segments: Int = 1): Pair<List<Vector3>, List<IntArray>> {
    val g = (1.0 + kotlin.math.sqrt(5.0)) / 2.0
    val corners = when (base) {
        JointBase.TETRA -> listOf(Vector3(1.0, 1.0, 1.0), Vector3(1.0, -1.0, -1.0), Vector3(-1.0, 1.0, -1.0), Vector3(-1.0, -1.0, 1.0))
        JointBase.OCTA -> listOf(Vector3.UNIT_X, -Vector3.UNIT_X, Vector3.UNIT_Y, -Vector3.UNIT_Y, Vector3.UNIT_Z, -Vector3.UNIT_Z)
        JointBase.ICOSA -> listOf(-1.0, 1.0).flatMap { s -> listOf(-g, g).flatMap { l -> listOf(Vector3(0.0, s, l), Vector3(s, l, 0.0), Vector3(l, 0.0, s)) } }
    }.map { it.normalized }
    // a point by how much of each corner it is, so that one on an edge is the same from both sides of it
    val points = ArrayList<Vector3>(); val number = HashMap<List<Pair<Int, Int>>, Int>()
    fun point(of: List<Pair<Int, Int>>) = of.filter { it.second > 0 }.sortedBy { it.first }.let { parts ->
        number.getOrPut(parts) { points.size.also { points += parts.fold(Vector3.ZERO) { sum, (c, w) -> sum + corners[c] * w.toDouble() }.normalized } }
    }
    val triangles = ArrayList<IntArray>()
    for (t in convexHull(corners)) {
        fun at(i: Int, j: Int) = point(listOf(t[0] to segments - i - j, t[1] to i, t[2] to j))
        for (i in 0 until segments) for (j in 0 until segments - i) {
            triangles += intArrayOf(at(i, j), at(i + 1, j), at(i, j + 1))
            if (i + j < segments - 1) triangles += intArrayOf(at(i + 1, j), at(i + 1, j + 1), at(i, j + 1))
        }
    }
    return points to triangles
}

/**
 * the convex hull of [points], not all in one plane: its triangles, each three of their numbers, going round to the
 * left seen from outside. From a tetrahedron of four of them, each other point in turn: the triangles that see it
 * are taken away and one put from it to each edge about where they were
 */
fun convexHull(points: List<Vector3>): List<IntArray> {
    val a = 0
    val b = points.indices.maxBy { (points[it] - points[a]).squaredLength }
    val c = points.indices.maxBy { (points[it] - points[a]).cross(points[b] - points[a]).squaredLength }
    val n = (points[b] - points[a]).cross(points[c] - points[a])
    val d = points.indices.maxBy { kotlin.math.abs((points[it] - points[a]).dot(n)) }
    val under = (points[d] - points[a]).dot(n) < 0.0
    var triangles = (if (under) listOf(intArrayOf(a, b, c), intArrayOf(a, d, b), intArrayOf(b, d, c), intArrayOf(c, d, a)) else listOf(intArrayOf(a, c, b), intArrayOf(a, b, d), intArrayOf(b, c, d), intArrayOf(c, a, d)))
    val size = points.maxOf { (it - points[a]).length }
    for (p in points.indices) if (p != a && p != b && p != c && p != d) {
        fun sees(t: IntArray) = (points[t[1]] - points[t[0]]).cross(points[t[2]] - points[t[0]]).normalized.dot(points[p] - points[t[0]]) > 1e-9 * size
        val (seen, kept) = triangles.partition { sees(it) }
        if (seen.isEmpty()) continue
        val edges = seen.flatMap { t -> (0 until 3).map { t[it] to t[(it + 1) % 3] } }.toSet()
        triangles = kept + edges.filter { (i, j) -> (j to i) !in edges }.map { (i, j) -> intArrayOf(i, j, p) }
    }
    return triangles
}
