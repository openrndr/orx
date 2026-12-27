package org.openrndr.extra.mesh.halfedge

import org.openrndr.color.ColorRGBa
import org.openrndr.color.Linearity
import org.openrndr.math.Vector2
import org.openrndr.math.Vector3
import org.openrndr.extra.mesh.csg.CsgPlane
import org.openrndr.extra.mesh.csg.CsgPolygon
import org.openrndr.extra.mesh.csg.CsgVertex
import org.openrndr.extra.mesh.csg.Solid
import org.openrndr.extra.mesh.csg.closed

/*
 * Cutting a [HalfEdgeMesh]: by planes, by a knife, and along another mesh; the union, the difference and the intersection of two by the constructive solid geometry of orx-mesh
 */

/**
 * every face that the plane through [at] that faces along [normal] goes through cut in two along it, nothing taken away:
 * a [splitEdge] of every edge through the plane and a [splitFace] of every face through it between those, faces that
 * bulge inwards made triangles before; vertices within [snap] of it taken as in it, so that it makes no sliver beside
 * one. Gives how far each vertex is before the plane, 0 for those in it, as [slice] and [grooves] go on with
 */
fun HalfEdgeMesh.split(at: Vector3, normal: Vector3, snap: Double = tolerance): (Int) -> Double {
    val old = vertices
    val height = DoubleArray(old) { v -> (position(v) - at).dot(normal).let { if (kotlin.math.abs(it) < snap) 0.0 else it } }
    fun side(v: Int) = if (v < old) height[v] else 0.0
    fun through(f: Int) = faceVertices(f).let { vs -> vs.any { side(it) > 0.0 } && vs.any { side(it) < 0.0 } }
    triangulate(faceList.filter { through(it) && !isConvex(it) })
    for (h in edgeList) {
        val a = side(origin[h]); val b = side(target(h))
        if (a * b < 0.0) splitEdge(h, a / (a - b))
    }
    for (f in faceList) if (through(f)) {
        val on = faceEdges(f).filter { side(origin[it]) == 0.0 }
        if (on.size == 2 && next[on[0]] != on[1] && next[on[1]] != on[0]) splitFace(on[0], on[1])
    }
    return ::side
}

/**
 * grooves let into the surface, panel lines: for each of [planes], a point and the way it faces, the faces cut along two
 * planes [width] apart about it, see [split], and the strip of faces between them, of those [where] takes, pushed
 * [depth] in, all the strips as one region, so that grooves that cross meet in one, see [extrude]. Gives the faces of
 * the strips at the bottom of the grooves
 */
fun HalfEdgeMesh.grooves(planes: List<Pair<Vector3, Vector3>>, width: Double, depth: Double, where: (Int) -> Boolean = { true }): List<Int> {
    val half = width / 2.0
    val units = planes.map { (at, n) -> at to n.normalized }
    // a vertex within a millimetre of a side of a groove taken as on it, so that the groove makes no sliver beside it
    val snap = minOf(1e-3, width / 10.0)
    for ((at, n) in units) for (off in listOf(-half, half)) split(at + n * off, n, snap)
    val region = faceList.filter { f ->
        val vs = faceVertices(f)
        // of those that cross the plane, not those that lie along it, as the walls of plates raised beside it
        units.any { (at, n) -> vs.all { kotlin.math.abs((position(it) - at).dot(n)) <= half + snap } && kotlin.math.abs(faceNormal(f).normalized.dot(n)) < 0.6 } && where(f)
    }
    if (region.isEmpty()) return emptyList()
    // slivers the cuts left, two millimetres thin or a twentieth of the groove or less, taken out before the push, as
    // pushed in as far as the groove is deep a face so thin turns over where the planes about it meet
    val was = tolerance
    tolerance = minOf(2e-3, width / 20.0)
    removeDegenerate()
    tolerance = was
    val regionNow = region.filter { edge[it] >= 0 }
    extrude(regionNow, -depth, even = true)
    // what the push left of no size, half a millimetre or less, where a groove passes a vertex or a sharp edge, taken
    // out, the vertices of them made one
    tolerance = minOf(5e-4, width / 50.0)
    removeDegenerate()
    tolerance = was
    return regionNow.filter { edge[it] >= 0 }
}

/**
 * plates raised from the surface, armour: the faces cut along two planes [joint] apart about each of [planes], a point
 * and the way it faces, see [split], and of the faces [where] takes, those outside every joint, each stretch of them
 * joined across edges a plate, raised [depth] out by the planes of its faces, its own walls about it, see [extrude]; the
 * joints left where they are, between the plates, and where the plates stop, at the edge of what is taken, they stand
 * proud of what is not. Without planes all that is taken one plate. Gives the plates, each its faces
 */
fun HalfEdgeMesh.plates(planes: List<Pair<Vector3, Vector3>>, joint: Double, depth: Double, where: (Int) -> Boolean = { true }): List<List<Int>> {
    val half = joint / 2.0
    val units = planes.map { (at, n) -> at to n.normalized }
    val snap = minOf(1e-3, joint / 10.0)
    for ((at, n) in units) for (off in listOf(-half, half)) split(at + n * off, n, snap)
    fun inJoint(f: Int): Boolean {
        val vs = faceVertices(f)
        return units.any { (at, n) -> vs.all { kotlin.math.abs((position(it) - at).dot(n)) <= half + snap } && kotlin.math.abs(faceNormal(f).normalized.dot(n)) < 0.6 }
    }
    val taken = faceList.filter { !inJoint(it) && where(it) }.toHashSet()
    // each stretch of them, joined across edges, a plate
    val left = HashSet(taken); val stretches = ArrayList<List<Int>>()
    while (left.isNotEmpty()) {
        val first = left.first(); left.remove(first)
        val stretch = ArrayList<Int>(); val todo = ArrayDeque(listOf(first))
        while (todo.isNotEmpty()) {
            val f = todo.removeFirst(); stretch += f
            for (h in faceEdges(f)) { val g = face[twin(h)]; if (g >= 0 && left.remove(g)) todo += g }
        }
        stretches += stretch
    }
    for (stretch in stretches) extrude(stretch, depth, even = true)
    val was = tolerance
    tolerance = minOf(5e-4, joint / 50.0)
    removeDegenerate()
    tolerance = was
    return stretches.map { st -> st.filter { edge[it] >= 0 } }
}

/**
 * a detail stamped into the surface, a hatch, a vent, a boss: [outline], a closed loop of places, cut into the faces
 * under it with the knife held along [along], into the surface, see [knife], those faces within it that face the knife,
 * within [reach] of the loop's plane, made smaller by [inset] within its edge where it is more than nothing, a frame
 * about them, see [insetRegion], and pushed [depth] out by the planes of their faces, in where it is less than nothing,
 * see [extrude]. Gives those faces
 */
fun HalfEdgeMesh.stamp(outline: List<Vector3>, along: Vector3, depth: Double, inset: Double = 0.0, reach: Double = 0.5): List<Int> {
    val down = along.normalized
    knife(outline + outline.first(), down, frontOnly = true)
    // the loop and the middles of faces seen along the knife, on a plane square to it
    val e1 = (if (kotlin.math.abs(down.y) < 0.9) down.cross(Vector3.UNIT_Y) else down.cross(Vector3.UNIT_X)).normalized
    val e2 = down.cross(e1)
    val loop = outline.map { org.openrndr.math.Vector2(it.dot(e1), it.dot(e2)) }
    val level = outline.sumOf { it.dot(down) } / outline.size
    fun inside(p: org.openrndr.math.Vector2): Boolean {
        var odd = false
        for (i in loop.indices) {
            val a = loop[i]; val b = loop[(i + 1) % loop.size]
            if ((a.y > p.y) != (b.y > p.y) && p.x < a.x + (p.y - a.y) / (b.y - a.y) * (b.x - a.x)) odd = !odd
        }
        return odd
    }
    val region = faceList.filter { f ->
        if (faceNormal(f).normalized.dot(down) > -0.3) return@filter false
        val vs = faceVertices(f)
        // a place on the face: its middle, or of one of many sides the middle of its largest triangle
        val c = if (vs.size <= 4) vs.fold(Vector3.ZERO) { m, v -> m + position(v) } / vs.size.toDouble()
            else faceTriangles(f).maxByOrNull { (a, b, d) -> (position(b) - position(a)).cross(position(d) - position(a)).length }
                ?.let { (a, b, d) -> (position(a) + position(b) + position(d)) / 3.0 } ?: return@filter false
        kotlin.math.abs(c.dot(down) - level) <= reach && inside(org.openrndr.math.Vector2(c.dot(e1), c.dot(e2)))
    }
    if (region.isEmpty()) return emptyList()
    if (inset > 0.0) insetRegion(region, inset)
    if (depth != 0.0) extrude(region, depth, even = true)
    val was = tolerance
    tolerance = 5e-4
    removeDegenerate()
    tolerance = was
    return region.filter { edge[it] >= 0 }
}

/**
 * what is behind the plane through [at] that faces along [normal] cut off: a [splitEdge] of every edge through the
 * plane, a [splitFace] of every face through it between those, faces that bulge inwards made triangles before,
 * a [deleteFace] of every face behind it, and with [cap] the holes that leaves closed by [fillHole]. Gives those
 * caps; the vertices left that are in the plane are put in [inPlane] where there is one
 */
fun HalfEdgeMesh.slice(at: Vector3, normal: Vector3, cap: Boolean = true, inPlane: MutableSet<Int>? = null): List<Int> {
    val side = split(at, normal)
    for (f in faceList) if (faceVertices(f).any { side(it) < 0.0 }) deleteFace(f)
    if (inPlane != null) for (v in vertexList) if (side(v) == 0.0) inPlane += v
    if (!cap) return emptyList()
    return (0 until halfEdges).mapNotNull { h -> if (origin[h] >= 0 && face[h] < 0 && loop(h).all { side(origin[it]) == 0.0 }) fillHole(h) else null }
}

/**
 * a cut with a knife along the line through [points], held along [along]: through every face under the line,
 * and only as far as the line goes, so that it may turn and end within a face. For each stretch of it the faces
 * that the plane of the stretch and the knife goes through are cut where the stretch is over them: a vertex
 * where it crosses an edge, [splitEdge]; an edge across the face between two such, [splitFace]; and where it
 * ends within the face an edge in to its end, [splitVertex], from which the next stretch goes on. With
 * [frontOnly] only the faces that face the knife. Gives the edges made, as half-edges. What of the line lies
 * within a face and comes to none of its edges is cut too: where it goes round, as a face cut out, [cutFace], and
 * otherwise with an edge to it from the vertex of the face that sees it nearest, which is not of the line
 */
fun HalfEdgeMesh.knife(points: List<Vector3>, along: Vector3, frontOnly: Boolean = true): List<Int> {
    val made = mutableListOf<Int>()
    val down = along.normalized
    val near = tolerance * 0.1
    val loose = mutableListOf<Pair<Vector3, Vector3>>()
    val under = faceList.filter { !frontOnly || faceNormal(it).dot(down) < 0.0 }.toMutableList()
    for ((from, end) in points.zipWithNext()) {
        // the way of the stretch across the knife, and the plane of both
        val way = (end - from).let { it - down * it.dot(down) }
        val length = way.length
        if (length < near) continue
        val dir = way / length
        val across = dir.cross(down)
        for (f in under.toList()) if (edge[f] >= 0) under += cutCell(f, near, { p -> (p - from).dot(across) }, { p -> (p - from).dot(dir) }, listOf(0.0 to length), made, loose)
    }
    settle(under, loose, near, made, attach = true)
    return made
}

// whether a place in the plane of a face is within it: a line from it goes out through its outline an odd number of times
internal fun HalfEdgeMesh.within(cell: Int, place: Vector3): Boolean {
    val n = faceNormal(cell).normalized
    val u = (if (kotlin.math.abs(n.x) < 0.9) Vector3.UNIT_X else Vector3.UNIT_Y).cross(n).normalized
    val v = n.cross(u)
    val x = place.dot(u); val y = place.dot(v)
    return faceEdges(cell).count { h ->
        val a = position(origin[h]); val b = position(target(h))
        val ay = a.dot(v) - y; val by = b.dot(v) - y
        (ay > 0.0) != (by > 0.0) && a.dot(u) + (b.dot(u) - a.dot(u)) * (ay / (ay - by)) > x
    } % 2 == 1
}

// an edge in the face of [cells] that the middle between [start] and [stop] is in, from the one to the other: across
// it between two vertices of it, [splitFace], or in to an end within it, [splitVertex]; a vertex is put on an edge
// an end is on. What is cut off is added to cells and the edge to [made]. False where both ends are within the face,
// joined to nothing, and nothing is done
internal fun HalfEdgeMesh.cutBetween(cells: MutableList<Int>, start: Vector3, stop: Vector3, near: Double, made: MutableList<Int>): Boolean {
    val middle = (start + stop) * 0.5
    val cell = cells.firstOrNull { edge[it] >= 0 && kotlin.math.abs((middle - position(origin[edge[it]])).dot(faceNormal(it).normalized)) < near * 1000 && within(it, middle) } ?: return true
    // a vertex of the face at a place: one that is there, or one put on the edge the place is on, or none within the face
    fun vertex(place: Vector3): Int? {
        faceEdges(cell).firstOrNull { (position(origin[it]) - place).length < near * 10 }?.let { return origin[it] }
        val on = faceEdges(cell).firstOrNull { h ->
            val a = position(origin[h]); val b = position(target(h))
            (b - a).cross(place - a).length < near * 10 * (b - a).length && (place - a).dot(b - a) > 0.0 && (place - b).dot(a - b) > 0.0
        } ?: return null
        val a = position(origin[on])
        return splitEdge(on, (place - a).length / (position(target(on)) - a).length).also { position(it, place) }
    }
    // of the half-edges of the face that leave a vertex, the one whose corner opens towards a place: a vertex an edge goes in from is on its outline twice
    fun leaving(v: Int, toward: Vector3): Int {
        val n = faceNormal(cell)
        fun turn(a: Vector3, b: Vector3) = a.cross(b).dot(n)
        val all = faceEdges(cell).filter { origin[it] == v }
        return all.firstOrNull { h ->
            val o = position(v); val after = position(target(h)) - o; val before = position(origin[prev[h]]) - o; val to = toward - o
            if (turn(after, before) > 0.0) turn(after, to) >= 0.0 && turn(to, before) >= 0.0 else !(turn(before, to) > 0.0 && turn(to, after) > 0.0)
        } ?: all.first()
    }
    val a = vertex(start); val b = vertex(stop)
    if (a != null && b != null) {
        val ha = leaving(a, stop); val hb = leaving(b, start)
        if (a != b && ha != hb && next[ha] != hb && next[hb] != ha && target(ha) != b && target(hb) != a) made += splitFace(ha, hb).also { cells += face[twin(it)] }
    } else if (a != null || b != null) {
        val known = a ?: b!!; val inside = if (a != null) stop else start
        val h = leaving(known, inside)
        val coord = texCoordAt(cell, inside)
        made += splitVertex(h, h).also { position(target(it), inside); for (o in outgoing(target(it))) texCoord(o, coord) }
    } else return false
    return true
}

// a face cut where a plane goes through it, [side] how far a place is from the plane and [far] how far along the
// line of the two, within the [stretches] of that line only. Gives the faces cut off it; the edges go to [made],
// and the stretches that are joined to nothing, each from where to where, to [loose] where there is one
internal fun HalfEdgeMesh.cutCell(f: Int, near: Double, side: (Vector3) -> Double, far: (Vector3) -> Double, stretches: List<Pair<Double, Double>>, made: MutableList<Int>, loose: MutableList<Pair<Vector3, Vector3>>?): List<Int> {
    fun flat(p: Vector3) = side(p).let { if (kotlin.math.abs(it) < near) 0.0 else it }
    // where the plane goes through the outline of the face: at a vertex in it, or between two on either side of it
    val through = mutableListOf<Vector3>()
    for (h in faceEdges(f)) {
        val p = position(origin[h]); val q = position(target(h)); val a = flat(p); val b = flat(q)
        if (a == 0.0) through += p else if (a * b < 0.0) through += p + (q - p) * (a / (a - b))
    }
    val ends = through.distinctBy { kotlin.math.round(far(it) / near) }.sortedBy { far(it) }
    // the face and what has been cut off it
    val cells = mutableListOf(f)
    for ((p, q) in ends.zipWithNext()) for ((from, to) in stretches) {
        val lo = kotlin.math.max(far(p), from); val hi = kotlin.math.min(far(q), to)
        if (hi - lo < near) continue
        fun at(s: Double) = p + (q - p) * ((s - far(p)) / (far(q) - far(p)))
        if (!within(f, at((lo + hi) / 2.0)) && cells.none { edge[it] >= 0 && within(it, at((lo + hi) / 2.0)) }) continue
        if (!cutBetween(cells, at(lo), at(hi), near, made)) loose?.add(at(lo) to at(hi))
    }
    return cells.drop(1)
}

// the stretches of a cut that were joined to nothing when they were made, [left], each from where to where, in the
// faces [cells]: those that have something to be joined to by now are cut, as long as there are such; what then goes
// round within a face is cut out of it as a face; and what is left, when [attach], is joined to the vertex of its face
// that sees it nearest and cut then
internal fun HalfEdgeMesh.settle(cells: MutableList<Int>, left: MutableList<Pair<Vector3, Vector3>>, near: Double, made: MutableList<Int>, attach: Boolean) {
    fun joinable() {
        var found = true
        while (found) { found = false; val it = left.iterator(); while (it.hasNext()) { val (a, b) = it.next(); if (cutBetween(cells, a, b, near, made)) { it.remove(); found = true } } }
    }
    joinable()
    val open = mutableListOf<List<Pair<Vector3, Vector3>>>()
    while (left.isNotEmpty()) {
        // end to end from one of them, as far as it goes
        val chain = mutableListOf(left.removeAt(0))
        var grew = true
        while (grew && (chain.last().second - chain[0].first).length > near * 100) {
            grew = false
            val end = chain.last().second
            val i = left.indices.minByOrNull { kotlin.math.min((left[it].first - end).length, (left[it].second - end).length) } ?: break
            val (a, b) = left[i]
            if (kotlin.math.min((a - end).length, (b - end).length) > near * 100) break
            left.removeAt(i); chain += if ((a - end).length <= (b - end).length) a to b else b to a; grew = true
        }
        val round = (chain.last().second - chain[0].first).length <= near * 100 && chain.size >= 3
        if (!round) { open += chain; continue }
        val outline = chain.map { it.first }
        val middle = (outline[0] + outline[1]) * 0.5
        val cell = cells.firstOrNull { edge[it] >= 0 && kotlin.math.abs((middle - position(origin[edge[it]])).dot(faceNormal(it).normalized)) < near * 1000 && within(it, middle) } ?: continue
        val turn = outline.indices.fold(Vector3.ZERO) { m, i -> m + outline[i].cross(outline[(i + 1) % outline.size]) }.dot(faceNormal(cell))
        cells += cutFace(cell, if (turn > 0.0) outline else outline.reversed())
    }
    if (!attach) return
    for (chain in open) {
        val middle = (chain[0].first + chain[0].second) * 0.5
        val cell = cells.firstOrNull { edge[it] >= 0 && kotlin.math.abs((middle - position(origin[edge[it]])).dot(faceNormal(it).normalized)) < near * 1000 && within(it, middle) } ?: continue
        val points = listOf(chain[0].first) + chain.map { it.second }
        val (from, first) = seeing(cell, points, closed = false) ?: continue
        val coord = texCoordAt(cell, points[first])
        splitVertex(from, from).also { position(target(it), points[first]); for (o in outgoing(target(it))) texCoord(o, coord) }
        left += chain
        joinable()
        left.clear()
    }
}

/**
 * this cut along where the surface of [other] goes through it: every face of this along its lines with the
 * faces of other, as far as each of those reaches. Edges across faces, edges in to where a line ends within a
 * face, and, where the lines go round within a face and touch nothing of it, a face cut out there, [cutFace].
 * For [trimmedUnder]; faces that lie in one plane with a face of other are not cut by it. The faces of this
 * are sorted into a grid, so that each face of other is tried against those near it only
 */
internal fun HalfEdgeMesh.cutAlong(other: HalfEdgeMesh) {
    val near = tolerance
    val made = mutableListOf<Int>()
    // each face of this with what is cut off it, and the stretches not yet joined to anything of it
    val parts = faceList.associateWith { mutableListOf(it) }
    val loose = parts.keys.associateWith { mutableListOf<Pair<Vector3, Vector3>>() }
    fun box(m: HalfEdgeMesh, f: Int) = m.faceVertices(f).map { m.position(it) }.let { ps ->
        Vector3(ps.minOf { it.x }, ps.minOf { it.y }, ps.minOf { it.z }) to Vector3(ps.maxOf { it.x }, ps.maxOf { it.y }, ps.maxOf { it.z })
    }
    val boxes = parts.keys.associateWith { box(this, it) }
    val others = other.faceList.associateWith { box(other, it) }
    // cells about as large as the faces of other are across; a face over very many of them is tried against all
    val size = (others.values.sumOf { (l, h) -> maxOf(h.x - l.x, h.y - l.y, h.z - l.z) } / others.size.coerceAtLeast(1)).coerceAtLeast(near * 100)
    fun cell(x: Double) = kotlin.math.floor(x / size).toLong()
    fun key(x: Long, y: Long, z: Long) = (x * 73856093L) xor (y * 19349663L) xor (z * 83492791L)
    val grid = HashMap<Long, MutableList<Int>>()
    val everywhere = mutableListOf<Int>()
    for ((f, b) in boxes) {
        val (l, h) = b
        val xs = cell(l.x - near)..cell(h.x + near); val ys = cell(l.y - near)..cell(h.y + near); val zs = cell(l.z - near)..cell(h.z + near)
        if ((xs.last - xs.first + 1) * (ys.last - ys.first + 1) * (zs.last - zs.first + 1) > 4096) { everywhere += f; continue }
        for (x in xs) for (y in ys) for (z in zs) grid.getOrPut(key(x, y, z)) { mutableListOf() } += f
    }
    for ((g, gbox) in others) {
        val (low, high) = gbox
        val across = other.faceNormal(g).normalized
        val on = other.position(other.origin[other.edge[g]])
        val nearby = HashSet<Int>(everywhere)
        for (x in cell(low.x)..cell(high.x)) for (y in cell(low.y)..cell(high.y)) for (z in cell(low.z)..cell(high.z)) grid[key(x, y, z)]?.let { nearby += it }
        for (f in nearby) {
            val cells = parts.getValue(f)
            val (l, h) = boxes.getValue(f)
            if (l.x > high.x + near || h.x < low.x - near || l.y > high.y + near || h.y < low.y - near || l.z > high.z + near || h.z < low.z - near) continue
            val first = cells.firstOrNull { edge[it] >= 0 } ?: continue
            val n = faceNormal(first).normalized
            val line = n.cross(across)
            if (line.length < 1e-9) continue
            val dir = line.normalized
            val at = position(origin[edge[first]])
            // as far along the line as the face of other reaches: between where its outline goes through the plane of this face, two by two
            val through = other.faceEdges(g).mapNotNull { e ->
                val p = other.position(other.origin[e]); val q = other.position(other.target(e))
                val a = (p - at).dot(n); val b = (q - at).dot(n)
                if (a * b < 0.0) (p + (q - p) * (a / (a - b))).dot(dir) else null
            }.sorted()
            val stretches = through.chunked(2).filter { it.size == 2 && it[1] - it[0] > near }.map { it[0] to it[1] }
            if (stretches.isEmpty()) continue
            for (cell in cells.toList()) if (edge[cell] >= 0) cells += cutCell(cell, near, { p -> (p - on).dot(across) }, { p -> p.dot(dir) }, stretches, made, loose.getValue(f))
        }
    }
    for ((f, cells) in parts) settle(cells, loose.getValue(f), near, made, attach = false)
}

/**
 * this without what of it is under [other]: cut along where the surface of other goes through it, see [cutAlong],
 * and of its faces those kept over which, the way [up] points, other is not. For skins that are open, as two folds
 * of a roof that go through one another, which [union] does not take: each trimmed under the other, what is left of
 * the two is what is seen of them from above, and they meet along one line. A new mesh, with the groups of its
 * faces, a face that was cut in two both of its group, and its texture coordinates. Where the cut leaves no sound
 * surface, other is moved a little and it is done again, a few times
 */
fun HalfEdgeMesh.trimmedUnder(other: HalfEdgeMesh, up: Vector3 = Vector3.UNIT_Y): HalfEdgeMesh {
    val way = up.normalized
    fun once(second: HalfEdgeMesh): HalfEdgeMesh {
        val cut = copy()
        cut.cutAlong(second)
        val over = second.index()
        val at = HashMap<Int, Int>()
        val positions = ArrayList<Vector3>(); val polygons = ArrayList<IntArray>(); val coords = ArrayList<List<Vector2>>(); val groupOf = ArrayList<Int>()
        for (f in cut.faceList) {
            // a place well within the face: the middle of the largest of the triangles it is of, as a small one may lie along the cut
            var middle: Vector3? = null; var largest = -1.0
            cut.ears(f) { x, y, z ->
                val p = cut.position(cut.origin[x]); val q = cut.position(cut.origin[y]); val r = cut.position(cut.origin[z])
                val area = (q - p).cross(r - p).length
                if (area > largest) { largest = area; middle = (p + q + r) / 3.0 }
            }
            val from = middle ?: continue
            if (over.raycast(from + way * (tolerance * 10), way) != null) continue
            val round = cut.faceEdges(f)
            polygons += IntArray(round.size) { k -> at.getOrPut(cut.origin[round[k]]) { positions.size.also { positions += cut.position(cut.origin[round[k]]) } } }
            coords += round.map { cut.texCoord(it) }
            groupOf += cut.groups[f]
        }
        return HalfEdgeMesh.of(positions, polygons, coords.takeIf { texCoords != null }, groupOf).also { it.tolerance = tolerance }
    }
    var second = other
    for (again in 0..4) {
        val made = runCatching { once(second) }.getOrNull()
        if (made != null && made.check() == null) return made
        second = other.copy()
        val by = Vector3(0.5773, 0.2113, 0.7887) * (tolerance * 20.0 * (again + 1))
        for (v in second.vertexList) second.position(v, second.position(v) + by)
    }
    error("the two surfaces do not go through each other cleanly, also with one of them moved a little")
}

/**
 * the face [face] of [mesh] that a polygon of [toSolid] was made of, its [CsgPolygon.shared]: of the group of that
 * face, and of its colors and layers, which [HalfEdgeMesh.ofSolid] takes from it as long as the mesh is as it was
 */
class SolidFace(val mesh: HalfEdgeMesh, val face: Int) {
    val group get() = mesh.groups[face]
}

/**
 * this as a solid of the constructive solid geometry of orx-mesh: each face a polygon of it, or where it bulges
 * inwards, has holes or is not flat its triangles, see [faceTriangles], with the texture coordinates of its corners and
 * the face they are of, a [SolidFace], as their [CsgPolygon.shared]
 */
fun HalfEdgeMesh.toSolid(): Solid {
    val polygons = ArrayList<CsgPolygon>()
    fun polygon(corners: List<Int>, f: Int) {
        val at = corners.map { position(origin[it]) }
        val plane = (1 until at.size - 1).firstNotNullOfOrNull { CsgPlane.through(at[0], at[it], at[it + 1]) } ?: return
        polygons += CsgPolygon(corners.indices.map { CsgVertex(at[it], plane.normal, texCoord(corners[it])) }, plane, SolidFace(this, f))
    }
    for (f in faceList) {
        val round = faceEdges(f)
        val normal = faceNormal(f)
        val middle = faceMiddle(f)
        val flat = normal.squaredLength > 0.0 && round.all { kotlin.math.abs(normal.normalized.dot(position(origin[it]) - middle)) <= tolerance }
        if (round.size == 3 || (flat && round.none { isBridge(it) } && isConvex(f))) polygon(round, f)
        else ears(f) { a, b, c -> polygon(listOf(a, b, c), f) }
    }
    return Solid(polygons)
}

/**
 * a solid of the constructive solid geometry of orx-mesh as a half-edge mesh, closed first within [epsilon], see
 * [org.openrndr.extra.mesh.csg.closed], so that the corners of its polygons at one place are one vertex: each polygon
 * a face, with the texture coordinates of its corners. Of a polygon whose [CsgPolygon.shared] is a [SolidFace], as
 * those of [toSolid] are, the face has the group and the layers for faces of that face, and each of its corners the
 * color and the layers for vertices that face has at its place; a vertex the mean of those of its corners, of the
 * faces of meshes with colors or with that layer only, as where two meshes meet; white and 0 where there are none.
 * Of one whose shared is a number, the face has that as its group.
 *
 * With [joined] the faces cut from one polygon of [toSolid], those with the same [SolidFace], are made one again where
 * they are next to each other, see [joinFaces], and a vertex left with two edges along one line taken out of them,
 * so that a flat face that a boolean cut into slivers comes back whole, less what was cut away
 */
fun HalfEdgeMesh.Companion.ofSolid(solid: Solid, epsilon: Double = 1e-5, joined: Boolean = true): HalfEdgeMesh {
    val closed = solid.closed(epsilon)
    val index = HashMap<Vector3, Int>()
    val positions = ArrayList<Vector3>()
    val polygons = closed.polygons.map { p ->
        IntArray(p.vertices.size) { k -> index.getOrPut(p.vertices[k].position) { positions.size.also { _ -> positions += p.vertices[k].position } } }
    }
    val from = closed.polygons.map { it.shared as? SolidFace }
    // each corner what its face has at its place
    val made = List(positions.size) { ArrayList<MadeOf>() }
    for ((p, s) in from.withIndex()) if (s != null && (s.mesh.colors != null || s.mesh.layers.values.any { it.of == Elements.VERTICES })) {
        for ((k, corner) in closed.polygons[p].vertices.withIndex()) s.mesh.weightsOnFace(s.face, corner.position).let { (at, weights) -> made[polygons[p][k]] += MadeOf(s.mesh, at, weights) }
    }
    val (colors, layers) = carried(made, from.map { s -> s?.let { it.mesh to it.face } })
    val mesh = of(positions, polygons, closed.polygons.map { p -> p.vertices.map { it.texCoord } }, closed.polygons.mapIndexed { p, it -> from[p]?.group ?: (it.shared as? Int) ?: 0 },
        colors = colors, layersOf = layers, vertexOf = positions.indices.toList(), faceOf = polygons.indices.toList())
    if (joined) mesh.joinPieces(from, epsilon)
    return mesh
}

// the faces of each polygon [from] names, face for face, made one, and the vertices that leaves on a straight edge
// between two faces, within [epsilon] of the line through their neighbours, taken out of it
private fun HalfEdgeMesh.joinPieces(from: List<SolidFace?>, epsilon: Double) {
    val pieces = from.indices.filter { from[it] != null }.groupBy { from[it]!! }.values.filter { it.size > 1 }
    if (pieces.isEmpty()) return
    val touched = pieces.flatten().flatMap { f -> faceEdges(f).map { origin[it] } }.distinct()
    for (piece in pieces) joinFaces(piece)
    for (v in touched) {
        val o = if (out[v] >= 0) outgoing(v) else continue
        if (o.size != 2) continue
        val a = position(target(o[0])) - position(v)
        val b = position(target(o[1])) - position(v)
        if (a.cross(b).length <= epsilon * (a.length + b.length) && a.dot(b) < 0.0) dissolveBetween(v)
    }
}

// of what a vertex of a mesh made anew of others is made: the vertices [at] of [mesh], by so much each
internal class MadeOf(val mesh: HalfEdgeMesh, val at: IntArray, val weights: DoubleArray)

/*
 * the colors and the layers of a mesh made anew of others, for HalfEdgeMesh.of with its vertexOf and faceOf as they
 * come: each vertex the mean of what those it is made of, [vertices], have, of meshes with colors or with that layer
 * only, white and 0 where there are none; each face the layers for faces of the face it is made of, [faces]
 */
internal fun carried(vertices: List<List<MadeOf>>, faces: List<Pair<HalfEdgeMesh, Int>?>): Pair<List<ColorRGBa>?, HalfEdgeMesh?> {
    val meshes = (vertices.flatMap { m -> m.map { it.mesh } } + faces.mapNotNull { it?.first }).distinct()
    // the layers of all of them, by their names, each as many numbers for each vertex or face in all
    val kinds = LinkedHashMap<String, Layer>()
    for (m in meshes) for (l in m.layers.values) kinds.getOrPut(l.name) { l }.let { require(it.of == l.of && it.size == l.size) { "the layer ${l.name} is not of as many numbers for each of the same in both" } }
    val carried = HalfEdgeMesh()
    for (l in kinds.values) carried.layers[l.name] = Layer(l.name, l.of, l.size).also { it.values = FloatArray((if (l.of == Elements.VERTICES) vertices.size else faces.size) * l.size) }
    for ((f, of) in faces.withIndex()) if (of != null) for (l in of.first.layers.values) if (l.of == Elements.FACES) l.values.copyInto(carried.layers.getValue(l.name).values, f * l.size, of.second * l.size, (of.second + 1) * l.size)
    val colored = meshes.any { it.colors != null }
    val colors = ArrayList<ColorRGBa>()
    for ((v, made) in vertices.withIndex()) {
        val paint = DoubleArray(4); var painted = 0
        for (m in made) m.mesh.colors?.let { c -> for (i in m.at.indices) for (j in 0 until 4) paint[j] += c[m.at[i] * 4 + j] * m.weights[i]; painted++ }
        if (colored) colors += if (painted == 0) ColorRGBa.WHITE.toLinear() else ColorRGBa(paint[0] / painted, paint[1] / painted, paint[2] / painted, paint[3] / painted, Linearity.LINEAR)
        for (l in carried.layers.values) if (l.of == Elements.VERTICES) {
            val among = made.mapNotNull { m -> m.mesh.layers[l.name]?.let { m to it } }
            for ((m, own) in among) for (i in m.at.indices) for (j in 0 until l.size) l.values[v * l.size + j] += (own.values[m.at[i] * l.size + j] * m.weights[i] / among.size).toFloat()
        }
    }
    return colors.takeIf { colored } to carried.takeIf { kinds.isNotEmpty() }
}

// this and other combined by the constructive solid geometry of orx-mesh, made a closed half-edge mesh again
private fun HalfEdgeMesh.combined(other: HalfEdgeMesh, operation: (Solid, Solid) -> Solid): HalfEdgeMesh {
    val made = HalfEdgeMesh.ofSolid(operation(toSolid(), other.toSolid()), tolerance * 10)
    made.tolerance = tolerance
    // the corners of meshes without texture coordinates have none after either
    if (texCoords == null && other.texCoords == null) made.texCoords = null
    return made
}

/**
 * this and [other] as one: the surface of all that is in either, both closed surfaces, by the constructive solid
 * geometry of orx-mesh, see [Solid.union], its result closed within ten times the [HalfEdgeMesh.tolerance], see
 * [ofSolid]. A new mesh, its faces with the groups, the texture coordinates and the layers for faces of the faces they
 * are made of, and its vertices with the colors and the layers for vertices those faces have at their places, the
 * mean of those of both where the two meet
 */
fun HalfEdgeMesh.union(other: HalfEdgeMesh): HalfEdgeMesh = combined(other) { a, b -> a.union(b) }

/** this less [other]: what is in this and not in other, see [union] */
fun HalfEdgeMesh.subtract(other: HalfEdgeMesh): HalfEdgeMesh = combined(other) { a, b -> a.subtract(b) }

/** what is in both this and [other], see [union] */
fun HalfEdgeMesh.intersect(other: HalfEdgeMesh): HalfEdgeMesh = combined(other) { a, b -> a.intersect(b) }
