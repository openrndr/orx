package org.openrndr.extra.mesh.halfedge

import org.openrndr.math.Vector2
import org.openrndr.math.Vector3

/*
 * Texture coordinates for a [HalfEdgeMesh] that has none, or others: laid on it flat, from the six sides of a box, face
 * by face, round a ball or round a cylinder
 */

/** texture coordinates as the mesh is seen along a direction: each corner by how far it is along [u] and along [v] from [at], times [scale] */
fun HalfEdgeMesh.unwrapPlanar(u: Vector3, v: Vector3, at: Vector3 = Vector3.ZERO, scale: Double = 1.0) =
    mapTexCoords { h -> (position(origin[h]) - at).let { Vector2(it.dot(u), it.dot(v)) * scale } }

/**
 * texture coordinates as from the six sides of a box: each face as it is seen along the axis it faces most, [scale]
 * of the texture to a meter, so that a texture keeps its size all over and is nowhere drawn out much
 */
fun HalfEdgeMesh.unwrapBox(scale: Double = 1.0) {
    val axis = IntArray(faces)
    for (f in faceList) axis[f] = faceNormal(f).let { n -> listOf(kotlin.math.abs(n.x), kotlin.math.abs(n.y), kotlin.math.abs(n.z)).let { it.indexOf(it.max()) } }
    mapTexCoords { h ->
        val p = position(origin[h])
        when (axis[face[h]]) { 0 -> Vector2(p.z, p.y); 1 -> Vector2(p.x, p.z); else -> Vector2(p.x, p.y) } * scale
    }
}

/** texture coordinates face by face: each face flat on the whole of the texture, its first edge along the foot of it, as large as fits */
fun HalfEdgeMesh.unwrapFaces() {
    val coords = HashMap<Int, Vector2>()
    for (f in faceList) {
        val round = faceEdges(f)
        val n = faceNormal(f).normalized
        val at = position(origin[round[0]])
        val u = (position(target(round[0])) - at).let { if (it.length < 1e-12) Vector3.UNIT_X else it.normalized }
        val v = n.cross(u)
        val flat = round.map { h -> (position(origin[h]) - at).let { Vector2(it.dot(u), it.dot(v)) } }
        val low = Vector2(flat.minOf { it.x }, flat.minOf { it.y })
        val size = maxOf(flat.maxOf { it.x } - low.x, flat.maxOf { it.y } - low.y, 1e-12)
        for ((i, h) in round.withIndex()) coords[h] = (flat[i] - low) / size
    }
    mapTexCoords { coords[it] ?: Vector2.ZERO }
}

/**
 * texture coordinates as a map of the world is on a globe about [centre], the poles along [axis]: u round it, v
 * from the lower pole to the upper. A face across the line where u comes round has its corners beyond 1 there
 */
fun HalfEdgeMesh.unwrapSphere(centre: Vector3 = Vector3.ZERO, axis: Vector3 = Vector3.UNIT_Y) = unwrapRound(centre, axis) { along, away -> kotlin.math.atan2(along, away) / kotlin.math.PI + 0.5 }

/** texture coordinates as a label is round a tin about the line through [at] along [axis]: u round it, v along it, [scale] of the texture to a meter */
fun HalfEdgeMesh.unwrapCylinder(at: Vector3 = Vector3.ZERO, axis: Vector3 = Vector3.UNIT_Y, scale: Double = 1.0) = unwrapRound(at, axis) { along, _ -> along * scale }

// u by the angle about the axis, v by what [up] gives for how far along the axis and how far from it a place is
private fun HalfEdgeMesh.unwrapRound(at: Vector3, axis: Vector3, up: (Double, Double) -> Double) {
    val a = axis.normalized
    val x = (if (kotlin.math.abs(a.y) < 0.9) Vector3.UNIT_Y else Vector3.UNIT_X).cross(a).normalized
    val z = a.cross(x)
    val coords = HashMap<Int, Vector2>()
    for (f in faceList) {
        val round = faceEdges(f)
        val flat = round.map { h ->
            val p = position(origin[h]) - at
            val along = p.dot(a); val px = p.dot(x); val pz = p.dot(z)
            Vector2(kotlin.math.atan2(pz, px) / (2.0 * kotlin.math.PI) + 0.5, up(along, kotlin.math.hypot(px, pz)))
        }
        // a corner on the axis is at no angle of its own: it has that of the others of its face
        val onAxis = round.map { h -> (position(origin[h]) - at).let { (it - a * it.dot(a)).length < 1e-9 } }
        val off = flat.filterIndexed { i, _ -> !onAxis[i] }
        // where the face lies across the line u comes round at: those on the low side a turn further
        val across = off.isNotEmpty() && off.maxOf { it.x } - off.minOf { it.x } > 0.5
        val turned = flat.map { if (across && it.x < 0.5) it + Vector2(1.0, 0.0) else it }
        val mean = turned.filterIndexed { i, _ -> !onAxis[i] }.map { it.x }.average()
        for ((i, h) in round.withIndex()) coords[h] = if (onAxis[i]) Vector2(mean, turned[i].y) else turned[i]
    }
    mapTexCoords { coords[it] ?: Vector2.ZERO }
}

/**
 * texture coordinates that lie on the surface as flat as they can: it is cut open along the edges [seams] and its
 * rims into charts, each chart laid flat so that its corners keep their angles as nearly as they can together, the
 * least squares conformal map of Lévy, Petitjean, Ray and Maillot, 2002, sized as it is on the surface, and the
 * charts put next to each other in the texture, [margin] of it between them. Along a seam the two sides have their
 * own coordinates; elsewhere the faces about a vertex share one. A part that is closed and has no seam has nothing
 * to be laid flat from: it is cut open by itself, a ball along a way over its edges between two vertices far from
 * each other, what has handles along loops round and through each of them. Each chart is turned to take the least
 * room. Gives the charts, the faces of each; whether any of it lies over another part of it in the texture, as a
 * chart that goes round a tube without a seam may, [texCoordOverlaps] says.
 *
 * The map is found by going towards it step by step, conjugate gradients on the least squares, at most [steps]
 * times for each chart, or, when that is 0, as many times as the chart has vertices and 3000 at least, which is
 * more than it takes: a chart of ten thousand faces is laid flat in a quarter of a second, one of thirty thousand
 * in a second and a half, one of ninety thousand in twenty. Stopped short it is not as flat as it can be, and may
 * lie over itself
 */
fun HalfEdgeMesh.unwrap(seams: Collection<Int> = emptyList(), margin: Double = 0.01, steps: Int = 0): List<List<Int>> {
    val cut = seams.map { it and 1.inv() }.toHashSet()
    fun open(h: Int) = (h and 1.inv()) in cut || face[h] < 0 || face[twin(h)] < 0
    fun charts(): List<List<Int>> {
        val seen = BooleanArray(faces)
        return faceList.filter { !seen[it] }.mapNotNull { start ->
            if (seen[start]) return@mapNotNull null
            val part = mutableListOf(start); seen[start] = true
            var i = 0
            while (i < part.size) for (h in faceEdges(part[i++])) { val g = face[twin(h)]; if (g >= 0 && !open(h) && !seen[g]) { seen[g] = true; part += g } }
            part
        }
    }
    // what is closed is opened: with handles, along the loops round and through each of them, which are what is left of
    // the edges that a tree of its faces, each reached across an edge from one before it, does not cross, once every
    // edge that ends at nothing is taken from them, again and again; a ball, of which that leaves none, along a way
    // between two of its vertices far apart
    for (chart in charts()) {
        if (chart.any { f -> faceEdges(f).any { open(it) } }) continue
        val reached = hashSetOf(chart[0]); val crossed = HashSet<Int>()
        val queue = ArrayDeque(listOf(chart[0]))
        while (queue.isNotEmpty()) for (h in faceEdges(queue.removeFirst())) { val g = face[twin(h)]; if (reached.add(g)) { crossed += h and 1.inv(); queue += g } }
        val at = HashMap<Int, MutableSet<Int>>()
        for (f in chart) for (h in faceEdges(f)) if ((h and 1.inv()) !in crossed) { at.getOrPut(origin[h]) { HashSet() } += h and 1.inv() }
        val ends = ArrayDeque(at.filter { it.value.size == 1 }.keys)
        while (ends.isNotEmpty()) {
            val v = ends.removeFirst()
            val e = at[v]?.singleOrNull() ?: continue
            val w = if (origin[e] == v) target(e) else origin[e]
            at.getValue(v).clear(); at.getValue(w) -= e
            if (at.getValue(w).size == 1) ends += w
        }
        val loops = at.values.flatten().toSet()
        if (loops.isNotEmpty()) { cut += loops; continue }
        val first = origin[edge[chart[0]]]
        fun furthest(from: Int) = distances(listOf(from)).let { d -> chart.flatMap { faceVertices(it) }.filter { d[it] < Double.POSITIVE_INFINITY }.maxBy { d[it] } }
        val a = furthest(first); val b = furthest(a)
        for (h in path(a, b)) cut += h and 1.inv()
    }
    // the corners about a vertex that share a coordinate: those with no seam or rim between them
    val of = IntArray(halfEdges) { it }
    fun root(h: Int): Int { var r = h; while (of[r] != r) r = of[r]; var x = h; while (of[x] != r) { val n = of[x]; of[x] = r; x = n }; return r }
    for (h in 0 until halfEdges) if (origin[h] >= 0 && face[h] >= 0) { val g = around(h); if (face[g] >= 0 && !open(g)) of[root(h)] = root(g) }
    val coords = HashMap<Int, Vector2>()
    val boxes = ArrayList<Pair<Vector2, Vector2>>()
    val all = charts()
    val members = ArrayList<List<Int>>()
    for (chart in all) {
        val number = HashMap<Int, Int>()
        val places = ArrayList<Vector3>()
        val triangles = ArrayList<Int>()
        for (f in chart) ears(f) { x, y, z -> for (h in intArrayOf(x, y, z)) triangles += number.getOrPut(root(h)) { places += position(origin[h]); places.size - 1 } }
        val flat = conformal(places, triangles, if (steps > 0) steps else maxOf(3000, places.size))
        // as large as it is on the surface
        var onSurface = 0.0; var inTexture = 0.0
        for (t in 0 until triangles.size / 3) {
            val (a, b, c) = Triple(triangles[t * 3], triangles[t * 3 + 1], triangles[t * 3 + 2])
            onSurface += (places[b] - places[a]).cross(places[c] - places[a]).length
            inTexture += kotlin.math.abs((flat[b] - flat[a]).let { e -> (flat[c] - flat[a]).let { g -> e.x * g.y - e.y * g.x } })
        }
        val scale = if (inTexture > 1e-18) kotlin.math.sqrt(onSurface / inTexture) else 1.0
        // turned to where the box about it is smallest, and lying rather than standing
        fun turned(by: Double) = flat.map { Vector2(it.x * kotlin.math.cos(by) - it.y * kotlin.math.sin(by), it.x * kotlin.math.sin(by) + it.y * kotlin.math.cos(by)) }
        fun box(of: List<Vector2>) = Vector2(of.maxOf { it.x } - of.minOf { it.x }, of.maxOf { it.y } - of.minOf { it.y })
        val best = (0 until 36).map { radians(it * 2.5) }.minBy { box(turned(it)).let { b -> b.x * b.y } }
        val lying = turned(best).let { if (box(it).let { b -> b.y > b.x }) turned(best + kotlin.math.PI / 2.0) else it }
        val low = Vector2(lying.minOf { it.x }, lying.minOf { it.y })
        val sized = lying.map { (it - low) * scale }
        boxes += Vector2.ZERO to Vector2(sized.maxOf { it.x }, sized.maxOf { it.y })
        members += number.keys.toList()
        for ((corner, i) in number) coords[corner] = sized[i]
    }
    // the charts in rows, the tallest first, across a square about as large as they are together
    val room = kotlin.math.sqrt(boxes.sumOf { it.second.x * it.second.y }).coerceAtLeast(1e-12)
    val gap = room * margin
    val wide = maxOf(room * 1.15, boxes.maxOfOrNull { it.second.x + gap } ?: 0.0)
    var x = 0.0; var y = 0.0; var row = 0.0; var widest = 0.0
    val at = arrayOfNulls<Vector2>(boxes.size)
    for (i in boxes.indices.sortedByDescending { boxes[it].second.y }) {
        val size = boxes[i].second
        if (x > 0.0 && x + size.x + gap > wide) { x = 0.0; y += row; row = 0.0 }
        at[i] = Vector2(x + gap / 2.0, y + gap / 2.0)
        x += size.x + gap; row = maxOf(row, size.y + gap); widest = maxOf(widest, x)
    }
    val whole = maxOf(widest, y + row, 1e-12)
    for ((i, corners) in members.withIndex()) for (corner in corners) coords[corner] = (coords.getValue(corner) + at[i]!!) / whole
    mapTexCoords { coords[root(it)] ?: Vector2.ZERO }
    return all
}

// the triangles [triangles], three numbers each, of the vertices at [places], laid flat with their angles kept as nearly as
// can be: for each triangle, flat in its own plane, the two equations that say the map to the texture turns and sizes it
// only; two vertices far apart held where they are to lie; and the rest found by conjugate gradients on the least
// squares of those equations, from the vertices as they are seen along the mean of the normals
private fun conformal(places: List<Vector3>, triangles: List<Int>, steps: Int): List<Vector2> {
    val n = places.size
    val count = triangles.size / 3
    if (n < 3 || count == 0) return places.map { Vector2.ZERO }
    // rows of six: for each triangle one for the real and one for the imaginary part, over the u and then the v of its three vertices
    val column = IntArray(count * 12); val value = DoubleArray(count * 12)
    var normal = Vector3.ZERO
    for (t in 0 until count) {
        val a = places[triangles[t * 3]]; val b = places[triangles[t * 3 + 1]]; val c = places[triangles[t * 3 + 2]]
        val across = (b - a).cross(c - a)
        normal += across
        val x = (b - a).let { if (it.length < 1e-12) Vector3.UNIT_X else it.normalized }
        val y = across.let { if (it.length < 1e-18) Vector3.UNIT_Y else it.normalized }.cross(x)
        val flat = listOf(Vector2.ZERO, Vector2((b - a).dot(x), 0.0), Vector2((c - a).dot(x), (c - a).dot(y)))
        val by = 1.0 / kotlin.math.sqrt(across.length.coerceAtLeast(1e-18))
        for (k in 0 until 3) {
            val w = (flat[(k + 2) % 3] - flat[(k + 1) % 3]) * by
            val v = triangles[t * 3 + k]
            column[t * 12 + k] = v; value[t * 12 + k] = w.x
            column[t * 12 + 3 + k] = n + v; value[t * 12 + 3 + k] = -w.y
            column[t * 12 + 6 + k] = v; value[t * 12 + 6 + k] = w.y
            column[t * 12 + 9 + k] = n + v; value[t * 12 + 9 + k] = w.x
        }
    }
    // from how it is seen along the mean of its normals
    val along = normal.let { if (it.length < 1e-12) Vector3.UNIT_Z else it.normalized }
    val right = (if (kotlin.math.abs(along.x) < 0.9) Vector3.UNIT_X else Vector3.UNIT_Y).cross(along).normalized
    val up = along.cross(right)
    val x = DoubleArray(2 * n) { if (it < n) places[it].dot(right) else places[it - n].dot(up) }
    // the two held: one, and the one furthest from it
    val one = (0 until n).maxBy { (places[it] - places[0]).squaredLength }
    val other = (0 until n).maxBy { (places[it] - places[one]).squaredLength }
    val held = BooleanArray(2 * n).also { it[one] = true; it[n + one] = true; it[other] = true; it[n + other] = true }
    // where they are seen, unless that is as good as one place: then as far apart as they are
    val apart = (places[other] - places[one]).length
    if (Vector2(x[other] - x[one], x[n + other] - x[n + one]).length < 0.3 * apart) { x[one] = 0.0; x[n + one] = 0.0; x[other] = apart; x[n + other] = 0.0 }
    fun times(of: DoubleArray, into: DoubleArray) { for (r in 0 until count * 2) { var s = 0.0; for (k in r * 6 until r * 6 + 6) s += value[k] * of[column[k]]; into[r] = s } }
    fun transposed(of: DoubleArray, into: DoubleArray) { into.fill(0.0); for (r in 0 until count * 2) for (k in r * 6 until r * 6 + 6) into[column[k]] += value[k] * of[r]; for (i in into.indices) if (held[i]) into[i] = 0.0 }
    val residual = DoubleArray(count * 2); val s = DoubleArray(2 * n); val p = DoubleArray(2 * n); val q = DoubleArray(count * 2)
    times(x, residual)
    for (i in residual.indices) residual[i] = -residual[i]
    transposed(residual, s)
    s.copyInto(p)
    var gamma = s.sumOf { it * it }
    val enough = gamma * 1e-16
    var step = 0
    while (step++ < steps && gamma > enough && gamma > 1e-30) {
        times(p, q)
        val alpha = gamma / q.sumOf { it * it }.coerceAtLeast(1e-300)
        for (i in x.indices) x[i] += alpha * p[i]
        for (i in residual.indices) residual[i] -= alpha * q[i]
        transposed(residual, s)
        val next = s.sumOf { it * it }
        val beta = next / gamma
        gamma = next
        for (i in p.indices) p[i] = s[i] + beta * p[i]
    }
    return (0 until n).map { Vector2(x[it], x[n + it]) }
}

/**
 * the faces that lie over each other in the texture: the pairs of which a triangle of the one covers some of a
 * triangle of the other there, by more than a hair; none where every place of the texture is of one place of the
 * surface at most, as a texture painted on it wants
 */
fun HalfEdgeMesh.texCoordOverlaps(): List<Pair<Int, Int>> {
    if (texCoords == null) return emptyList()
    val corners = ArrayList<Vector2>(); val of = ArrayList<Int>()
    for (f in faceList) ears(f) { x, y, z -> corners += texCoord(x); corners += texCoord(y); corners += texCoord(z); of += f }
    fun area(t: Int) = (corners[t * 3 + 1] - corners[t * 3]).let { a -> (corners[t * 3 + 2] - corners[t * 3]).let { b -> kotlin.math.abs(a.x * b.y - a.y * b.x) } }
    val whole = of.indices.filter { area(it) > 1e-14 }
    if (whole.isEmpty()) return emptyList()
    // sorted into cells about as large as a triangle
    val size = kotlin.math.sqrt(whole.sumOf { area(it) } / whole.size).coerceAtLeast(1e-9) * 2.0
    val cells = HashMap<Long, MutableList<Int>>()
    for (t in whole) {
        val xs = (0 until 3).map { corners[t * 3 + it].x }; val ys = (0 until 3).map { corners[t * 3 + it].y }
        for (i in kotlin.math.floor(xs.min() / size).toLong()..kotlin.math.floor(xs.max() / size).toLong()) for (j in kotlin.math.floor(ys.min() / size).toLong()..kotlin.math.floor(ys.max() / size).toLong())
            cells.getOrPut(i * 73856093L xor j * 19349663L) { mutableListOf() } += t
    }
    // two triangles lie over each other where no line along a side of either has them on two sides of it, or only just on one
    fun over(s: Int, t: Int): Boolean {
        val hair = 1e-6 * kotlin.math.sqrt(minOf(area(s), area(t)))
        for (x in intArrayOf(s, t)) for (k in 0 until 3) {
            val a = corners[x * 3 + k]; val b = corners[x * 3 + (k + 1) % 3]
            val across = Vector2(-(b.y - a.y), b.x - a.x).let { if (it.length < 1e-18) return@let null else it.normalized } ?: continue
            val one = (0 until 3).map { (corners[s * 3 + it] - a).dot(across) }; val other = (0 until 3).map { (corners[t * 3 + it] - a).dot(across) }
            if (minOf(one.max(), other.max()) - maxOf(one.min(), other.min()) <= hair) return false
        }
        return true
    }
    val found = LinkedHashSet<Pair<Int, Int>>()
    for (cell in cells.values) for (i in cell.indices) for (j in 0 until i) {
        val s = cell[i]; val t = cell[j]
        if (of[s] != of[t] && over(s, t)) found += minOf(of[s], of[t]) to maxOf(of[s], of[t])
    }
    return found.toList()
}

/**
 * the texture coordinates, laid flat already, as by the least squares conformal map of [unwrap], made to keep the
 * sizes of its faces as well as their angles: as rigid as possible, as Liu, Zhang, Xu, Gotsman and Gortler, 2008, have
 * it, [rounds] times each face turned to lie as nearly as it can as it is on the surface, and every chart then found
 * that lies most nearly as its faces so turned do, by conjugate gradients; then the charts put next to each other in
 * the texture again, [margin] of it between them, the whole within 0 to 1. A conformal map keeps angles but shrinks
 * what sticks out, the fingers, the toes, a nose, the more the further out; this keeps them as large as they are. Each
 * face is to be a triangle
 */
fun HalfEdgeMesh.relaxTexCoords(rounds: Int = 30, margin: Double = 0.01) {
    val mesh = this
    // the corners, each a vertex with a texture coordinate of its own, those of the faces about a vertex that share one
    // one corner
    val index = HashMap<Triple<Int, Float, Float>, Int>()
    val corner = IntArray(mesh.halfEdges) { -1 }
    val faces = mesh.faceList
    val tris = ArrayList<IntArray>()
    val rest = ArrayList<Array<Vector2>>()
    for (f in faces) {
        val hs = mesh.faceEdges(f).toList()
        if (hs.size != 3) continue
        val ids = IntArray(3) { k -> val h = hs[k]; val t = mesh.texCoord(h); index.getOrPut(Triple(mesh.origin[h], t.x.toFloat(), t.y.toFloat())) { index.size }.also { corner[h] = it } }
        tris += ids
        val p = hs.map { mesh.position(mesh.origin[it]) }
        val e1 = p[1] - p[0]; val e2 = p[2] - p[0]
        val x = e1.length; val ux = if (x > 1e-12) e1 / x else Vector3.UNIT_X
        val a = e2.dot(ux); val b = (e2 - ux * a).length
        rest += arrayOf(Vector2.ZERO, Vector2(x, 0.0), Vector2(a, b))
    }
    val n = index.size
    val u = Array(n) { Vector2.ZERO }
    for (f in faces) for (h in mesh.faceEdges(f)) if (corner[h] >= 0) u[corner[h]] = mesh.texCoord(h)
    // the weights of the edges of each face, the cotangents of the angles across them, kept above nothing
    val weight = tris.indices.map { t ->
        val r = rest[t]
        DoubleArray(3) { k ->
            val a = r[(k + 1) % 3] - r[k]; val b = r[(k + 2) % 3] - r[k]
            val cross = kotlin.math.abs(a.x * b.y - a.y * b.x)
            // the angle at k, across the edge from k+1 to k+2
            ((a.x * b.x + a.y * b.y) / cross.coerceAtLeast(1e-18)).coerceIn(1e-3, 1e3)
        }
    }
    // the charts, the corners that faces join
    val chartOf = IntArray(n) { -1 }
    val byCorner = Array(n) { ArrayList<Int>() }
    for ((t, ids) in tris.withIndex()) for (c in ids) byCorner[c] += t
    var charts = 0
    for (c0 in 0 until n) if (chartOf[c0] < 0) {
        val q = ArrayDeque(listOf(c0)); chartOf[c0] = charts
        while (q.isNotEmpty()) for (t in byCorner[q.removeFirst()]) for (c in tris[t]) if (chartOf[c] < 0) { chartOf[c] = charts; q += c }
        charts++
    }
    // the first corner of each chart held, as the rest is found from it
    val held = BooleanArray(n); val seen = BooleanArray(charts)
    for (c in 0 until n) if (!seen[chartOf[c]]) { seen[chartOf[c]] = true; held[c] = true }
    // where the laying flat begins: the conformal map sized to the surface, chart by chart
    for (k in 0 until charts) {
        var s = 0.0; var t = 0.0
        for ((ti, ids) in tris.withIndex()) if (chartOf[ids[0]] == k) {
            val r = rest[ti]; s += kotlin.math.abs((r[1].x - r[0].x) * (r[2].y - r[0].y) - (r[1].y - r[0].y) * (r[2].x - r[0].x))
            val a = u[ids[1]] - u[ids[0]]; val b = u[ids[2]] - u[ids[0]]; t += kotlin.math.abs(a.x * b.y - a.y * b.x)
        }
        val scale = if (t > 1e-18) kotlin.math.sqrt(s / t) else 1.0
        for (c in 0 until n) if (chartOf[c] == k) u[c] = u[c] * scale
    }
    // the Laplacian, by the weights, what each corner is joined to and by how much, in rows one after another
    val diagonal = DoubleArray(n); val joined = Array(n) { HashMap<Int, Double>() }
    for ((t, ids) in tris.withIndex()) for (k in 0 until 3) {
        val i = ids[(k + 1) % 3]; val j = ids[(k + 2) % 3]; val w = weight[t][k]
        diagonal[i] += w; diagonal[j] += w
        joined[i][j] = (joined[i][j] ?: 0.0) + w; joined[j][i] = (joined[j][i] ?: 0.0) + w
    }
    val rowStart = IntArray(n + 1).also { for (i in 0 until n) it[i + 1] = it[i] + joined[i].size }
    val other = IntArray(rowStart[n]); val by = DoubleArray(rowStart[n])
    for (i in 0 until n) { var k = rowStart[i]; for ((j, w) in joined[i]) { other[k] = j; by[k] = w; k++ } }
    fun apply(x: DoubleArray, out: DoubleArray) {
        for (i in 0 until n) {
            if (held[i]) { out[i] = x[i]; continue }
            var s = diagonal[i] * x[i]
            for (k in rowStart[i] until rowStart[i + 1]) { val j = other[k]; if (!held[j]) s -= by[k] * x[j] }
            out[i] = s
        }
    }
    repeat(rounds) {
        // each face turned as nearly as it can to how it lies now
        val turn = tris.indices.map { t ->
            val ids = tris[t]; val r = rest[t]
            var a = 0.0; var b = 0.0
            for (k in 0 until 3) {
                val i = ids[(k + 1) % 3]; val j = ids[(k + 2) % 3]; val w = weight[t][k]
                val du = u[i] - u[j]; val dx = r[(k + 1) % 3] - r[(k + 2) % 3]
                a += w * (du.x * dx.x + du.y * dx.y); b += w * (du.y * dx.x - du.x * dx.y)
            }
            kotlin.math.atan2(b, a)
        }
        // the corners where they lie most nearly as the faces so turned do, each axis by conjugate gradients
        val rhs = Array(2) { DoubleArray(n) }
        for ((t, ids) in tris.withIndex()) {
            val c = kotlin.math.cos(turn[t]); val s = kotlin.math.sin(turn[t]); val r = rest[t]
            for (k in 0 until 3) {
                val i = ids[(k + 1) % 3]; val j = ids[(k + 2) % 3]; val w = weight[t][k]
                val dx = r[(k + 1) % 3] - r[(k + 2) % 3]
                val rx = c * dx.x - s * dx.y; val ry = s * dx.x + c * dx.y
                rhs[0][i] += w * rx; rhs[1][i] += w * ry; rhs[0][j] -= w * rx; rhs[1][j] -= w * ry
            }
        }
        for (axis in 0 until 2) {
            val x = DoubleArray(n) { if (axis == 0) u[it].x else u[it].y }
            val b = DoubleArray(n) { i -> if (held[i]) x[i] else rhs[axis][i] + (rowStart[i] until rowStart[i + 1]).sumOf { k -> if (held[other[k]]) by[k] * x[other[k]] else 0.0 } }
            val ax = DoubleArray(n); apply(x, ax)
            val r = DoubleArray(n) { b[it] - ax[it] }; val p = r.copyOf(); val ap = DoubleArray(n)
            var rr = r.sumOf { it * it }
            // from where it lay the round before, which it is near, so that a little way is enough
            val enough = rr * 1e-8
            var step = 0
            while (step++ < 400 && rr > enough && rr > 1e-24) {
                apply(p, ap)
                val alpha = rr / p.indices.sumOf { p[it] * ap[it] }.coerceAtLeast(1e-300)
                for (i in 0 until n) { x[i] += alpha * p[i]; r[i] -= alpha * ap[i] }
                val next = r.sumOf { it * it }
                for (i in 0 until n) p[i] = r[i] + next / rr * p[i]
                rr = next
            }
            for (i in 0 until n) u[i] = if (axis == 0) Vector2(x[i], u[i].y) else Vector2(u[i].x, x[i])
        }
    }
    // the charts in rows, the tallest first, across a square about as large as they are together, and the whole within 0 to 1
    val low = Array(charts) { Vector2(Double.MAX_VALUE, Double.MAX_VALUE) }; val high = Array(charts) { Vector2(-Double.MAX_VALUE, -Double.MAX_VALUE) }
    for (c in 0 until n) { val k = chartOf[c]; low[k] = Vector2(minOf(low[k].x, u[c].x), minOf(low[k].y, u[c].y)); high[k] = Vector2(maxOf(high[k].x, u[c].x), maxOf(high[k].y, u[c].y)) }
    val size = (0 until charts).map { high[it] - low[it] }
    val room = kotlin.math.sqrt(size.sumOf { it.x * it.y }); val gap = room * margin
    val wide = maxOf(room * 1.15, size.maxOf { it.x + gap })
    val at = arrayOfNulls<Vector2>(charts)
    var x = 0.0; var y = 0.0; var row = 0.0
    for (k in (0 until charts).sortedByDescending { size[it].y }) {
        if (x + size[k].x > wide) { x = 0.0; y += row + gap; row = 0.0 }
        at[k] = Vector2(x, y); x += size[k].x + gap; row = maxOf(row, size[k].y)
    }
    val extent = maxOf(wide, y + row)
    for (c in 0 until n) { val k = chartOf[c]; u[c] = (u[c] - low[k] + at[k]!!) / extent }
    for (f in faces) for (h in mesh.faceEdges(f)) if (corner[h] >= 0) mesh.texCoord(h, u[corner[h]])
}
