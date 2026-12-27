package org.openrndr.extra.mesh.halfedge

import org.openrndr.math.Vector2
import org.openrndr.math.Vector3
import org.openrndr.math.Vector4

/*
 * Modelling with a [HalfEdgeMesh]: what is written with its Euler operators to change its faces, edges and vertices: extruding, insetting, bevelling, bridging, cutting faces out, dissolving and merging, loops and rings
 */

/** whether a face bulges nowhere inwards: all its corners turn the way it goes round */
fun HalfEdgeMesh.isConvex(f: Int): Boolean {
    val n = faceNormal(f)
    return faceEdges(f).all { h -> (position(target(h)) - position(origin[h])).cross(position(target(next[h])) - position(target(h))).dot(n) >= -1e-9 * n.squaredLength }
}

/**
 * the faces of [region] made one where they are next to each other, by [joinFaces] of every edge between two of
 * them, and what that leaves standing in a face taken away: the edges to a vertex that only they were joined at.
 * Where they went all round something not of the region, one edge stays as the bridge to it. Gives the faces
 * left, one for each part of the region that hung together
 */
fun HalfEdgeMesh.joinFaces(region: Collection<Int>): List<Int> {
    val inside = BooleanArray(faces).also { for (f in region) it[f] = true }
    val edges = region.flatMap { faceEdges(it) }
    for (h in edges) if (origin[h] >= 0 && face[twin(h)] >= 0 && inside[face[twin(h)]] && face[h] != face[twin(h)]) joinFaces(h)
    // from their free ends inwards
    val ends = ArrayDeque(edges.filter { origin[it] >= 0 && next[it] == twin(it) })
    while (ends.isNotEmpty()) {
        val h = ends.removeFirst()
        if (origin[h] < 0 || next[h] != twin(h)) continue
        val before = prev[h]
        if (before == twin(h)) continue
        removeEdge(h)
        edge[face[before]] = before
        if (next[before] == twin(before)) ends += before
    }
    return edges.filter { origin[it] >= 0 }.map { face[it] }.distinct()
}

/**
 * a face taken away, a hole where it was: its edges stay where there is a face on their other side, and go where
 * there is none, with the vertices that leaves without an edge
 */
fun HalfEdgeMesh.deleteFace(f: Int) {
    val round = faceEdges(f)
    for (h in round) face[h] = -1
    edge[f] = -1
    for (h in round) if (origin[h] >= 0 && face[twin(h)] < 0) removeEdge(h)
}

/**
 * the faces of [region] moved out by [distance], along [direction], or where there is none each vertex along the
 * normals of the faces of the region about it, and walls made between them and what they were joined to, a quad for
 * every edge along the outline of the region, the faces of the region still joined to each other. With [even] each
 * vertex goes to where the planes of the region's faces about it meet when moved out, so that every face is that far
 * out, see [offsetOf]. By a [splitVertex] of every vertex on the outline, the faces of the region about it to the new
 * vertex, and a [splitFace] across the face outside each edge of the outline. Gives the walls. Their texture
 * coordinates go on from those of the face they are the wall of, down from its edge
 */
fun HalfEdgeMesh.extrude(region: Collection<Int>, distance: Double, direction: Vector3? = null, even: Boolean = false): List<Int> {
    val inside = region.toHashSet()
    fun inRegion(h: Int) = face[h] in inside
    val outline = region.flatMap { faceEdges(it) }.filter { !inRegion(twin(it)) }
    val moving = LinkedHashMap<Int, Vector3>()
    for (v in region.flatMap { faceVertices(it) }.distinct()) {
        val o = outgoing(v)
        val normals = o.filter { inRegion(it) }.map { faceNormal(face[it]) }
        val way = when {
            direction != null -> direction.normalized * distance
            even -> meet(normals.map { it.normalized }, distance)
            else -> normals.fold(Vector3.ZERO) { n, x -> n + x }.normalized * distance
        }
        if (o.all { inRegion(it) }) { moving[v] = way; continue }
        // each run of faces of the region round the vertex, from the first of its half-edges to the one after its last
        for (i in o.indices) if (inRegion(o[i]) && !inRegion(o[(i + o.size - 1) % o.size])) {
            var last = i
            while (inRegion(o[(last + 1) % o.size])) last++
            val beyond = around(o[(last + 1) % o.size])
            // all of its edges are of the region but for the one face: the new vertex is the one left outside
            if (beyond == o[i]) { splitVertex(o[(last + 1) % o.size], o[(last + 1) % o.size]); moving[v] = way }
            else moving[target(splitVertex(o[i], beyond))] = way
        }
    }
    val walls = outline.map { e -> val t = twin(e); val across = splitFace(prev[t], next[next[t]]); face[twin(across)] }
    for ((v, way) in moving) position(v, position(v) + way)
    wallTexCoords(outline)
    return walls
}

// the texture coordinates of the walls along the edges [outline] of what was extruded: at the edge those of the face it
// is an edge of, and from there down the wall as far as the wall is high, at the size the texture has along the edge
internal fun HalfEdgeMesh.wallTexCoords(outline: Collection<Int>) {
    if (texCoords == null) return
    for (e in outline) {
        val t = twin(e)
        if (face[t] < 0 || next[next[next[next[t]]]] != t) continue
        val from = texCoord(e); val to = texCoord(next[e])
        val along = to - from
        val length = (position(target(e)) - position(origin[e])).length
        if (along.length < 1e-12 || length < 1e-12) continue
        // away from the face, in the texture: to the right of the way the edge goes there
        val down = Vector2(along.y, -along.x) / length
        val foot = next[next[t]]; val back = prev[t]
        texCoord(t, to); texCoord(next[t], from)
        texCoord(foot, from + down * (position(origin[foot]) - position(origin[e])).length)
        texCoord(back, to + down * (position(origin[back]) - position(target(e))).length)
    }
}

/**
 * a face cut out of the face [f]: one with its corners at [outline], points in the plane of f and inside it, going
 * round the way f does, and not across anything cut out of it before; what is left of f is then a face with a
 * hole, see [isBridge]. An edge into f from the vertex of it that sees a point of the outline nearest, by
 * [splitVertex], on from there point after point round the outline, and the last joined to the first by
 * [splitFace]. Gives the new face
 */
fun HalfEdgeMesh.cutFace(f: Int, outline: List<Vector3>): Int {
    require(outline.size >= 3) { "an outline of three points or more" }
    val (from, first) = requireNotNull(seeing(f, outline, closed = true)) { "no vertex of the face sees the outline" }
    val coords = outline.map { texCoordAt(f, it) }
    // out to the first point, and on, each edge there and back in f
    var back = twin(splitVertex(from, from))
    position(origin[back], outline[first])
    val start = back
    val added = mutableListOf(origin[back])
    for (k in 1 until outline.size) {
        back = twin(splitVertex(back, back))
        position(origin[back], outline[(first + k) % outline.size])
        added += origin[back]
    }
    // from the first point round to the last: the half-edges that go on, each the twin of one that comes back
    val closing = splitFace(next[twin(start)], back)
    if (texCoords != null) for ((k, v) in added.withIndex()) for (o in outgoing(v)) texCoord(o, coords[(first + k) % outline.size])
    return face[twin(closing)]
}

// of the vertices of a face and the points [to], the two nearest each other that see each other across the face: the
// corner of the face opens towards the point, and nothing of the face is between them, nor, when the points are a
// closed outline, anything of that. As the half-edge of the face that leaves the vertex, and the number of the point
internal fun HalfEdgeMesh.seeing(f: Int, to: List<Vector3>, closed: Boolean): Pair<Int, Int>? {
    val n = faceNormal(f).normalized
    fun turn(a: Vector3, b: Vector3) = a.cross(b).dot(n)
    val round = faceEdges(f)
    fun crosses(p: Vector3, q: Vector3, a: Vector3, b: Vector3) =
        a != p && a != q && b != p && b != q && turn(q - p, a - p) * turn(q - p, b - p) < 0.0 && turn(b - a, p - a) * turn(b - a, q - a) < 0.0
    var from = -1; var first = 0; var least = Double.MAX_VALUE
    for (h in round) for (j in to.indices) {
        val p = position(origin[h]); val q = to[j]; val d = (q - p).squaredLength
        if (d >= least) continue
        val after = position(target(h)) - p; val before = position(origin[prev[h]]) - p; val way = q - p
        val opens = if (turn(after, before) > 0.0) turn(after, way) > 0.0 && turn(way, before) > 0.0 else !(turn(before, way) >= 0.0 && turn(way, after) >= 0.0)
        if (!opens) continue
        if (round.any { crosses(p, q, position(origin[it]), position(target(it))) }) continue
        if ((0 until if (closed) to.size else to.size - 1).any { crosses(p, q, to[it], to[(it + 1) % to.size]) }) continue
        least = d; from = h; first = j
    }
    return if (from >= 0) from to first else null
}

/** a face made of the rim that [h] is of, closing the hole there; undone by [deleteFace]. Gives the face */
fun HalfEdgeMesh.fillHole(h: Int): Int {
    require(face[h] < 0) { "a half-edge of a face" }
    return addFace(h)
}

/**
 * where the corners of a face come when each of its edges is moved in by the [width] of its half-edge, in the
 * order of [faceEdges]: where the edges moved in meet
 */
fun HalfEdgeMesh.insetCorners(f: Int, width: (Int) -> Double): List<Vector3> {
    val n = faceNormal(f).normalized
    return faceEdges(f).map { h ->
        val p = position(origin[h])
        val a = n.cross((p - position(origin[prev[h]])).normalized); val b = n.cross((position(target(h)) - p).normalized)
        val wa = width(prev[h]); val wb = width(h)
        val c = a.dot(b)
        // along one line the two edges cannot meet: as far in as they are between them
        if (c > 0.9999) p + (a + b).normalized * ((wa + wb) / 2.0)
        else p + a * ((wa - wb * c) / (1.0 - c * c)) + b * ((wb - wa * c) / (1.0 - c * c))
    }
}

/** whether a face with its corners at [corners] is the face still, smaller: each of its edges going the way it went */
fun HalfEdgeMesh.insetFits(f: Int, corners: List<Vector3>): Boolean = faceEdges(f).withIndex().all { (i, h) ->
    (corners[(i + 1) % corners.size] - corners[i]).dot(position(target(h)) - position(origin[h])) > 0.0
}

/**
 * a face made smaller within itself, or put anywhere: its corners to [corners], in the order of [faceEdges] as it
 * is now, which begins elsewhere once a face next to it has been inset; with a quad between each of its edges and
 * where it was: the [extrude] of the face alone by nothing, and its vertices moved. Gives those quads
 */
fun HalfEdgeMesh.inset(f: Int, corners: List<Vector3>): List<Int> {
    val coords = corners.map { texCoordAt(f, it) }
    val walls = extrude(listOf(f), 0.0)
    val round = faceEdges(f)
    for ((i, h) in round.withIndex()) { position(origin[h], corners[i]); texCoord(h, coords[i]) }
    wallTexCoords(round)
    return walls
}

/**
 * the faces of [region] together made smaller within their outline, its edges moved in by [width], with quads
 * between it and where it was: the [extrude] of the region by nothing, and the vertices along its outline moved to
 * where the edges of the outline moved in meet. Gives those quads
 */
fun HalfEdgeMesh.insetRegion(region: Collection<Int>, width: Double): List<Int> {
    val walls = extrude(region, 0.0)
    val of = region.toHashSet()
    val along = region.flatMap { faceEdges(it) }.filter { face[twin(it)] !in of }
    val into = along.associateBy { target(it) }
    val to = along.mapNotNull { h ->
        val before = into[origin[h]] ?: return@mapNotNull null
        val p = position(origin[h])
        val a = faceNormal(face[before]).normalized.cross((p - position(origin[before])).normalized)
        val b = faceNormal(face[h]).normalized.cross((position(target(h)) - p).normalized)
        val c = a.dot(b)
        origin[h] to if (c > 0.9999) p + (a + b).normalized * width else p + (a + b) * (width / (1.0 + c))
    }
    val coords = if (texCoords == null) emptyList() else to.flatMap { (v, p) -> outgoing(v).filter { face[it] in of }.map { it to texCoordAt(face[it], p) } }
    for ((v, p) in to) position(v, p)
    for ((h, t) in coords) texCoord(h, t)
    wallTexCoords(along)
    return walls
}

/** each of the faces [which] inset, its edges moved in by [width], see [insetCorners]. Gives the quads about them. A face narrower than twice the width turns inside out, see [insetFits] */
fun HalfEdgeMesh.inset(which: Collection<Int>, width: Double): List<Int> = which.flatMap { f -> inset(f, insetCorners(f) { width }) }

/**
 * a face made triangles about a vertex in it, at [at]: an edge into it from one of its corners, by [splitVertex],
 * and a [splitFace] from the end of that to each other corner. Gives the vertex
 */
fun HalfEdgeMesh.poke(f: Int, at: Vector3 = faceMiddle(f)): Int {
    val round = faceEdges(f)
    val coord = texCoordAt(f, at)
    val corners = round.map { origin[it] }
    var spoke = twin(splitVertex(round[0], round[0]))
    val middle = origin[spoke]
    position(middle, at)
    blendVertex(middle, corners)
    for (k in 1 until round.size) spoke = splitFace(spoke, round[k])
    for (o in outgoing(middle)) texCoord(o, coord)
    return middle
}

/**
 * a cut across all the quads of the edge ring of [h], [t] of the way along each of its edges: a vertex on each,
 * [splitEdge], and an edge from each to the next across the quad between them, [splitFace]. Gives the edges
 * made, an edge loop, as half-edges
 */
fun HalfEdgeMesh.loopCut(h: Int, t: Double = 0.5): List<Int> {
    val ring = edgeRing(h)
    val closed = ring.size > 1 && face[ring.last()] >= 0 && next[next[next[next[ring.last()]]]] == ring.last() && twin(next[next[ring.last()]]) == ring[0]
    for (e in ring) splitEdge(e, t)
    // each of the ring now leaves the vertex on it, in the quad it was in; across that quad the next arrives at its own
    return (0 until if (closed) ring.size else ring.size - 1).map { i -> splitFace(ring[i], next[twin(ring[(i + 1) % ring.size])]) }
}

// a vertex of two edges taken out of them, the two made one, by collapseEdge: not where that would leave a face of two sides
internal fun HalfEdgeMesh.dissolveBetween(v: Int): Boolean {
    val o = outgoing(v)
    if (o.size != 2 || o.any { h -> listOf(h, twin(h)).any { face[it] >= 0 && next[next[next[it]]] == it } }) return false
    collapseEdge(twin(o[0]))
    return true
}

/**
 * the edges [which] dissolved: each taken away and the faces on its two sides made one, [joinFaces]; one that
 * stands in a face from a vertex with no other edge taken away with that vertex; and the vertices at their ends
 * left with two edges taken out of those, the two made one, [collapseEdge]. An edge with one face on both its
 * sides that holds something in that face stays, see [isBridge]. Gives the faces that were made of two
 */
fun HalfEdgeMesh.dissolveEdges(which: Collection<Int>): List<Int> {
    val ends = which.flatMap { listOf(origin[it], target(it)) }.distinct()
    val joined = mutableListOf<Int>()
    for (h in which) {
        if (origin[h] < 0) continue
        val t = twin(h)
        if (face[h] != face[t]) joined += joinFaces(h)
        else for (e in listOf(h, t)) if (origin[e] >= 0 && next[e] == twin(e) && prev[e] != twin(e)) {
            val before = prev[e]
            removeEdge(e)
            if (face[before] >= 0) edge[face[before]] = before
        }
    }
    for (v in ends) if (out[v] >= 0) dissolveBetween(v)
    return joined.distinct().filter { edge[it] >= 0 }
}

/**
 * the vertices [which] dissolved: each taken away with its edges, the faces about it made one, by the
 * [joinFaces] of them; one of two edges taken out of those. Gives the faces made
 */
fun HalfEdgeMesh.dissolveVertices(which: Collection<Int>): List<Int> = which.flatMap { v ->
    if (out[v] < 0 || dissolveBetween(v)) emptyList()
    else joinFaces(outgoing(v).map { face[it] }.filter { it >= 0 }.distinct()).also { if (out[v] >= 0) dissolveBetween(v) }
}

/**
 * the vertices of an edge loop, as [edgeLoop] or [loopCut] give it, slid along the edges that go off it to one
 * side: [t] of the way to their other ends, to the left of the way the loop goes, or by less than nothing to the
 * right. A vertex with no edge off it to that side stays
 */
fun HalfEdgeMesh.slide(loop: List<Int>, t: Double) {
    val of = loop.flatMap { listOf(it, twin(it)) }.toHashSet()
    // for each vertex of the loop the half-edge off it to that side: in the face to the left of the loop, or of its twin
    val rails = loop.map { e -> origin[e] to if (t > 0.0) twin(prev[e]) else next[twin(e)] } +
        loop.last().let { e -> target(e) to if (t > 0.0) next[e] else twin(prev[twin(e)]) }
    moveWithTexCoords(rails.distinctBy { it.first }.filter { (_, rail) -> rail !in of }.map { (v, rail) -> v to position(v) + (position(target(rail)) - position(v)) * kotlin.math.abs(t) })
}

/**
 * the faces of [region] spun about the line through [at] along [axis], by [degrees] in [steps]: extruded by
 * nothing and turned by a step, again and again, see [extrude], so that what they pass through is walled in;
 * with a [rise] they also go that far along the axis over the whole turn, a screw. Turned as a screw goes in:
 * to the left seen from where the axis points. Gives the walls. What comes round to where it began is not
 * joined to it
 */
fun HalfEdgeMesh.spin(region: Collection<Int>, at: Vector3, axis: Vector3, degrees: Double, steps: Int, rise: Double = 0.0): List<Int> {
    val along = axis.normalized
    val a = radians(degrees) / steps
    return (0 until steps).flatMap {
        val walls = extrude(region, 0.0)
        for (v in region.flatMap { faceVertices(it) }.distinct()) {
            val p = position(v) - at
            position(v, at + p * kotlin.math.cos(a) + along.cross(p) * kotlin.math.sin(a) + along * (along.dot(p) * (1.0 - kotlin.math.cos(a)) + rise / steps))
        }
        wallTexCoords(outline(region))
        walls
    }
}

/**
 * the edges [which] bevelled, all of them if not said: each made a face [width] to either side of where it was,
 * and each vertex they come to a face between those. Every face is inset, its edges of those moved in by the
 * width and the others not at all; the two quads that leaves along each edge are made one, [joinFaces]; at each
 * vertex there was the corner of each face about it is cut off, [splitFace], and those corners made one, the
 * vertex gone; and the edges of no length that leaves where nothing was bevelled are collapsed, [collapseEdge].
 *
 * Where only some of the edges at a vertex are bevelled, the faces along them end on the edges that are not: the
 * corners of the two faces on either side of such an edge slide along it to one place, what is left along it
 * without a size is made part of the face it lies in, and so is the corner at the vertex where it lies in the one
 * face between two edges that are not bevelled, so that a bevel of one edge of a cube ends in the two sides it runs
 * into, and those have a corner cut off. Where three edges or more that are not bevelled meet, the vertex stays,
 * a corner of the face at the end.
 *
 * With more [segments] than one each face along an edge is cut along its length into that many and rounded: its
 * new edges put on the arc that meets the faces to either side evenly, and at its ends, where it meets another at
 * an angle or runs into a face, on where that arc meets the other or the face. A face at a vertex that all the
 * edges are bevelled at is rounded too, cut into quads from each of its corners to its middle, on the ball
 * through its rim; others stay one face. Gives the faces along the edges and those at the vertices. Of a closed
 * mesh with three edges or more at every vertex; the width is to be less than what the faces have room for, see
 * [insetFits]
 */
fun HalfEdgeMesh.bevelEdges(width: Double, which: Collection<Int> = edgeList, segments: Int = 1): Pair<List<Int>, List<Int>> {
    require(isClosed()) { "a closed mesh: this one has a rim" }
    require(vertexList.all { valence(it) >= 3 }) { "three edges or more at every vertex" }
    val chosen = which.map { it and 1.inv() }.toHashSet()
    fun bevelled(h: Int) = (h and 1.inv()) in chosen
    val old = vertices
    val all = faceList
    val was = HashMap<Int, Vector3>().also { m -> for (v in vertexList) m[v] = position(v) }
    // where every corner of every face goes, by the vertex it is at, before any of it is moved
    val to = all.associateWith { f -> HashMap(faceVertices(f).zip(insetCorners(f) { h -> if (bevelled(h)) width else 0.0 }).toMap()) }
    // along an edge that is not bevelled, between two that are: the corners on its two sides to one place on it
    for (h in 0 until halfEdges) if (origin[h] >= 0 && !bevelled(h) && bevelled(prev[h]) && bevelled(next[twin(h)])) {
        val a = to.getValue(face[h]); val b = to.getValue(face[twin(h)]); val v = origin[h]
        val mean = (a.getValue(v) + b.getValue(v)) * 0.5
        a[v] = mean; b[v] = mean
    }
    // the edges there are, each with the faces on its two sides and where it runs
    class Edge(val bevelled: Boolean, val a: Int, val b: Int, val from: Vector3, val along: Vector3)
    val edges = edgeList.filter { face[it] != face[twin(it)] }.associate { (origin[it] to target(it)) to Edge(bevelled(it), face[it], face[twin(it)], position(origin[it]), (position(target(it)) - position(origin[it])).normalized) }
    for (f in all) inset(f, faceVertices(f).map { to.getValue(f).getValue(it) })
    // the edges there were are those between two of the vertices there were, though not of the numbers they had
    val along = edgeList.filter { origin[it] < old && target(it) < old && face[it] != face[twin(it)] }.map { h ->
        (edges[origin[h] to target(h)] ?: edges.getValue(target(h) to origin[h])) to joinFaces(h)
    }
    val corners = (0 until old).filter { out[it] >= 0 }.associateWith { v ->
        joinFaces(outgoing(v).filter { face[it] >= 0 }.map { h -> splitFace(prev[h], next[h]); face[h] }).first()
    }
    var found = true
    while (found) {
        found = false
        for (h in edgeList) if (origin[h] >= 0 && position(origin[h]) == position(target(h)) && canCollapse(h)) { collapseEdge(h); found = true }
    }
    // what is left along an edge that was not bevelled has no size: made part of the face on the side of it whose
    // corners are further out along it at both its ends, or cut across and each half made part of one
    for ((e, sliver) in along) if (!e.bevelled && edge[sliver] >= 0) {
        val round = faceEdges(sliver)
        val sideA = round.firstOrNull { face[twin(it)] == e.a }; val sideB = round.firstOrNull { face[twin(it)] == e.b }
        if (sideA == null || sideB == null) { (sideA ?: sideB)?.let { joinFaces(twin(it)) }; continue }
        fun far(v: Int) = (position(v) - e.from).dot(e.along)
        fun ends(h: Int) = listOf(origin[h], target(h)).sortedBy { far(it) }
        val (aFrom, aTo) = ends(sideA); val (bFrom, bTo) = ends(sideB)
        val aOutFrom = far(aFrom) < far(bFrom) - tolerance; val bOutFrom = far(bFrom) < far(aFrom) - tolerance
        val aOutTo = far(aTo) > far(bTo) + tolerance; val bOutTo = far(bTo) > far(aTo) + tolerance
        if (!aOutFrom && !aOutTo) { joinFaces(twin(sideB)); continue }
        if (!bOutFrom && !bOutTo) { joinFaces(twin(sideA)); continue }
        // between the two that are further in
        val x = round.first { origin[it] == if (aOutFrom) bFrom else aFrom }; val y = round.first { origin[it] == if (aOutTo) bTo else aTo }
        if (next[x] == y || next[y] == x) { joinFaces(twin(sideB)); continue }
        val cut = splitFace(x, y)
        for (part in listOf(face[cut], face[twin(cut)])) faceEdges(part).firstOrNull { face[twin(it)] == e.a || face[twin(it)] == e.b }?.let { joinFaces(twin(it)) }
    }
    // a corner at a vertex left where it was, between two edges that are not bevelled with one face between them, lies in that face
    for ((v, corner) in corners) {
        var again = true
        while (again && edge[corner] >= 0) {
            again = false
            val z = faceEdges(corner).firstOrNull { h ->
                (position(origin[h]) - was.getValue(v)).length <= tolerance && valence(origin[h]) == 2 && face[twin(h)] >= 0 && face[twin(h)] != corner && face[twin(h)] == face[twin(prev[h])]
            } ?: break
            val within = face[twin(z)]
            if (next[next[next[z]]] == z) joinFaces(listOf(within, corner))
            else { splitFace(prev[z], next[z]); joinFaces(listOf(within, face[z])); again = true }
        }
    }
    // a corner that comes to where the vertex was twice, between two lots of edges that are not bevelled, is two faces that meet there
    val parted = ArrayList<Int>()
    for ((v, corner) in corners) {
        while (edge[corner] >= 0) {
            val there = faceEdges(corner).filter { (position(origin[it]) - was.getValue(v)).length <= tolerance }
            if (there.size < 2 || origin[there[0]] == origin[there[1]] || next[there[0]] == there[1] || next[there[1]] == there[0]) break
            val cut = splitFace(there[0], there[1])
            if (!canCollapse(cut)) { joinFaces(cut); break }
            parted += face[twin(cut)]
            collapseEdge(cut)
        }
    }
    val strips = along.filter { (e, f) -> e.bevelled && edge[f] >= 0 }.map { it.second }.toMutableList()
    val at = (corners.values + parted).filter { edge[it] >= 0 }.toMutableList()
    if (segments > 1) {
        val whole = strips.toHashSet()
        val alongOf = along.filter { it.first.bevelled }.associate { it.second to it.first }
        val arcs = HashSet<Int>()
        for ((e, strip) in along) {
            if (!e.bevelled || edge[strip] < 0) continue
            val round = faceEdges(strip)
            val first = round.firstOrNull { face[twin(it)] == e.a } ?: continue
            val second = round.firstOrNull { face[twin(it)] == e.b } ?: continue
            val normalA = faceNormal(e.a).normalized; val normalB = faceNormal(e.b).normalized
            val bent = kotlin.math.acos(normalA.dot(normalB).coerceIn(-1.0, 1.0))
            if (bent < 1e-6) continue
            // on the arc across the face from a place on its first side to the one across from it on the second, s of the way
            fun arc(p: Vector3, q: Vector3, s: Double): Vector3 {
                val radius = (q - p).length / (2.0 * kotlin.math.sin(bent / 2.0))
                val out = if ((q - p).dot(normalA) < 0.0) 1.0 else -1.0
                val middle = p - normalA * (radius * out)
                val turned = (normalA * kotlin.math.sin((1.0 - s) * bent) + normalB * kotlin.math.sin(s * bent)) / kotlin.math.sin(bent)
                return middle + turned * (radius * out)
            }
            // an end of it, from the first side to the second: its vertices between, made on the arc where it is one edge still
            fun end(from: Int, until: Int, forward: Boolean): List<Int>? {
                val stretch = generateSequence(from) { next[it].takeIf { n -> n != until } }.toList()
                if (stretch.size == segments) return stretch.drop(1).map { origin[it] }.let { if (forward) it else it.reversed() }
                if (stretch.size != 1) return null
                val h = stretch[0]
                val p = position(if (forward) origin[h] else target(h)); val q = position(if (forward) target(h) else origin[h])
                val across = (q - p) - e.along * (q - p).dot(e.along)
                // what the end runs into: another bevelled edge, met in the plane between the two; a face, met in its plane; else the corner at the vertex
                val beyond = face[twin(h)]
                val plane = when {
                    beyond in whole -> alongOf[beyond]?.let { other ->
                        listOf(e.along + other.along, e.along - other.along).filter { it.length > 1e-6 }.map { it.normalized }.minByOrNull { kotlin.math.abs((q - p).dot(it)) }
                    }
                    beyond !in at -> faceNormal(beyond).normalized
                    else -> null
                }?.let { n -> (q - p).normalized.let { c -> n - c * n.dot(c) } }?.takeIf { it.length > 1e-6 && kotlin.math.abs(it.normalized.dot(e.along)) > 0.05 }?.normalized
                val made = (1 until segments).map { k ->
                    val s = k.toDouble() / segments
                    val on = arc(p, p + across, s)
                    val slid = if (plane != null) (p - on).dot(plane) / e.along.dot(plane) else (q - p).dot(e.along) * s
                    // h keeps the part towards where it goes: the new vertices come in the order it goes in
                    val part = if (forward) s else 1.0 - s
                    on + e.along * slid to part
                }.let { if (forward) it else it.reversed() }
                var done = 0.0
                val vertices = made.map { (place, part) ->
                    splitEdge(h, (part - done) / (1.0 - done)).also { position(it, place); done = part; arcs += it }
                }
                return if (forward) vertices else vertices.reversed()
            }
            val one = end(next[first], second, true) ?: continue
            val other = end(next[second], first, false) ?: continue
            val among = hashSetOf(strip)
            for (k in one.indices) chain(one[k], other[k], emptyList(), among)
            for (f in among) if (f != strip) strips += f
        }
        // the faces at the vertices whose sides are all such arcs
        for (corner in at.toList()) {
            val round = faceEdges(corner)
            val turns = round.indices.filter { origin[round[it]] !in arcs }
            if (turns.size >= 3 && round.size == turns.size * segments && turns.indices.all { (turns[(it + 1) % turns.size] - turns[it] + round.size) % round.size == segments }) {
                at += roundCorner(round[turns[0]], turns.size, segments).filter { it != corner }
            } else if (round.size > 4 && turns.size < round.size) {
                // one with other sides too: not left one face that is not flat, but a grid of quads between its sides where
                // it has an even number of edges, from a corner of it and with corners at its others where that fits, else
                // triangles about its middle
                val n = round.size
                if (n % 2 == 0 && turns.isNotEmpty()) {
                    val isTurn = BooleanArray(n).also { for (t in turns) it[t] = true }
                    val (start, span) = turns.firstNotNullOfOrNull { t -> (1 until n / 2).firstOrNull { m -> isTurn[(t + m) % n] && isTurn[(t + n / 2) % n] && isTurn[(t + n / 2 + m) % n] }?.let { t to it } }
                        ?: (turns[0] to (n / 4).coerceAtLeast(1))
                    at += coonsGrid(round[start], span, n / 2 - span).filter { it != corner }
                } else {
                    val places = round.map { position(origin[it]) }
                    val mean = places.fold(Vector3.ZERO) { m, p -> m + p } / n.toDouble()
                    val on = ballThrough(places)?.let { (middle, radius) -> (mean - middle).let { if (it.length < 1e-12) mean else middle + it.normalized * radius } } ?: mean
                    at += outgoing(poke(corner, on)).map { face[it] }.filter { it != corner }
                }
            }
        }
    }
    return strips.filter { edge[it] >= 0 }.distinct() to at.filter { edge[it] >= 0 }.distinct()
}

// the half-edges that leave v and w round a face of [among] that has both
internal fun HalfEdgeMesh.shared(v: Int, w: Int, among: Collection<Int>): Pair<Int, Int>? {
    for (h in outgoing(v)) if (face[h] in among) loop(h).firstOrNull { origin[it] == w }?.let { return h to it }
    return null
}

// an edge from v to w across the face of [among] they are both of, with a vertex on it at each of [points], from v on.
// Gives those vertices; the faces on its two sides are of among after
internal fun HalfEdgeMesh.chain(v: Int, w: Int, points: List<Vector3>, among: MutableSet<Int>): List<Int> {
    val (a, b) = shared(v, w, among) ?: error("no face with both vertex $v and vertex $w")
    val e = splitFace(a, b)
    among += face[e]; among += face[twin(e)]
    return points.mapIndexed { i, p -> splitEdge(e, 1.0 / (points.size - i + 1)).also { position(it, p) } }
}

// the face of c, whose rim from c on is m edges, k, m and k, cut into m by k quads: the vertex i along and j up, within it,
// put where [at] has it. Gives the quads
internal fun HalfEdgeMesh.gridFace(c: Int, m: Int, k: Int, at: (Int, Int) -> Vector3): List<Int> {
    val rim = loop(c).map { origin[it] }
    val n = rim.size
    require(n == 2 * (m + k)) { "a rim of ${2 * (m + k)} edges: this one has $n" }
    val among = hashSetOf(face[c])
    val grid = Array(m + 1) { IntArray(k + 1) { -1 } }
    for (i in 0..m) { grid[i][0] = rim[i]; grid[i][k] = rim[2 * m + k - i] }
    for (j in 0..k) { grid[m][j] = rim[m + j]; grid[0][j] = rim[(n - j) % n] }
    for (j in 1 until k) chain(grid[0][j], grid[m][j], (1 until m).map { at(it, j) }, among).forEachIndexed { i, v -> grid[i + 1][j] = v }
    for (j in 1..k) for (i in 1 until m) chain(grid[i][j - 1], grid[i][j], emptyList(), among)
    return among.toList()
}

// the middle and the radius of the ball nearest to going through all of [points], or null where they lie in a plane or nearly
internal fun ballThrough(points: List<Vector3>): Pair<Vector3, Double>? {
    val mean = points.fold(Vector3.ZERO) { m, p -> m + p } / points.size.toDouble()
    val size = points.maxOf { (it - mean).length }
    if (size < 1e-12) return null
    // for each point p from the mean, in lengths of size: 2 p.c + d = p.p, least squares for c and d
    val a = Array(4) { DoubleArray(5) }
    for (q in points) {
        val p = (q - mean) / size
        val row = doubleArrayOf(2.0 * p.x, 2.0 * p.y, 2.0 * p.z, 1.0, p.squaredLength)
        for (i in 0 until 4) for (j in 0 until 5) a[i][j] += row[i] * row[j]
    }
    for (i in 0 until 4) {
        val pivot = (i until 4).maxBy { kotlin.math.abs(a[it][i]) }
        if (kotlin.math.abs(a[pivot][i]) < 1e-9) return null
        val t = a[i]; a[i] = a[pivot]; a[pivot] = t
        for (r in 0 until 4) if (r != i) { val by = a[r][i] / a[i][i]; for (j in i until 5) a[r][j] -= by * a[i][j] }
    }
    val c = Vector3(a[0][4] / a[0][0], a[1][4] / a[1][1], a[2][4] / a[2][2])
    val square = a[3][4] / a[3][3] + c.squaredLength
    if (square <= 0.0 || square > 1e4) return null
    return mean + c * size to kotlin.math.sqrt(square) * size
}

// a face of [sides] sides of [segments] edges each, from the corner that c leaves, cut into quads and rounded: from each
// corner a grid of half the segments each way towards the middle, where they meet at a vertex, or with an odd number
// of segments at a face of as many sides with a row of quads between each two grids; on the ball through its rim.
// Gives the faces it is after
internal fun HalfEdgeMesh.roundCorner(c: Int, sides: Int, segments: Int): List<Int> {
    val half = segments / 2
    if (half == 0) return listOf(face[c])
    val round = loop(c)
    fun rim(k: Int, j: Int) = origin[round[(((k % sides) + sides) % sides * segments + j) % round.size]]
    val ball = ballThrough(round.map { position(origin[it]) })
    val around = ball?.first ?: Vector3.ZERO
    // a place with how far it is from the middle of the ball, which are found between those of the rim alike
    fun of(v: Int) = position(v).let { Vector4(it.x, it.y, it.z, (it - around).length) }
    fun between(a: Vector4, b: Vector4, t: Double) = a * (1.0 - t) + b * t
    fun place(p: Vector4) = if (ball == null) p.xyz else (p.xyz - around).let { if (it.length < 1e-12) p.xyz else around + it.normalized * p.w }
    val middle = round.fold(Vector4.ZERO) { m, h -> m + of(origin[h]) } / round.size.toDouble()
    // where the grid of each corner ends towards the middle: at the middle itself where the segments are even
    val tips = (0 until sides).map { k -> between(of(rim(k, 0)), middle, 2.0 * half / segments) }
    fun right(k: Int, b: Int) = between(of(rim(k, half)), tips[k], b.toDouble() / half)
    fun top(k: Int, a: Int) = between(of(rim(k - 1, segments - half)), tips[k], a.toDouble() / half)
    fun within(k: Int, a: Int, b: Int): Vector3 {
        val u = a.toDouble() / half; val v = b.toDouble() / half
        return place(of(rim(k, a)) * (1.0 - v) + top(k, a) * v + of(rim(k - 1, segments - b)) * (1.0 - u) + right(k, b) * u -
            (of(rim(k, 0)) * ((1.0 - u) * (1.0 - v)) + of(rim(k, half)) * (u * (1.0 - v)) + of(rim(k - 1, segments - half)) * ((1.0 - u) * v) + tips[k] * (u * v)))
    }
    val among = hashSetOf(face[c])
    val rights = (0 until sides).map { k -> (1 until half).map { place(right(k, it)) } }
    if (segments % 2 == 0) {
        val firstTwo = chain(rim(0, half), rim(1, half), rights[0] + place(middle) + rights[1].reversed(), among)
        val centre = firstTwo[half - 1]
        for (k in 2 until sides) chain(rim(k, half), centre, rights[k], among)
    } else {
        val firstTwo = chain(rim(0, half), rim(1, half), rights[0] + place(tips[0]) + place(tips[1]) + rights[1].reversed(), among)
        val tipOf = IntArray(sides)
        tipOf[0] = firstTwo[half - 1]; tipOf[1] = firstTwo[half]
        val rightOf = Array(sides) { IntArray(half + 1) }
        for (b in 1 until half) { rightOf[0][b] = firstTwo[b - 1]; rightOf[1][b] = firstTwo[firstTwo.size - b] }
        for (k in 2 until sides) {
            val made = chain(tipOf[k - 1], rim(k, half), listOf(place(tips[k])) + rights[k].reversed(), among)
            tipOf[k] = made[0]
            for (b in 1 until half) rightOf[k][b] = made[made.size - b]
        }
        chain(tipOf[sides - 1], tipOf[0], emptyList(), among)
        for (k in 0 until sides) {
            val before = (k + sides - 1) % sides
            val tops = chain(rim(before, segments - half), tipOf[k], (1 until half).map { place(top(k, it)) }, among)
            for (b in 1 until half) chain(rightOf[before][b], tops[b - 1], emptyList(), among)
        }
    }
    val made = among.toMutableSet()
    for (k in 0 until sides) {
        val from = outgoing(rim(k, 0)).firstOrNull { face[it] in among } ?: continue
        if (loop(from).size == 4 * half) made += gridFace(from, half, half) { a, b -> within(k, a, b) }
    }
    return made.toList()
}

/**
 * the hole of the rim that [h] is of closed with a grid of quads: a face made of it, [fillHole], and cut, by
 * [splitFace] across it and [splitEdge] of what that makes, into [span] quads along the side that begins
 * [offset] edges on from h, and as many across as the rest of the rim leaves for the sides next to it; the rim
 * is to be of an even number of edges, more than twice the span. The vertices within are put between those of
 * the rim, each as far between its four sides as it is in the grid, as Coons has it. If the span is not said,
 * a quarter of the rim. Gives the quads
 */
fun HalfEdgeMesh.fillHoleGrid(h: Int, span: Int? = null, offset: Int = 0): List<Int> {
    val rim = loop(h)
    val n = rim.size
    require(n % 2 == 0 && n >= 4) { "a rim of an even number of edges, four or more: this one has $n" }
    val m = span ?: (n / 4).coerceAtLeast(1)
    val k = n / 2 - m
    require(m >= 1 && k >= 1) { "a span of 1 to ${n / 2 - 1} edges" }
    fillHole(h)
    return coonsGrid(rim[((offset % n) + n) % n], m, k)
}

// the face of c cut into m by k quads, see [gridFace], the vertices within it each as far between its four sides as it is in the grid
internal fun HalfEdgeMesh.coonsGrid(c: Int, m: Int, k: Int): List<Int> {
    val at = loop(c).map { position(origin[it]) }
    val n = at.size
    fun bottom(i: Int) = at[i]
    fun top(i: Int) = at[2 * m + k - i]
    fun left(j: Int) = at[(n - j) % n]
    fun right(j: Int) = at[m + j]
    return gridFace(c, m, k) { i, j ->
        val u = i.toDouble() / m; val v = j.toDouble() / k
        bottom(i) * (1.0 - v) + top(i) * v + left(j) * (1.0 - u) + right(j) * u -
            (bottom(0) * ((1.0 - u) * (1.0 - v)) + bottom(m) * (u * (1.0 - v)) + top(0) * ((1.0 - u) * v) + top(m) * (u * v))
    }
}

/**
 * two rims joined by a quad from each edge of the one to an edge of the other, a tube between two holes: the
 * rims of the half-edges [a] and [b], matched the way round that makes the edges between them shortest, and
 * [twist] edges further round than that. Where the one has fewer edges than the other, its longest are split
 * until they have as many. With [segments] the tube is cut across into that many rings, by [loopCut]. Gives the
 * quads. Not of Euler's operators: it joins what was apart, or makes a handle
 */
fun HalfEdgeMesh.bridge(a: Int, b: Int, segments: Int = 1, twist: Int = 0): List<Int> {
    require(face[a] < 0 && face[b] < 0) { "two half-edges along rims" }
    require(b !in loop(a)) { "two rims, not one" }
    // as many edges on both: the longest edge of the one with fewer split, again and again
    fun length(h: Int) = (position(target(h)) - position(origin[h])).length
    while (loop(a).size != loop(b).size) splitEdge((if (loop(a).size < loop(b).size) loop(a) else loop(b)).maxBy { length(it) })
    val one = loop(a); val other = loop(b)
    val n = one.size
    // the vertex of the other rim for each of the one: the rims go round opposite ways as they face each other
    fun match(i: Int, turn: Int) = other[((turn - i) % n + n) % n]
    val turn = (0 until n).minBy { t -> (0 until n).sumOf { i -> (position(origin[one[i]]) - position(origin[match(i, t)])).squaredLength } } + twist
    val rungs = (0 until n).map { i -> addEdge(origin[one[i]], origin[match(i, turn)]) }
    val quads = (0 until n).map { i ->
        val up = rungs[(i + 1) % n]; val back = match(i + 1, turn); val down = twin(rungs[i])
        // the texture coordinates of the corners it shares with the faces at the two rims
        val coords = listOf(texCoord(next[twin(one[i])]), texCoord(twin(one[i])), texCoord(next[twin(back)]), texCoord(twin(back)))
        link(one[i], up); link(up, back); link(back, down); link(down, one[i])
        texCoord(one[i], coords[0]); texCoord(up, coords[1]); texCoord(back, coords[2]); texCoord(down, coords[3])
        addFace(one[i])
    }
    // what the cuts make comes after all there was
    val before = faces
    for (k in 1 until segments) loopCut(rungs[0], 1.0 / (segments - k + 1))
    return quads + (before until faces)
}

/** two faces of as many sides taken away and the holes joined by a tube, see [bridge]: a bar between them, or a tunnel through. Gives the quads */
fun HalfEdgeMesh.bridgeFaces(f: Int, g: Int): List<Int> {
    val a = edge[f]; val b = edge[g]
    deleteFace(f); deleteFace(g)
    return bridge(a, b)
}

/** whether the surface bulges out at a vertex: across each of its edges the one face lies behind the other */
fun HalfEdgeMesh.isConvexVertex(v: Int): Boolean = outgoing(v).all { h ->
    face[h] >= 0 && face[twin(h)] >= 0 && (faceMiddle(face[twin(h)]) - position(v)).dot(faceNormal(face[h]).normalized) < -1e-9
}

/**
 * the edges [which] cut off, each by a plane across it, [distance] behind its middle, facing the way the edge
 * does between its two faces: a [slice] for each. If not said, the edges at the vertices where the surface
 * bulges out, [isConvexVertex], as HEM_ChamferEdges of HE_Mesh does. Gives the faces where they were cut. Where
 * the surface bulges inwards, what comes of it is anyone's guess
 */
fun HalfEdgeMesh.chamferEdges(distance: Double, which: Collection<Int> = edgeList.filter { isConvexVertex(origin[it]) || isConvexVertex(target(it)) }): List<Int> {
    val planes = which.map { h ->
        val out = (faceNormal(face[h]).normalized + faceNormal(face[twin(h)]).normalized).normalized
        (position(origin[h]) + position(target(h))) * 0.5 - out * distance to -out
    }
    // one for those that are the same but for the last digits
    val different = planes.distinctBy { (at, n) -> listOf(n.x, n.y, n.z, at.dot(n)).map { kotlin.math.round(it / tolerance) } }
    for ((at, n) in different) slice(at, n)
    // a later cut may have taken the face of an earlier one and left another: they are those that lie in a plane
    return faceList.filter { f -> different.any { (at, n) -> faceVertices(f).all { kotlin.math.abs((position(it) - at).dot(n)) < tolerance * 10 } } }
}

/**
 * the corners at the vertices [which] cut off, [distance] along each of their edges, a face where each was: a
 * [splitEdge] of each of its edges, a [splitFace] across each face at it between those, and the triangles that
 * cuts off made one by [joinFaces], the vertex gone. Gives the new faces. The distance is to be less than half of
 * the shortest edge between two of them
 */
fun HalfEdgeMesh.chamferVertices(distance: Double, which: Collection<Int> = vertexList): List<Int> {
    for (v in which) for (h in outgoing(v)) splitEdge(h, distance / (position(target(h)) - position(v)).length)
    return which.flatMap { v ->
        val corners = outgoing(v).filter { face[it] >= 0 }.map { h -> splitFace(prev[h], next[h]); face[h] }
        joinFaces(corners)
    }
}

/**
 * a spike at each of the vertices [which]: its edges split, [chamfer] of the way along them, at the half once for
 * both their ends, each face at it cut across between those, by [splitFace], and the vertex moved out by
 * [distance] along the normals of the faces about it. Gives the faces of the spikes. As HEM_Crocodile of HE_Mesh
 * does
 */
fun HalfEdgeMesh.crocodile(distance: Double, chamfer: Double = 0.5, which: Collection<Int> = vertexList): List<Int> {
    if (chamfer == 0.5) {
        for (h in which.flatMap { v -> outgoing(v).map { it and 1.inv() } }.distinct()) splitEdge(h)
    } else {
        val to = which.flatMap { v -> outgoing(v).map { h -> h to position(v) * (1.0 - chamfer) + position(target(h)) * chamfer } }
        for ((h, p) in to) {
            val from = position(origin[h])
            position(splitEdge(h, (p - from).length / (position(target(h)) - from).length), p)
        }
    }
    val spikes = which.flatMap { v -> outgoing(v).filter { face[it] >= 0 }.map { h -> splitFace(prev[h], next[h]); face[h] } }
    val out = which.map { v -> outgoing(v).filter { face[it] >= 0 }.fold(Vector3.ZERO) { n, h -> n + faceNormal(face[h]) }.normalized }
    for ((i, v) in which.withIndex()) position(v, position(v) + out[i] * distance)
    return spikes
}

/**
 * the hole of the rim that [h] is of closed with triangles: a face made of it, [fillHole], cut into triangles and
 * those made even, [triangulate] and [beautify]. Gives the triangles
 */
fun HalfEdgeMesh.fillHoleTriangles(h: Int): List<Int> {
    val before = faces
    val filled = fillHole(h)
    triangulate(listOf(filled))
    val made = listOf(filled) + (before + 1 until faces)
    beautify(180.0, made)
    return made
}

/**
 * the edges [which] ripped open: the faces on the two sides of each no longer joined along it, each side with an
 * edge of its own there, and the vertices where two or more of them meet in a row as many vertices as there are
 * sides, so that the sides can be drawn apart; at the end of a row the vertex stays one. This is made anew for it:
 * its vertices, edges and faces have other numbers after, its faces in the order they were in
 */
fun HalfEdgeMesh.rip(which: Collection<Int>) {
    val ripped = which.map { it and 1.inv() }.toHashSet()
    val keptFaces = faceList
    val places = ArrayList<Vector3>(); val paint = ArrayList<org.openrndr.color.ColorRGBa>(); val sources = ArrayList<Int>()
    // the vertex each corner of each face is at now: one for each run of faces round a vertex that is not across a ripped edge or a rim from the next
    val at = HashMap<Int, Int>()
    for (v in vertexList) {
        val o = outgoing(v)
        // the face of each half-edge lies between it and the next round; so a run begins with a half-edge that is ripped or on a rim
        fun parts(k: Int) = (o[k] and 1.inv()) in ripped || isBoundary(o[k])
        val starts = o.indices.filter { parts(it) }
        if (starts.size <= 1) { places += position(v); paint += color(v); sources += v; for (h in o) if (face[h] >= 0) at[h] = places.size - 1; continue }
        for (s in starts) {
            places += position(v); paint += color(v); sources += v
            var k = s
            do { if (face[o[k]] >= 0) at[o[k]] = places.size - 1; k = (k + 1) % o.size } while (!parts(k))
        }
    }
    replaceBy(HalfEdgeMesh.of(places, keptFaces.map { f -> faceEdges(f).map { at.getValue(it) }.toIntArray() },
        texCoords?.let { keptFaces.map { f -> faceEdges(f).map { texCoord(it) } } }, keptFaces.map { groups[it] }, splitPinches = false, colors = paint.takeIf { colors != null }, layersOf = this, vertexOf = sources, faceOf = keptFaces))
}

/**
 * the rims welded where they lie together: the vertices on rims nearer each other than [distance] made one, so
 * that the edges between two such pairs are one edge with a face on both its sides. This is made anew for it: its
 * vertices, edges and faces have other numbers after, its faces in the order they were in. Gives how many vertices
 * were taken away
 */
fun HalfEdgeMesh.weldRims(distance: Double = tolerance): Int {
    val kept = vertexList
    val onRim = kept.filter { v -> isOnRim(v) }
    // each of them to the first of those near it: sorted into cells as large as the distance, each tried against the cells about its own
    val cell = { x: Double -> kotlin.math.floor(x / distance).toLong() }
    val cells = HashMap<Triple<Long, Long, Long>, MutableList<Int>>()
    val to = HashMap<Int, Int>()
    for (v in onRim) {
        val p = position(v)
        val x = cell(p.x); val y = cell(p.y); val z = cell(p.z)
        val near = (-1L..1L).firstNotNullOfOrNull { dx -> (-1L..1L).firstNotNullOfOrNull { dy -> (-1L..1L).firstNotNullOfOrNull { dz -> cells[Triple(x + dx, y + dy, z + dz)]?.firstOrNull { (position(it) - p).length < distance } } } }
        if (near != null) to[v] = near else cells.getOrPut(Triple(x, y, z)) { mutableListOf() } += v
    }
    if (to.isEmpty()) return 0
    val index = IntArray(vertices) { -1 }
    val stay = kept.filter { it !in to }
    for ((i, v) in stay.withIndex()) index[v] = i
    for ((v, w) in to) index[v] = index[w]
    val keptFaces = faceList
    val corners = keptFaces.map { f -> faceEdges(f).let { round -> round.filterIndexed { i, h -> index[origin[h]] != index[origin[round[(i + 1) % round.size]]] } } }
    val whole = corners.indices.filter { corners[it].map { h -> index[origin[h]] }.distinct().size >= 3 }
    replaceBy(HalfEdgeMesh.of(stay.map { position(it) }, whole.map { i -> corners[i].map { index[origin[it]] }.toIntArray() },
        texCoords?.let { whole.map { i -> corners[i].map { h -> texCoord(h) } } }, whole.map { groups[keptFaces[it]] }, colors = colors?.let { stay.map { v -> color(v) } }, layersOf = this, vertexOf = stay, faceOf = whole.map { keptFaces[it] }))
    return to.size
}

/**
 * the edges between faces that are nearly in one plane dissolved, those that turn from each other by less than
 * [degrees], see [dissolveEdges]: what is flat becomes few large faces, what is bent stays as it is. Gives the faces
 * that were made of two or more
 */
fun HalfEdgeMesh.dissolveFlat(degrees: Double = 1.0): List<Int> {
    val least = kotlin.math.cos(radians(degrees))
    val flat = edgeList.filter { h -> face[h] >= 0 && face[twin(h)] >= 0 && faceNormal(face[h]).normalized.dot(faceNormal(face[twin(h)]).normalized) >= least }
    return dissolveEdges(flat)
}

