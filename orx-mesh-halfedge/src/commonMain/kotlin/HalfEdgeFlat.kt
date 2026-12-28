package org.openrndr.extra.mesh.halfedge

import org.openrndr.color.ColorRGBa
import org.openrndr.draw.VertexBuffer
import org.openrndr.draw.vertexBuffer
import org.openrndr.draw.vertexFormat
import org.openrndr.extra.triangulation.ConstrainedDelaunayTriangulation
import org.openrndr.extra.triangulation.DelaunayTriangulation
import org.openrndr.math.Vector2
import org.openrndr.math.Vector3
import org.openrndr.shape.LineSegment
import org.openrndr.shape.Segment2D
import org.openrndr.shape.Shape
import org.openrndr.shape.ShapeContour
import org.openrndr.shape.contains

/*
 * A [HalfEdgeMesh] as a mesh in two dimensions: flat, in the plane of x and y, its faces going round so that their
 * area by x and y is above 0. Made of a shape or of points, given back as shapes, asked what is at a place in it,
 * cut and clipped by lines and shapes, laid over another, its dual, bent by a cage, and given to the drawer.
 * All else that is done with a mesh is done with a flat one as it is: [remesh], [beautify], which makes it one of
 * Delaunay, [subdivide], [smooth] and [relax], [deformRigid], the selections
 */

/** where the vertex [v] is in the plane of x and y, and it put at [p] there, as high as it was */
fun HalfEdgeMesh.position2(v: Int) = Vector2(positions[v * 3], positions[v * 3 + 1])
fun HalfEdgeMesh.position2(v: Int, p: Vector2) { positions[v * 3] = p.x; positions[v * 3 + 1] = p.y }

/** the area of the face [f] by x and y: under 0 where it is turned over */
fun HalfEdgeMesh.flatArea(f: Int): Double = faceNormal(f).z / 2.0

/** the faces of a flat mesh that are turned over or have no area, as a vertex moved across an edge leaves them */
fun HalfEdgeMesh.flippedFaces(): List<Int> = faceList.filter { flatArea(it) <= 0.0 }

/**
 * a flat mesh of the polygons [polygons] of the points [points], see [HalfEdgeMesh.of]; each made to go round so that
 * its area is above 0. With [texCoords] each corner has where its point is between the least and the most of all
 * points, 0 to 1 each way, so that a picture laid over all of it stays on it as it is bent
 */
fun HalfEdgeMesh.Companion.ofFlat(points: List<Vector2>, polygons: List<IntArray>, texCoords: Boolean = true): HalfEdgeMesh {
    fun area(p: IntArray) = p.indices.sumOf { points[p[it]].x * points[p[(it + 1) % p.size]].y - points[p[it]].y * points[p[(it + 1) % p.size]].x }
    val round = polygons.map { if (area(it) < 0.0) it.reversedArray() else it }
    val low = Vector2(points.minOf { it.x }, points.minOf { it.y }); val high = Vector2(points.maxOf { it.x }, points.maxOf { it.y })
    val span = (high - low).let { Vector2(if (it.x > 0.0) it.x else 1.0, if (it.y > 0.0) it.y else 1.0) }
    return of(points.map { Vector3(it.x, it.y, 0.0) }, round, if (texCoords) round.map { p -> p.map { (points[it] - low) / span } } else null)
}

/**
 * a flat mesh of triangles of [shape], with its holes: the constrained triangulation of Delaunay of orx, every edge
 * of its outlines an edge of the mesh, its curves as straight pieces no further from them than [tolerance]; an
 * outline within another is a hole, whichever way round they go. The
 * [points] that lie in it are vertices too. With a [size] its triangles are made all much alike, their edges about
 * that long, by [remesh]: more of them, vertices within the shape, and its outlines in pieces of about that length
 * too, as remesh only splits the edges of a rim. See [ofFlat] for the texture
 */
fun HalfEdgeMesh.Companion.ofShape(shape: Shape, tolerance: Double = 0.5, size: Double? = null, points: List<Vector2> = emptyList()): HalfEdgeMesh {
    // with a size each curved piece of an outline in parts of about that length, by as many more as keep it within the tolerance: the rim of what remesh makes stays where it is.
    // A straight one stays whole, as the triangulation does not take points that are nearly in line, as those along a slanted one are; remesh splits it
    fun along(s: Segment2D): List<Vector2> {
        if (s.linear) return listOf(s.start)
        var n = kotlin.math.ceil(s.length / size!!).toInt().coerceAtLeast(1)
        while (true) {
            val p = s.equidistantPositions(2 * n + 1)
            if (n >= 4096 || (0 until n).all { i -> LineSegment(p[2 * i], p[2 * i + 2]).distance(p[2 * i + 1]) <= tolerance }) return p.filterIndexed { i, _ -> i % 2 == 0 }.dropLast(1)
            n = kotlin.math.ceil(n * 1.25).toInt()
        }
    }
    val loops = shape.contours.filter { it.closed }.map { c ->
        val corners = (if (size != null) c.segments.flatMap { along(it) } else c.adaptivePositions(tolerance)).let { p -> if (p.size > 1 && (p.first() - p.last()).length < 1e-9) p.dropLast(1) else p }
        corners.filterIndexed { i, p -> i == 0 || (p - corners[i - 1]).length > 1e-9 }
    }.filter { it.size >= 3 }
    // whichever way round its outlines go, as those of letters go the other way from those of the drawer: one within none or two of the others is an outline, one within one or three a hole, and each is made to go round as the triangulation has it
    fun area(l: List<Vector2>) = l.indices.sumOf { l[it].x * l[(it + 1) % l.size].y - l[it].y * l[(it + 1) % l.size].x }
    fun within(p: Vector2, l: List<Vector2>): Boolean {
        var odd = false
        for (i in l.indices) { val a = l[i]; val b = l[(i + 1) % l.size]; if ((a.y > p.y) != (b.y > p.y) && p.x < a.x + (p.y - a.y) / (b.y - a.y) * (b.x - a.x)) odd = !odd }
        return odd
    }
    val straight = Shape(loops.mapIndexed { i, loop ->
        val hole = loops.indices.count { it != i && within(loop[0], loops[it]) } % 2 == 1
        ShapeContour.fromPoints(if ((area(loop) < 0.0) != hole) loop.reversed() else loop, closed = true)
    })
    val triangles = ConstrainedDelaunayTriangulation(straight, points.distinct().filter { it in straight })
    // three corners in one line, as along a straight outline with a point on it, are no triangle
    val mesh = ofFlat(triangles.points, triangles.triangleIndices().filter { (a, b, c) -> triangles.points.let { p -> (p[b].x - p[a].x) * (p[c].y - p[a].y) - (p[b].y - p[a].y) * (p[c].x - p[a].x) } != 0.0 })
    if (size != null) mesh.remesh(size)
    return mesh
}

/** a flat mesh of triangles of [points], the triangulation of Delaunay of them, as far as their hull. See [ofFlat] for the texture */
fun HalfEdgeMesh.Companion.ofPoints(points: List<Vector2>): HalfEdgeMesh = points.distinct().let { ofFlat(it, DelaunayTriangulation(it).triangleIndices()) }

/** the face [f] of a flat mesh as a contour, and the faces [which], all if not said, each as one */
fun HalfEdgeMesh.faceContour(f: Int): ShapeContour = ShapeContour.fromPoints(faceVertices(f).map { position2(it) }, closed = true)
fun HalfEdgeMesh.faceContours(which: Collection<Int> = faceList): List<ShapeContour> = which.map { faceContour(it) }

/** the rims of a flat mesh as contours, going round as its faces do along them: that about it, and those of its holes the other way; and as one shape */
fun HalfEdgeMesh.rimContours(): List<ShapeContour> = rims().map { h -> ShapeContour.fromPoints(loop(h).map { position2(origin[it]) }.reversed(), closed = true) }
fun HalfEdgeMesh.rimShape(): Shape = Shape(rimContours())

/** the edges [which] of a flat mesh, all if not said, each as a line */
fun HalfEdgeMesh.edgeSegments(which: Collection<Int> = edgeList): List<LineSegment> = which.map { LineSegment(position2(origin[it]), position2(target(it))) }

/**
 * a place in a flat mesh: the [face] it is in, and how much it is of each of three [corners] of that, half-edges by
 * the corners they leave, the [weights], which add up to 1; what the mesh has there is what it has at the three by
 * those, [HalfEdgeMesh.position2], [HalfEdgeMesh.texCoord] and [HalfEdgeMesh.color]. In another mesh of the same
 * faces, as a copy that was bent, it is the same place of the surface
 */
class FlatPlace(val face: Int, val corners: IntArray, val weights: DoubleArray)

fun HalfEdgeMesh.position2(place: FlatPlace): Vector2 = place.corners.indices.fold(Vector2.ZERO) { sum, i -> sum + position2(origin[place.corners[i]]) * place.weights[i] }
fun HalfEdgeMesh.texCoord(place: FlatPlace): Vector2 = place.corners.indices.fold(Vector2.ZERO) { sum, i -> sum + texCoord(place.corners[i]) * place.weights[i] }
fun HalfEdgeMesh.color(place: FlatPlace): ColorRGBa = place.corners.indices.fold(ColorRGBa(0.0, 0.0, 0.0, 0.0, org.openrndr.color.Linearity.LINEAR)) { sum, i -> sum + color(origin[place.corners[i]]) * place.weights[i] }

// how much p is of each corner of the triangle of a, b and c, or nothing where it is outside it by more than a little
private fun weightsIn(p: Vector2, a: Vector2, b: Vector2, c: Vector2): DoubleArray? {
    val area = (b.x - a.x) * (c.y - a.y) - (b.y - a.y) * (c.x - a.x)
    if (area == 0.0) return null
    val u = ((b.x - p.x) * (c.y - p.y) - (b.y - p.y) * (c.x - p.x)) / area
    val v = ((c.x - p.x) * (a.y - p.y) - (c.y - p.y) * (a.x - p.x)) / area
    val w = 1.0 - u - v
    return if (u < -1e-9 || v < -1e-9 || w < -1e-9) null else doubleArrayOf(u, v, w)
}

/**
 * What is where in a flat mesh, found fast: its faces as triangles, each in the cells of a grid it reaches into.
 * Of the mesh as it is when this is made; made anew when the mesh changes
 */
class FlatIndex(val mesh: HalfEdgeMesh) {
    private val triangles = ArrayList<IntArray>()
    private val low: Vector2; private val step: Vector2; private val n: Int
    private val cells: Array<ArrayList<Int>>

    init {
        for (f in mesh.faceList) mesh.ears(f) { a, b, c -> triangles += intArrayOf(f, a, b, c) }
        val all = mesh.vertexList.map { mesh.position2(it) }
        low = Vector2(all.minOfOrNull { it.x } ?: 0.0, all.minOfOrNull { it.y } ?: 0.0)
        val high = Vector2(all.maxOfOrNull { it.x } ?: 1.0, all.maxOfOrNull { it.y } ?: 1.0)
        n = kotlin.math.sqrt(triangles.size.toDouble()).toInt().coerceIn(1, 512)
        step = ((high - low) / n.toDouble()).let { Vector2(if (it.x > 0.0) it.x else 1.0, if (it.y > 0.0) it.y else 1.0) }
        cells = Array(n * n) { ArrayList() }
        for ((t, triangle) in triangles.withIndex()) {
            val p = (1..3).map { mesh.position2(mesh.origin[triangle[it]]) }
            for (j in cell(p.minOf { it.y }, low.y, step.y)..cell(p.maxOf { it.y }, low.y, step.y)) for (i in cell(p.minOf { it.x }, low.x, step.x)..cell(p.maxOf { it.x }, low.x, step.x)) cells[j * n + i] += t
        }
    }

    private fun cell(x: Double, from: Double, by: Double) = ((x - from) / by).toInt().coerceIn(0, n - 1)

    /** the place of the mesh at [p], or nothing where it is not there */
    fun placeOf(p: Vector2): FlatPlace? {
        if (p.x < low.x - 1e-9 || p.y < low.y - 1e-9 || p.x > low.x + step.x * n + 1e-9 || p.y > low.y + step.y * n + 1e-9) return null
        for (t in cells[cell(p.y, low.y, step.y) * n + cell(p.x, low.x, step.x)]) {
            val (f, a, b, c) = triangles[t]
            val weights = weightsIn(p, mesh.position2(mesh.origin[a]), mesh.position2(mesh.origin[b]), mesh.position2(mesh.origin[c])) ?: continue
            return FlatPlace(f, intArrayOf(a, b, c), weights)
        }
        return null
    }

    /** the face at [p], or -1 */
    fun faceAt(p: Vector2): Int = placeOf(p)?.face ?: -1
}

/** what is where in this, see [FlatIndex]; and the place of it at [p], looked for in all of it */
fun HalfEdgeMesh.flatIndex() = FlatIndex(this)
fun HalfEdgeMesh.placeOf(p: Vector2): FlatPlace? {
    for (f in faceList) {
        var found: FlatPlace? = null
        ears(f) { a, b, c -> if (found == null) weightsIn(p, position2(origin[a]), position2(origin[b]), position2(origin[c]))?.let { found = FlatPlace(f, intArrayOf(a, b, c), it) } }
        found?.let { return it }
    }
    return null
}

/** a point within the face [f] of a flat mesh, also where it bulges inwards, as the middle of its corners need not be: the middle of the largest of its triangles */
fun HalfEdgeMesh.pointInFace(f: Int): Vector2 {
    var best = Vector2.ZERO; var most = -1.0
    ears(f) { a, b, c ->
        val p = position2(origin[a]); val q = position2(origin[b]); val r = position2(origin[c])
        val area = kotlin.math.abs((q.x - p.x) * (r.y - p.y) - (q.y - p.y) * (r.x - p.x))
        if (area > most) { most = area; best = (p + q + r) / 3.0 }
    }
    return best
}

/**
 * a flat mesh cut along the line through [points], or round them when [closed]: through every face under it and
 * only as far as it goes, by [knife] held upright. Gives the edges made, as half-edges
 */
fun HalfEdgeMesh.cut(points: List<Vector2>, closed: Boolean = false): List<Int> =
    knife((if (closed) points + points.first() else points).map { Vector3(it.x, it.y, 0.0) }, Vector3.UNIT_Z, frontOnly = false)

/**
 * a flat mesh clipped to [shape]: cut along its outlines, their curves as straight pieces no further from them than
 * [tolerance], and the faces outside it taken away, or with [inside] off those within it
 */
fun HalfEdgeMesh.clip(shape: Shape, inside: Boolean = true, tolerance: Double = 0.5) {
    for (c in shape.contours) cut(c.adaptivePositions(tolerance).let { p -> if (c.closed && p.size > 1 && (p.first() - p.last()).length < 1e-9) p.dropLast(1) else p }, c.closed)
    for (f in faceList) if ((pointInFace(f) in shape) != inside) deleteFace(f)
}

/**
 * a flat mesh cut along the edges of [other], another flat mesh, all of them or with [rimOnly] those of its rims:
 * the two laid over each other, in this. No face of this is then partly in a face of the other and partly out of it
 */
fun HalfEdgeMesh.overlay(other: HalfEdgeMesh, rimOnly: Boolean = false) {
    for (h in other.edgeList) if (!rimOnly || other.isBoundary(h)) cut(listOf(other.position2(other.origin[h]), other.position2(other.target(h))))
}

// the faces of this cut along other, by whether they are in it, and those of other along the rim of this, by whether they are in this, that keep holds for, as one mesh joined where they meet
private fun HalfEdgeMesh.laidOver(other: HalfEdgeMesh, keepThis: (Boolean) -> Boolean, keepOther: ((Boolean) -> Boolean)?): HalfEdgeMesh {
    val a = copy().also { it.overlay(other) }
    val inOther = other.flatIndex()
    val parts = ArrayList<Pair<HalfEdgeMesh, List<Int>>>()
    parts += a to a.faceList.filter { keepThis(inOther.placeOf(a.pointInFace(it)) != null) }
    if (keepOther != null) {
        val b = other.copy().also { it.overlay(this, rimOnly = true) }
        val inThis = flatIndex()
        parts += b to b.faceList.filter { keepOther(inThis.placeOf(b.pointInFace(it)) != null) }
    }
    val all = parts.flatMap { (m, _) -> m.vertexList.map { m.position2(it) } }
    val size = if (all.isEmpty()) 1.0 else (Vector2(all.maxOf { it.x }, all.maxOf { it.y }) - Vector2(all.minOf { it.x }, all.minOf { it.y })).length
    // vertices at one place are one: those along where the two meet were made twice
    val grid = 1e-7 * size
    val places = ArrayList<Vector2>(); val cells = HashMap<Pair<Long, Long>, MutableList<Int>>()
    fun vertex(p: Vector2): Int {
        val x = kotlin.math.floor(p.x / grid).toLong(); val y = kotlin.math.floor(p.y / grid).toLong()
        for (i in -1L..1L) for (j in -1L..1L) for (o in cells[x + i to y + j] ?: continue) if ((places[o] - p).length <= grid) return o
        cells.getOrPut(x to y) { ArrayList() } += places.size
        places += p
        return places.size - 1
    }
    val polygons = ArrayList<IntArray>(); val groups = ArrayList<Int>(); val uv = ArrayList<List<Vector2>>()
    val textured = parts.all { it.first.texCoords != null }
    // the colors and the layers go along: each vertex those of the vertices it is made of, each face those of its face
    val made = ArrayList<MutableSet<Pair<HalfEdgeMesh, Int>>>(); val faceOf = ArrayList<Pair<HalfEdgeMesh, Int>>()
    for ((k, part) in parts.withIndex()) for (f in part.second) {
        val round = part.first.faceEdges(f)
        val corners = round.map { h -> vertex(part.first.position2(part.first.origin[h])).also { v -> while (made.size <= v) made.add(LinkedHashSet()); made[v] += part.first to part.first.origin[h] } }
        val kept = corners.indices.filter { corners[it] != corners[(it + 1) % corners.size] }
        if (kept.size < 3) continue
        polygons += IntArray(kept.size) { corners[kept[it]] }; groups += k; uv += kept.map { part.first.texCoord(round[it]) }; faceOf += part.first to f
    }
    val (colors, layers) = carried(made.map { from -> from.map { (m, v) -> MadeOf(m, intArrayOf(v), doubleArrayOf(1.0)) } }, faceOf)
    return HalfEdgeMesh.of(places.map { Vector3(it.x, it.y, 0.0) }, polygons, uv.takeIf { textured }, groups, colors = colors, layersOf = layers, vertexOf = places.indices.toList(), faceOf = faceOf.indices.toList())
}

/**
 * two flat meshes as one, this and [other]: the faces of this, cut along the edges of the other where they lie over
 * each other, and those of the other outside this, cut along its rim, joined along it. The faces of this are of
 * group 0, those of the other of group 1; each has the layers for faces of the face it is of, and each vertex the
 * color and the layers for vertices of those it is made of, the mean of both where the two meet. So for
 * [flatSubtract] and [flatIntersect]
 */
fun HalfEdgeMesh.flatUnion(other: HalfEdgeMesh): HalfEdgeMesh = laidOver(other, { true }, { !it })

/** this flat mesh without what of it is under [other], another: cut along its edges, and its faces outside it */
fun HalfEdgeMesh.flatSubtract(other: HalfEdgeMesh): HalfEdgeMesh = laidOver(other, { !it }, null)

/** what of this flat mesh is under [other], another: cut along its edges, and its faces within it */
fun HalfEdgeMesh.flatIntersect(other: HalfEdgeMesh): HalfEdgeMesh = laidOver(other, { it }, null)

/**
 * the dual of a flat mesh, as far as its rim: a cell for each of its vertices, round the middles of the faces about
 * it, and for a vertex on the rim from itself by way of the middles of the two edges of the rim there; the cells
 * fill what this fills. With [circumcentres] they are those of Voronoi, each what is nearer its vertex than any
 * other, as far as the rim: round the middles of the circles through the corners of the triangles of Delaunay of
 * the same vertices and rim, those of a copy made so by [beautify]; for a triangle so blunt that the middle of its
 * circle is outside the mesh, beyond an edge of the rim or across a hole, the middle of its long edge. The cells are in the order of
 * [vertexList], the face of each the place its vertex has in that
 */
fun HalfEdgeMesh.flatDual(circumcentres: Boolean = false): HalfEdgeMesh {
    // what is nearest each vertex is told by the triangles of Delaunay of the same vertices, whatever triangles this has
    if (circumcentres) copy().let { if (it.beautify() > 0) return it.flatDual(true) }
    val points = ArrayList<Vector2>()
    val ofFace = HashMap<Int, Int>(); val ofEdge = HashMap<Int, Int>()
    fun middle(f: Int): Vector2 {
        val round = faceVertices(f).map { position2(it) }
        if (circumcentres && round.size == 3) {
            val (a, b, c) = round
            val d = 2.0 * (a.x * (b.y - c.y) + b.x * (c.y - a.y) + c.x * (a.y - b.y))
            if (kotlin.math.abs(d) > 1e-12) return Vector2(
                (a.squaredLength * (b.y - c.y) + b.squaredLength * (c.y - a.y) + c.squaredLength * (a.y - b.y)) / d,
                (a.squaredLength * (c.x - b.x) + b.squaredLength * (a.x - c.x) + c.squaredLength * (b.x - a.x)) / d)
        }
        return round.fold(Vector2.ZERO) { sum, p -> sum + p } / round.size.toDouble()
    }
    fun edgeMiddle(h: Int) = ofEdge.getOrPut(h and 1.inv()) { points.size.also { points += (position2(origin[h]) + position2(target(h))) * 0.5 } }
    val within by lazy { flatIndex() }
    // of a triangle that is blunt the middle of its circle is beyond its long edge, and where that is beyond the rim too, as across an edge of the rim or a hole, the middle of that edge then, which is where what is nearest its corners ends within the mesh
    fun blunt(f: Int): Int? {
        if (!circumcentres || sides(f) != 3) return null
        val long = faceEdges(f).maxBy { (position2(target(it)) - position2(origin[it])).squaredLength }
        val across = position2(origin[prev[long]])
        if ((position2(origin[long]) - across).dot(position2(target(long)) - across) >= 0.0) return null
        return long.takeIf { isBoundary(it) || within.placeOf(middle(f)) == null }
    }
    fun faceMiddle(f: Int) = ofFace.getOrPut(f) { blunt(f)?.let { edgeMiddle(it) } ?: points.size.also { points += middle(f) } }
    val cells = ArrayList<IntArray>()
    for (v in vertexList) {
        val out = outgoing(v)
        val open = out.indexOfFirst { face[it] < 0 }
        val cell = if (open < 0) out.map { faceMiddle(face[it]) } else {
            // from the rim round to the rim, the way the faces go: the vertex, the edge after the gap, the faces, the edge before it
            val round = out.drop(open) + out.take(open)
            listOf(points.size.also { points += position2(v) }, edgeMiddle(round[1])) + round.drop(1).map { faceMiddle(face[it]) } + edgeMiddle(round[0])
        }
        val kept = cell.indices.filter { (points[cell[it]] - points[cell[(it + 1) % cell.size]]).length > 1e-12 }
        // a cell of no size, as of a vertex with one face in a corner of no width, is still a cell, so that they stay in the order of the vertices
        cells += if (kept.size < 3) IntArray(cell.size) { cell[it] } else IntArray(kept.size) { cell[kept[it]] }
    }
    // as they are, going round as the faces of this do: one that crosses itself, by the middle of a circle outside its triangle, is not to be turned about
    return HalfEdgeMesh.of(points.map { Vector3(it.x, it.y, 0.0) }, cells)
}

/**
 * how much the place [p] is of each corner of the polygon [cage]: the mean value coordinates of Floater, as
 * Hormann and Floater give them in Mean Value Coordinates for Arbitrary Planar Polygons, 2006. They add up to 1,
 * the corners by them are p, and they go smoothly from place to place, within the cage and outside it; a cage
 * that bulges inwards is as good as one that does not
 */
fun meanValueWeights(cage: List<Vector2>, p: Vector2): DoubleArray {
    val n = cage.size
    val s = cage.map { it - p }
    val r = s.map { it.length }
    val weights = DoubleArray(n)
    val tan = DoubleArray(n)
    for (i in 0 until n) {
        val j = (i + 1) % n
        if (r[i] < 1e-12) return weights.also { it[i] = 1.0 }
        val cross = s[i].x * s[j].y - s[i].y * s[j].x
        val dot = s[i].dot(s[j])
        // on the edge from i to the next: between the two, by how far along
        if (kotlin.math.abs(cross) < 1e-12 * (r[i] * r[j] + 1e-300) && dot < 0.0) return weights.also { it[i] = r[j] / (r[i] + r[j]); it[j] = r[i] / (r[i] + r[j]) }
        tan[i] = if (kotlin.math.abs(cross) < 1e-300) 0.0 else (r[i] * r[j] - dot) / cross
    }
    var sum = 0.0
    for (i in 0 until n) { weights[i] = (tan[(i + n - 1) % n] + tan[i]) / r[i]; sum += weights[i] }
    for (i in 0 until n) weights[i] /= sum
    return weights
}

/**
 * a flat mesh bent by a cage: each vertex, which is so much of each corner of the polygon [cage] by
 * [meanValueWeights], put where it is that much of the corners of [moved], the cage as it is moved
 */
fun HalfEdgeMesh.warpByCage(cage: List<Vector2>, moved: List<Vector2>) {
    require(cage.size == moved.size) { "a cage moved has as many corners as it had" }
    for (v in vertexList) {
        val weights = meanValueWeights(cage, position2(v))
        position2(v, moved.indices.fold(Vector2.ZERO) { sum, i -> sum + moved[i] * weights[i] })
    }
}

/**
 * the edges of a flat mesh as bars, [radius] to either side of each, all of them one shape: its outlines, those of
 * holes going round the other way; the two dimensional [wireframe]. The bars meet in sharp corners, as what each
 * face leaves when its outline is moved in by the radius, by the straight skeleton of [offsetOutlines], and a face
 * with no room for that leaves no hole. Of the edges [edges] only, where given: a bar that ends where no other does
 * ends square, the radius beyond its vertex, and edges that do not hang together are shapes apart, unless they
 * are near enough to meet
 */
fun HalfEdgeMesh.flatWireframeOutlines(radius: Double, edges: Collection<Int>? = null): List<List<Vector2>> {
    val chosen = (edges ?: edgeList).mapTo(HashSet()) { it and 1.inv() }
    val all = vertexList.map { position2(it) }
    if (all.isEmpty() || chosen.isEmpty()) return emptyList()
    val size = (Vector2(all.maxOf { it.x }, all.maxOf { it.y }) - Vector2(all.minOf { it.x }, all.minOf { it.y })).length
    // the width of the end of a bar before it is moved out: less than what is taken as no distance
    val tip = 5e-8 * size
    val left = chosen.flatMapTo(LinkedHashSet()) { listOf(it, it xor 1) }
    // the parts of the plane that the chosen edges leave: faces with no chosen edge between them are of one, and all that is outside the mesh is one with what it lies along
    val part = IntArray(faces + 1) { it }
    fun partOf(f: Int): Int { var p = if (f < 0) faces else f; while (part[p] != p) { part[p] = part[part[p]]; p = part[p] }; return p }
    for (h in edgeList) if (h !in chosen) part[partOf(face[h])] = partOf(face[twin(h)])
    val around = LinkedHashMap<Int, MutableList<List<Vector2>>>()
    // round each part, along the chosen edges with it to the left: from each to the next of them round the vertex it comes to
    while (left.isNotEmpty()) {
        val loop = ArrayList<Vector2>()
        var h = left.first()
        val of = partOf(face[h])
        while (left.remove(h)) {
            loop += position2(origin[h])
            var o = twin(h)
            do { o = next[twin(o)] } while ((o and 1.inv()) !in chosen)
            // back along the edge it came by: round its end, to the right twice
            if (o == twin(h)) (position2(target(h)) - position2(origin[h])).normalized.let { d -> loop += position2(target(h)) - Vector2(d.y, -d.x) * tip }
            h = o
        }
        if (loop.size >= 3) around.getOrPut(of) { ArrayList() } += loop
    }
    // the outlines of one part are moved in together, as those of bars that do not hang together can meet in it
    val outlines = around.values.flatMap { loops -> movedIn(loops, radius, size).map { it.reversed() } }
    // without points twice, and without those along a straight stretch, as where two bars go on in one line
    fun tidy(loop: List<Vector2>): List<Vector2> {
        val apart = ArrayList<Vector2>()
        for (p in loop) if (apart.isEmpty() || (p - apart.last()).length > 1e-7 * size) apart += p
        while (apart.size > 1 && (apart.first() - apart.last()).length <= 1e-7 * size) apart.removeAt(apart.size - 1)
        var i = 0
        while (apart.size >= 3 && i < apart.size) {
            val a = apart[(i + apart.size - 1) % apart.size]; val b = apart[i]; val c = apart[(i + 1) % apart.size]
            if (kotlin.math.abs((b.x - a.x) * (c.y - b.y) - (b.y - a.y) * (c.x - b.x)) <= 1e-9 * size * ((b - a).length + (c - b).length)) apart.removeAt(i) else i++
        }
        return apart
    }
    return outlines.map { tidy(it) }.filter { it.size >= 3 }
}

/**
 * the edges of a flat mesh as bars that are one flat mesh, of the outlines of [flatWireframeOutlines]: each bar a
 * quad along its edge, or [segments] of them, from where it meets the bars beside it at the one vertex to where it
 * does at the other, and at each vertex where three bars or more meet a face between their corners, the joint; a
 * bar that ends where no other does has a square face beyond its vertex for one. The bars are of group 0, the
 * joints of group 1, [selectGroup]; the faces of the bars first, in the order of the edges. That is so where the
 * bars have room: where they are so wide that a face has none for its hole, or the corner of two reaches into
 * another bar, and whenever a [size] is given, it is the outlines filled with triangles, by [ofShape], all of group 0
 */
fun HalfEdgeMesh.flatWireframe(radius: Double, edges: Collection<Int>? = null, segments: Int = 1, size: Double? = null): HalfEdgeMesh {
    val outlines = flatWireframeOutlines(radius, edges)
    fun areaOf(l: List<Vector2>) = l.indices.sumOf { l[it].x * l[(it + 1) % l.size].y - l[it].y * l[(it + 1) % l.size].x } / 2.0
    if (size == null) barsAndJoints(radius, edges, segments)?.let { made ->
        // as much as the outlines hold: nothing of it lies over anything else of it
        val all = outlines.sumOf { areaOf(it) }
        if (kotlin.math.abs(made.faceList.sumOf { made.flatArea(it) } - all) <= 1e-6 * all) return made
    }
    return HalfEdgeMesh.ofShape(Shape(outlines.map { ShapeContour.fromPoints(it, closed = true) }), size = size)
}

// the bars of flatWireframe as quads and their joints as faces, as they are where nothing gets in the way of anything; or nothing where a face of it would be turned over
private fun HalfEdgeMesh.barsAndJoints(radius: Double, edges: Collection<Int>?, segments: Int): HalfEdgeMesh? {
    val chosen = (edges ?: edgeList).map { it and 1.inv() }.distinct()
    val among = chosen.toHashSet()
    val points = ArrayList<Vector2>()
    // at each vertex its bars, the way round the faces go, and for each the corner to its left, where it meets the next, and the one to its right, where it meets the one before
    val leftOf = HashMap<Int, Int>(); val rightOf = HashMap<Int, Int>()
    val joints = ArrayList<IntArray>()
    fun way(h: Int) = (position2(target(h)) - position2(origin[h])).normalized
    for (v in chosen.flatMap { listOf(origin[it], target(it)) }.distinct()) {
        val out = outgoing(v).filter { (it and 1.inv()) in among }
        val at = position2(v)
        if (out.size == 1) {
            // alone: square, the radius beyond the vertex
            val d = way(out[0]); val n = Vector2(-d.y, d.x)
            val first = points.size
            points += at - n * radius; points += at + n * radius; points += at - d * radius + n * radius; points += at - d * radius - n * radius
            rightOf[out[0]] = first; leftOf[out[0]] = first + 1
            joints += intArrayOf(first, first + 1, first + 2, first + 3)
            continue
        }
        val corners = out.indices.map { i ->
            val a = way(out[i]); val b = way(out[(i + 1) % out.size])
            // as far from the one as from the other, between them: where the left side of the one meets the right side of the next
            val na = Vector2(-a.y, a.x); val nb = Vector2(-b.y, b.x)
            val det = na.x * nb.y - na.y * nb.x
            points.size.also { points += if (kotlin.math.abs(det) < 1e-9) at + na * radius else at + Vector2(nb.y + na.y, -nb.x - na.x) * (radius / det) }
        }
        for (i in out.indices) { leftOf[out[i]] = corners[i]; rightOf[out[i]] = corners[(i + out.size - 1) % out.size] }
        if (out.size >= 3) joints += corners.toIntArray()
    }
    val bars = ArrayList<IntArray>()
    for (h in chosen) {
        val t = twin(h)
        // along its right side and back along its left
        val from = rightOf.getValue(h); val to = leftOf.getValue(t); val back = rightOf.getValue(t); val home = leftOf.getValue(h)
        var right = from; var left = home
        for (k in 1..segments) {
            val nextRight = if (k == segments) to else points.size.also { points += points[from].mix(points[to], k / segments.toDouble()) }
            val nextLeft = if (k == segments) back else points.size.also { points += points[home].mix(points[back], k / segments.toDouble()) }
            bars += intArrayOf(right, nextRight, nextLeft, left)
            right = nextRight; left = nextLeft
        }
    }
    fun area(p: IntArray) = p.indices.sumOf { points[p[it]].x * points[p[(it + 1) % p.size]].y - points[p[it]].y * points[p[(it + 1) % p.size]].x }
    if ((bars + joints).any { area(it) <= 0.0 }) return null
    val made = runCatching { HalfEdgeMesh.ofFlat(points, bars + joints) }.getOrNull() ?: return null
    for ((i, f) in made.faceList.withIndex()) made.group(f, if (i < bars.size) 0 else 1)
    return made
}

/**
 * the edges of a flat mesh, or of them [edges], each as a bar of its own from vertex to vertex, [radius] to either
 * side and of [segments] quads along it, for what bends them afterwards: a flat mesh, the bars at a vertex lying
 * over each other; the two dimensional [struts]. The faces of each edge after those of the one before
 */
fun HalfEdgeMesh.flatStruts(radius: Double, edges: Collection<Int>? = null, segments: Int = 1): HalfEdgeMesh {
    val points = ArrayList<Vector2>(); val quads = ArrayList<IntArray>()
    for (h in (edges ?: edgeList).map { it and 1.inv() }.distinct()) {
        val a = position2(origin[h]); val b = position2(target(h))
        val across = (b - a).normalized.let { Vector2(-it.y, it.x) } * radius
        val first = points.size
        for (k in 0..segments) (k / segments.toDouble()).let { points += a.mix(b, it) - across; points += a.mix(b, it) + across }
        for (k in 0 until segments) quads += intArrayOf(first + 2 * k, first + 2 * k + 2, first + 2 * k + 3, first + 2 * k + 1)
    }
    return HalfEdgeMesh.ofFlat(points.ifEmpty { listOf(Vector2.ZERO) }, quads)
}

/**
 * a polygon of [sides] sides about each vertex of a flat mesh, or about each of [vertices], [radius] to its
 * corners, turned by [turn] of a side: a flat mesh, a face each; the two dimensional [joints]
 */
fun HalfEdgeMesh.flatJoints(radius: Double, sides: Int = 6, vertices: Collection<Int>? = null, turn: Double = 0.0): HalfEdgeMesh {
    val points = ArrayList<Vector2>(); val polygons = ArrayList<IntArray>()
    for (v in vertices ?: vertexList) {
        val first = points.size
        for (k in 0 until sides) (2.0 * kotlin.math.PI * (k + turn) / sides).let { points += position2(v) + Vector2(kotlin.math.cos(it), kotlin.math.sin(it)) * radius }
        polygons += IntArray(sides) { first + it }
    }
    return HalfEdgeMesh.ofFlat(points.ifEmpty { listOf(Vector2.ZERO) }, polygons)
}

/** the format of the vertices of [toFlatTriangles]: where, the texture coordinate, the color */
val flatVertexFormat = vertexFormat { position(3); textureCoordinate(2); color(4) }

/**
 * a flat mesh, or of it the faces [which], as triangles for the drawer, three vertices each, see [flatVertexFormat]:
 * each vertex where it is, with its texture coordinate and its color, white where it has none, and with [faceColor]
 * times what that gives for its face; the colors linear, as a shade style of the drawer takes them. Drawn with
 * `drawer.vertexBuffer(it, DrawPrimitive.TRIANGLES)` and a shade style that takes `va_color` or `va_texCoord0`.
 * To be closed when done with
 */
fun HalfEdgeMesh.toFlatTriangles(which: Collection<Int>? = null, faceColor: ((Int) -> ColorRGBa)? = null): VertexBuffer {
    val corners = ArrayList<Pair<Int, ColorRGBa>>()
    for (f in which ?: faceList) {
        val tint = faceColor?.invoke(f)?.toLinear() ?: ColorRGBa.WHITE
        ears(f) { a, b, c -> corners += a to tint; corners += b to tint; corners += c to tint }
    }
    val buffer = vertexBuffer(flatVertexFormat, corners.size.coerceAtLeast(3))
    buffer.put {
        for ((h, tint) in corners) {
            write(Vector3(positions[origin[h] * 3], positions[origin[h] * 3 + 1], 0.0))
            write(texCoord(h))
            val own = if (colors != null) color(origin[h]) else ColorRGBa.WHITE
            write(org.openrndr.math.Vector4(own.r * tint.r, own.g * tint.g, own.b * tint.b, own.alpha * tint.alpha))
        }
        // where there is nothing, one triangle of no size
        if (corners.isEmpty()) repeat(3) { write(Vector3.ZERO); write(Vector2.ZERO); write(org.openrndr.math.Vector4.ZERO) }
    }
    return buffer
}
