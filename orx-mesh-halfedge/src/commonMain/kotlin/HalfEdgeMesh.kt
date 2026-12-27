package org.openrndr.extra.mesh.halfedge

import org.openrndr.color.ColorRGBa
import org.openrndr.color.Linearity
import org.openrndr.math.Vector2
import org.openrndr.math.Vector3

/**
 * A mesh of polygons that knows what is next to what, as half-edges: every edge two half-edges, one each way, each with
 * the vertex it leaves, the face on its left, and the half-edges after and before it round that face. In flat arrays,
 * as a mesh for the GPU is: a position for each vertex, three doubles, so that what is cut and joined again meets, and where
 * there are texture coordinates one for each half-edge, two floats, that of the corner of its face at the vertex it
 * leaves, so that a vertex has as many as a MeshData has vertices at its place, along a seam or at the corner of a
 * box. Each face has a [group], a number to tell faces apart by, as for their materials, and where it is painted each
 * vertex a color, [colors]; what else is to be kept for each vertex or each face, weights, heights, marks, is kept in
 * a [Layer] of numbers, see [layer]. Normals it has none, as they follow from its shape: [toMeshData] makes them.
 *
 * A half-edge is a number; its twin, the other half of its edge, is the number next to it, [twin], so that the two of
 * an edge are 2e and 2e + 1. Where the mesh is open, the half-edges along its rim have no face, -1, and go round the
 * hole as those of a face go round it, the other way, so that everything here has a next and a twin and no operation
 * needs to ask whether it is at the rim.
 *
 * A face is one loop of half-edges. A face with a hole in it is one loop too: it goes round its outline, in along a
 * bridge, an edge with the face on both its sides, round the hole and back out along the bridge, see [isBridge]; so
 * every operator and everything that goes round a face takes such faces as they are. [ofLoops] makes the bridges.
 *
 * It is changed by four Euler operators, each undoing another, which keep it a mesh whatever is done with them:
 * [splitVertex] and [collapseEdge] make and take away a vertex and an edge, [splitFace] and [joinFaces] an edge and a
 * face. [splitEdge] is a splitVertex. What changes its shape as a whole is written with those alone: [subdivide],
 * [extrude], [triangulate], the joinFaces of a region; [smooth] moves its vertices and changes nothing else.
 * [deleteFace] is no Euler operator: it opens the surface. Vertices, edges and faces taken away
 * leave their numbers unused; those that stay keep theirs, until [compact].
 *
 * The operators are in this file; what is written with them is in the files beside it, by what it is for: triangles,
 * modelling, subdividing, cutting, deforming, remeshing, building, and what can be asked of a mesh.
 */
class HalfEdgeMesh {
    /** the vertex each half-edge leaves, or -1 for one that was taken away; the half-edges after and before it; its face, or -1 at the rim */
    var origin = IntArray(64) ; internal set
    var next = IntArray(64) ; internal set
    var prev = IntArray(64) ; internal set
    var face = IntArray(64) ; internal set
    /** how many half-edges there are or were: twice the edges */
    var halfEdges = 0 ; internal set

    /** for each half-edge the texture coordinate of its face at the vertex it leaves, two floats, where there are any */
    var texCoords: FloatArray? = null ; internal set

    /** for each vertex its position, three doubles, and a half-edge that leaves it, or -1 for none */
    var positions = DoubleArray(96) ; internal set
    var out = IntArray(32) ; internal set
    var vertices = 0 ; internal set
    /** for each vertex its color, four floats, red, green, blue and alpha, linear, where there are any; a vertex made of another has that one's, one put on an edge what is between its ends */
    var colors: FloatArray? = null ; internal set

    /** for each face one of its half-edges, or -1 for one that was taken away */
    var edge = IntArray(32) ; internal set
    var faces = 0 ; internal set
    /** for each face its group, a number of the caller's to tell faces apart by: 0 until it is given another; a face cut off another has that one's */
    var groups = IntArray(32) ; internal set

    /**
     * the layers of numbers of the caller's, by their names, see [layer]
     */
    val layers = LinkedHashMap<String, Layer>()

    /**
     * the layer of the name [name], made where there is none: [size] numbers for each vertex, or for each face when
     * [of] says so, nothing to begin with. They go along with what the operators make: a vertex made of another has
     * its numbers, one put on an edge what is between those of its ends, a face cut off another those of that one;
     * and through [copy], [compact] and what rips, welds and turns this. A mesh built anew of this, as by
     * [solidified], has none; the booleans keep them, see [union]
     */
    fun layer(name: String, of: Elements = Elements.VERTICES, size: Int = 1): Layer = layers.getOrPut(name) {
        require(of != Elements.EDGES) { "a layer for vertices or for faces" }
        Layer(name, of, size).also { it.values = FloatArray((if (of == Elements.VERTICES) out.size else edge.size) * size) }
    }.also { require(it.of == of && it.size == size) { "the layer $name is of ${it.size} for each of ${it.of}" } }

    // all that a vertex has but its place, as the mean of that of others
    internal fun blendVertex(to: Int, of: Collection<Int>) {
        if (of.isEmpty()) return
        if (colors != null) color(to, meanColor(of))
        for (l in layers.values) if (l.of == Elements.VERTICES) for (k in 0 until l.size) l.values[to * l.size + k] = (of.sumOf { l.values[it * l.size + k].toDouble() } / of.size).toFloat()
    }

    // all that a vertex has but its place, from one to another
    internal fun copyVertex(from: Int, to: Int) {
        colors?.let { for (k in 0 until 4) it[to * 4 + k] = it[from * 4 + k] }
        for (l in layers.values) if (l.of == Elements.VERTICES) for (k in 0 until l.size) l.values[to * l.size + k] = l.values[from * l.size + k]
    }

    /**
     * how near is the same place, for what cuts and joins: a millionth of a meter. For a mesh much larger or smaller
     * than a meter or so, about a millionth of its size
     */
    var tolerance = 1e-6

    fun twin(h: Int) = h xor 1
    /** the vertex a half-edge arrives at */
    fun target(h: Int) = origin[h xor 1]
    /** the half-edge after [h] of those that leave its vertex, going round the vertex */
    fun around(h: Int) = prev[h] xor 1

    fun position(v: Int) = Vector3(positions[v * 3], positions[v * 3 + 1], positions[v * 3 + 2])
    fun position(v: Int, p: Vector3) { positions[v * 3] = p.x; positions[v * 3 + 1] = p.y; positions[v * 3 + 2] = p.z }
    fun group(f: Int) = groups[f]
    fun group(f: Int, g: Int) { groups[f] = g }
    /** the color of a vertex, linear; white where there are none */
    fun color(v: Int) = colors?.let { ColorRGBa(it[v * 4].toDouble(), it[v * 4 + 1].toDouble(), it[v * 4 + 2].toDouble(), it[v * 4 + 3].toDouble(), Linearity.LINEAR) } ?: ColorRGBa.WHITE.toLinear()
    fun color(v: Int, c: ColorRGBa) {
        val to = colors ?: FloatArray(out.size * 4) { 1.0f }.also { colors = it }
        c.toLinear().let { to[v * 4] = it.r.toFloat(); to[v * 4 + 1] = it.g.toFloat(); to[v * 4 + 2] = it.b.toFloat(); to[v * 4 + 3] = it.alpha.toFloat() }
    }
    /** the mean of the colors of the vertices [of] */
    fun meanColor(of: Collection<Int>): ColorRGBa {
        var r = 0.0; var g = 0.0; var b = 0.0; var a = 0.0
        for (v in of) color(v).let { r += it.r; g += it.g; b += it.b; a += it.alpha }
        val n = of.size.coerceAtLeast(1).toDouble()
        return ColorRGBa(r / n, g / n, b / n, a / n, Linearity.LINEAR)
    }
    /** a color given to every vertex, by [of] it */
    fun mapColors(of: (Int) -> ColorRGBa) { for (v in vertexList) color(v, of(v)) }
    fun texCoord(h: Int) = texCoords?.let { Vector2(it[h * 2].toDouble(), it[h * 2 + 1].toDouble()) } ?: Vector2.ZERO
    fun texCoord(h: Int, t: Vector2) { texCoords?.let { it[h * 2] = t.x.toFloat(); it[h * 2 + 1] = t.y.toFloat() } }

    /** the vertices, the faces and the edges, one half-edge of each, that there are */
    val vertexList get() = (0 until vertices).filter { out[it] >= 0 }
    val faceList get() = (0 until faces).filter { edge[it] >= 0 }
    val edgeList get() = (0 until halfEdges step 2).filter { origin[it] >= 0 }

    /** the half-edges round the face or the hole that [h] is of, from h */
    fun loop(h: Int): List<Int> = generateSequence(h) { next[it].takeIf { n -> n != h } }.toList()
    fun faceEdges(f: Int) = loop(edge[f])
    fun faceVertices(f: Int) = faceEdges(f).map { origin[it] }
    /** the half-edges that leave [v], round it */
    fun outgoing(v: Int): List<Int> = if (out[v] < 0) emptyList() else generateSequence(out[v]) { around(it).takeIf { n -> n != out[v] } }.toList()
    /** each half-edge round the face or the hole that [h] is of, from h, and each that leaves [v], round it: as [loop] and [outgoing] give them, without a list made */
    inline fun forLoop(h: Int, each: (Int) -> Unit) { var e = h; do { each(e); e = next[e] } while (e != h) }
    inline fun forOutgoing(v: Int, each: (Int) -> Unit) { val first = out[v]; if (first < 0) return; var e = first; do { each(e); e = prev[e] xor 1 } while (e != first) }
    /** how many edges a vertex has, how many sides a face, and whether a vertex is on a rim */
    fun valence(v: Int): Int { var n = 0; forOutgoing(v) { n++ }; return n }
    fun sides(f: Int): Int { var n = 0; forLoop(edge[f]) { n++ }; return n }
    fun isOnRim(v: Int): Boolean { forOutgoing(v) { if (face[it] < 0 || face[it xor 1] < 0) return true }; return false }
    fun isBoundary(h: Int) = face[h] < 0 || face[h xor 1] < 0
    /** whether the edge of [h] has one face on both its sides: a bridge to a hole in that face */
    fun isBridge(h: Int) = face[h] >= 0 && face[h] == face[h xor 1]

    /** the normal at a vertex: that of the faces about it, the larger counting for more */
    fun vertexNormal(v: Int): Vector3 {
        var n = Vector3.ZERO
        forOutgoing(v) { h -> if (face[h] >= 0) n += faceNormal(face[h]) }
        return n.normalized
    }

    /**
     * the normal at a vertex with each face about it counting by the angle of its corner there, so that it does not
     * depend on how the faces about it are cut up: of two triangles that are one flat quad the normal is that of the quad
     */
    fun vertexNormalByAngle(v: Int): Vector3 {
        var n = Vector3.ZERO
        forOutgoing(v) { h ->
            if (face[h] >= 0) {
                val p = position(v); val a = (position(target(h)) - p).normalized; val b = (position(origin[prev[h]]) - p).normalized
                n += faceNormal(face[h]).normalized * kotlin.math.acos(a.dot(b).coerceIn(-1.0, 1.0))
            }
        }
        return n.normalized
    }

    /** texture coordinates given to every corner of every face, by [of] its half-edge */
    fun mapTexCoords(of: (Int) -> Vector2) {
        texCoords = FloatArray(origin.size * 2)
        for (h in 0 until halfEdges) if (origin[h] >= 0 && face[h] >= 0) texCoord(h, of(h))
    }

    /** the normal of a face, as long as twice its area, by the method of Newell, and its middle */
    fun faceNormal(f: Int): Vector3 {
        var n = Vector3.ZERO
        var h = edge[f]
        do { n += position(origin[h]).cross(position(target(h))); h = next[h] } while (h != edge[f])
        return n
    }
    fun faceMiddle(f: Int): Vector3 {
        var m = Vector3.ZERO; var count = 0
        var h = edge[f]
        do { m += position(origin[h]); count++; h = next[h] } while (h != edge[f])
        return m / count.toDouble()
    }

    fun addVertex(p: Vector3): Int {
        if (vertices == out.size) {
            out = out.copyOf(vertices * 2); positions = positions.copyOf(vertices * 6); colors = colors?.copyOf(vertices * 8)
            for (l in layers.values) if (l.of == Elements.VERTICES) l.values = l.values.copyOf(vertices * 2 * l.size)
        }
        val v = vertices++
        out[v] = -1
        colors?.let { for (k in 0 until 4) it[v * 4 + k] = 1.0f }
        for (l in layers.values) if (l.of == Elements.VERTICES) for (k in 0 until l.size) l.values[v * l.size + k] = 0.0f
        position(v, p)
        return v
    }

    // an edge from a to b, as its half-edge from a, linked to nothing yet
    internal fun addEdge(a: Int, b: Int): Int {
        if (halfEdges == origin.size) { origin = origin.copyOf(halfEdges * 2); next = next.copyOf(halfEdges * 2); prev = prev.copyOf(halfEdges * 2); face = face.copyOf(halfEdges * 2); texCoords = texCoords?.copyOf(halfEdges * 4) }
        val h = halfEdges
        halfEdges += 2
        origin[h] = a; origin[h + 1] = b; face[h] = -1; face[h + 1] = -1
        return h
    }

    // a face round the loop of h
    internal fun addFace(h: Int): Int {
        if (faces == edge.size) {
            edge = edge.copyOf(faces * 2); groups = groups.copyOf(faces * 2)
            for (l in layers.values) if (l.of == Elements.FACES) l.values = l.values.copyOf(faces * 2 * l.size)
        }
        val f = faces++
        edge[f] = h
        groups[f] = 0
        for (l in layers.values) if (l.of == Elements.FACES) for (k in 0 until l.size) l.values[f * l.size + k] = 0.0f
        for (e in loop(h)) face[e] = f
        return f
    }

    internal fun link(a: Int, b: Int) { next[a] = b; prev[b] = a }

    /**
     * a vertex split in two with an edge between them: of the half-edges that leave it, those from [a] round to before
     * [b], see [around], leave the new vertex, which is where it was, and the new edge lies between the faces before a
     * and before b. With a and b the same, none of them: the new vertex at the end of an edge of its own into the face
     * of a. Gives the half-edge from the vertex to the new one; its texture coordinates are those of the corners it
     * is in. Undone by [collapseEdge]
     */
    fun splitVertex(a: Int, b: Int): Int {
        val v = origin[a]
        require(origin[b] == v) { "half-edges of two vertices" }
        val w = addVertex(position(v))
        copyVertex(v, w)
        val n = addEdge(v, w)
        if (a == b) {
            val before = prev[a]
            texCoord(n, texCoord(a)); texCoord(n + 1, texCoord(a))
            link(before, n); link(n, n + 1); link(n + 1, a)
            face[n] = face[a]; face[n + 1] = face[a]
        } else {
            var h = a
            while (h != b) { origin[h] = w; h = around(h) }
            val intoV = twin(b); val intoW = twin(a)
            val afterV = next[intoV]; val afterW = next[intoW]
            texCoord(n, texCoord(afterV)); texCoord(n + 1, texCoord(afterW))
            link(intoV, n); link(n, afterV); face[n] = face[intoV]
            link(intoW, n + 1); link(n + 1, afterW); face[n + 1] = face[intoW]
        }
        out[v] = n; out[w] = n + 1
        return n
    }

    /**
     * an edge taken away and its two vertices made one, that which [h] leaves, which keeps its place; a face left with
     * two edges by it is taken away too, its two edges made one. Gives the vertex. Undoes [splitVertex]. It leaves a
     * mesh only where [canCollapse]
     */
    fun collapseEdge(h: Int): Int {
        val t = twin(h); val v = origin[h]; val w = origin[t]
        for (o in outgoing(w)) origin[o] = v
        val left = listOf(next[h], next[t])
        for (e in listOf(h, t)) {
            link(prev[e], next[e])
            if (face[e] >= 0) edge[face[e]] = next[e]
            origin[e] = -1
        }
        out[v] = left[1]; out[w] = -1
        // a face left with two edges goes, and its edge that stays is of the face next to it then: with the corner that face had there
        for (e in left) if (next[next[e]] == e && next[e] != e) { texCoord(e, texCoord(twin(next[e]))); joinFaces(twin(next[e])) }
        return v
    }

    /**
     * whether the edge of [h] can be collapsed and what is left be a surface still: its two vertices have no neighbours
     * in common but those across the triangles on its two sides, and it does not go across from rim to rim, the link
     * condition of Dey, Edelsbrunner, Guha and Nekhayev, Topology Preserving Edge Contraction, 1999
     */
    fun canCollapse(h: Int): Boolean {
        val a = outgoing(origin[h]); val b = outgoing(target(h))
        val near = a.map { target(it) }.toSet()
        val triangles = listOf(h, twin(h)).count { face[it] >= 0 && next[next[next[it]]] == it }
        return b.count { target(it) in near } == triangles && (isBoundary(h) || !(a.any { isBoundary(it) } && b.any { isBoundary(it) }))
    }

    /**
     * a vertex put on the edge of [h], [t] of the way along it, the texture coordinate as far between: h then leaves
     * the new vertex. Gives the vertex. A [splitVertex] of the one edge
     */
    fun splitEdge(h: Int, t: Double = 0.5): Int {
        if (around(h) == h) return splitEdge(twin(h), 1.0 - t)
        val a = origin[h]; val b = target(h)
        val n = splitVertex(h, around(h))
        val w = target(n)
        position(w, position(a) * (1.0 - t) + position(b) * t)
        colors?.let { for (k in 0 until 4) it[w * 4 + k] = (it[a * 4 + k] * (1.0 - t) + it[b * 4 + k] * t).toFloat() }
        for (l in layers.values) if (l.of == Elements.VERTICES) for (k in 0 until l.size) l.values[w * l.size + k] = (l.values[a * l.size + k] * (1.0 - t) + l.values[b * l.size + k] * t).toFloat()
        // on each side between the corners of that side's face
        texCoord(h, texCoord(n) * (1.0 - t) + texCoord(next[h]) * t)
        texCoord(twin(n), texCoord(next[twin(n)]) * (1.0 - t) + texCoord(twin(h)) * t)
        return w
    }

    /**
     * a face, or a hole, cut in two by an edge between the vertices that [a] and [b] leave, which are to be two
     * half-edges of it that do not follow each other: the half-edges from a to before b go round a new face, the others stay with the old. Gives the
     * half-edge of the new edge that is in the old face, from the vertex of a to that of b. Undone by [joinFaces]
     */
    fun splitFace(a: Int, b: Int): Int {
        require(a != b && face[a] == face[b]) { "two half-edges of one face" }
        require(next[a] != b && next[b] != a) { "an edge between these would be along the one there is" }
        val old = face[a]
        val n = addEdge(origin[b], origin[a])
        texCoord(n, texCoord(b)); texCoord(n + 1, texCoord(a))
        val beforeA = prev[a]; val beforeB = prev[b]
        link(beforeB, n); link(n, a)
        link(beforeA, n + 1); link(n + 1, b)
        face[n + 1] = old
        if (old >= 0) edge[old] = n + 1
        val cut = addFace(n)
        if (old >= 0) {
            groups[cut] = groups[old]
            for (l in layers.values) if (l.of == Elements.FACES) for (k in 0 until l.size) l.values[cut * l.size + k] = l.values[old * l.size + k]
        }
        return n + 1
    }

    // the edge of h taken out of the loops it is in, what was before each of its half-edges going on to what was after
    // the other; a vertex it was the only edge of is left with none
    internal fun removeEdge(h: Int) {
        val t = twin(h)
        val beforeH = prev[h]; val afterH = next[h]; val beforeT = prev[t]; val afterT = next[t]
        if (afterT != h) link(beforeH, afterT)
        if (afterH != t) link(beforeT, afterH)
        out[origin[h]] = if (afterT == h) -1 else afterT
        out[origin[t]] = if (afterH == t) -1 else afterH
        origin[h] = -1; origin[t] = -1
    }

    /** the edge of [h] taken away, the face on its other side made part of the face of h, or of the hole. Gives that face. Undoes [splitFace] */
    fun joinFaces(h: Int): Int {
        val t = twin(h); val keep = face[h]; val gone = face[t]
        require(keep != gone) { "an edge with one face on both its sides" }
        for (e in loop(t)) face[e] = keep
        val after = next[h]
        removeEdge(h)
        if (keep >= 0) edge[keep] = after
        if (gone >= 0) edge[gone] = -1
        return keep
    }

    /** another like this, with the same numbers for everything */
    fun copy(): HalfEdgeMesh = HalfEdgeMesh().also {
        it.origin = origin.copyOf(); it.next = next.copyOf(); it.prev = prev.copyOf(); it.face = face.copyOf(); it.halfEdges = halfEdges
        it.texCoords = texCoords?.copyOf(); it.positions = positions.copyOf(); it.out = out.copyOf(); it.vertices = vertices
        it.edge = edge.copyOf(); it.faces = faces; it.groups = groups.copyOf(); it.tolerance = tolerance; it.colors = colors?.copyOf()
        for (l in layers.values) it.layers[l.name] = Layer(l.name, l.of, l.size).also { c -> c.values = l.values.copyOf() }
    }

    /**
     * this without the numbers that what was taken away left unused: its vertices, edges and faces numbered anew, in
     * the order they were in. Gives for each number a face had the one it has now, or -1
     */
    fun compact(): IntArray {
        val keptVertices = vertexList; val keptFaces = faceList
        val vertex = IntArray(vertices) { -1 }.also { for ((i, v) in keptVertices.withIndex()) it[v] = i }
        val c = of(keptVertices.map { position(it) }, keptFaces.map { f -> faceEdges(f).map { vertex[origin[it]] }.toIntArray() },
            texCoords?.let { keptFaces.map { f -> faceEdges(f).map { texCoord(it) } } }, keptFaces.map { groups[it] }, splitPinches = false, colors = colors?.let { keptVertices.map { v -> color(v) } }, layersOf = this, vertexOf = keptVertices, faceOf = keptFaces)
        layers.clear(); layers.putAll(c.layers)
        origin = c.origin; next = c.next; prev = c.prev; face = c.face; halfEdges = c.halfEdges; texCoords = c.texCoords
        positions = c.positions; out = c.out; vertices = c.vertices; edge = c.edge; faces = c.faces; groups = c.groups; colors = c.colors
        return IntArray(keptFaces.lastOrNull()?.plus(1) ?: 0) { -1 }.also { for ((i, f) in keptFaces.withIndex()) it[f] = i }
    }

    /** what is wrong with it, or null: every half-edge after the one before it and of the face of those round it, leaving the vertex its twin arrives at */
    fun check(): String? {
        for (h in 0 until halfEdges) if (origin[h] >= 0) {
            if (origin[twin(h)] < 0) return "half-edge $h has no twin"
            if (prev[next[h]] != h || next[prev[h]] != h) return "half-edge $h is not between its next and its previous"
            if (origin[next[h]] != target(h)) return "the next of half-edge $h does not leave the vertex it arrives at"
            if (face[next[h]] != face[h]) return "half-edge $h and its next are of two faces"
            if (out[origin[h]] < 0 || origin[out[origin[h]]] != origin[h]) return "vertex ${origin[h]} has no half-edge of its own"
            if (face[h] >= 0 && (edge[face[h]] < 0 || face[edge[face[h]]] != face[h])) return "face ${face[h]} has no half-edge of its own"
        }
        // every half-edge that leaves a vertex is one of those round it: not two fans of faces that touch at it only
        val leaving = IntArray(vertices)
        for (h in 0 until halfEdges) if (origin[h] >= 0) leaving[origin[h]]++
        for (v in 0 until vertices) if (out[v] >= 0 && valence(v) != leaving[v]) return "vertex $v has ${leaving[v]} edges, ${valence(v)} of them round it from one to the next"
        return null
    }

    companion object {
        /**
         * a mesh of the polygons [polygons], each the vertices round it, of those at [positions], with for each polygon
         * the texture coordinates at its corners in [texCoords] where there are any. No two polygons may go along an
         * edge the same way, as when more than two meet at it or two next to each other face opposite ways: see
         * [orientedPolygons] for polygons that do not all go round one way. Where the polygons at a vertex are not all round it one after another but in fans that touch at it only,
         * each fan gets a vertex of its own there, unless [splitPinches] is off. [groups] gives each polygon its group,
         * [colors] each vertex its color. With [layersOf] it has the layers of that mesh, each vertex those of the vertex
         * of it that [vertexOf] names for it, each polygon those of the face that [faceOf] names
         */
        fun of(positions: List<Vector3>, polygons: List<IntArray>, texCoords: List<List<Vector2>>? = null, groups: List<Int>? = null, splitPinches: Boolean = true, colors: List<ColorRGBa>? = null,
               layersOf: HalfEdgeMesh? = null, vertexOf: List<Int>? = null, faceOf: List<Int>? = null): HalfEdgeMesh {
            val mesh = HalfEdgeMesh()
            if (layersOf != null) for (l in layersOf.layers.values) mesh.layer(l.name, l.of, l.size)
            if (texCoords != null) mesh.texCoords = FloatArray(mesh.origin.size * 2)
            for (p in positions) mesh.addVertex(p)
            if (colors != null) for ((v, c) in colors.withIndex()) mesh.color(v, c)
            val between = HashMap<Long, Int>()
            for ((f, polygon) in polygons.withIndex()) {
                val round = polygon.indices.map { i ->
                    val a = polygon[i]; val b = polygon[(i + 1) % polygon.size]
                    require(a.toLong() shl 32 or b.toLong() !in between) { "two faces along the edge from $a to $b the same way" }
                    val h = between[b.toLong() shl 32 or a.toLong()]?.let { it xor 1 } ?: mesh.addEdge(a, b)
                    between[a.toLong() shl 32 or b.toLong()] = h
                    mesh.out[a] = h
                    if (texCoords != null) mesh.texCoord(h, texCoords[f][i])
                    h
                }
                for (i in round.indices) mesh.link(round[i], round[(i + 1) % round.size])
                mesh.addFace(round[0]).let { if (groups != null) mesh.groups[it] = groups[f] }
            }
            // the half-edges with no face, round the holes: each to the next of them that leaves the vertex it arrives at
            for (h in 0 until mesh.halfEdges) if (mesh.face[h] < 0) {
                var after = mesh.twin(h)
                while (mesh.face[after] >= 0) after = mesh.around(after)
                mesh.link(h, after)
            }
            if (layersOf != null) for (l in layersOf.layers.values) {
                val from = (if (l.of == Elements.VERTICES) vertexOf else faceOf) ?: continue
                val made = mesh.layers.getValue(l.name)
                for ((i, o) in from.withIndex()) for (k in 0 until l.size) made.values[i * l.size + k] = l.values[o * l.size + k]
            }
            if (splitPinches) {
                // the half-edges that leave each vertex; those not reached going round it from one are of another fan, which gets its own vertex
                val seen = BooleanArray(mesh.halfEdges)
                fun fan(from: Int, to: Int) { var e = from; do { seen[e] = true; mesh.origin[e] = to; e = mesh.around(e) } while (e != from) }
                for (v in 0 until mesh.vertices) if (mesh.out[v] >= 0) fan(mesh.out[v], v)
                for (h in seen.indices) if (!seen[h]) { val v = mesh.origin[h]; fan(h, mesh.addVertex(mesh.position(v)).also { mesh.out[it] = h; mesh.copyVertex(v, it) }) }
            }
            return mesh
        }

        /**
         * a mesh of polygons with holes: each of [polygons] its loops, its outline first and then the holes in it,
         * whichever way round those go, and so the texture coordinates of each in [texCoords]. A hole is joined to the
         * outline, or to a hole joined before it, by a bridge between the two vertices nearest each other that see
         * each other. [groups] gives each polygon its group, [colors] each vertex its color, and [layersOf], [vertexOf]
         * and [faceOf] the layers, as for [of]
         */
        fun ofLoops(positions: List<Vector3>, polygons: List<List<IntArray>>, texCoords: List<List<List<Vector2>>>? = null, groups: List<Int>? = null, colors: List<ColorRGBa>? = null,
                    layersOf: HalfEdgeMesh? = null, vertexOf: List<Int>? = null, faceOf: List<Int>? = null): HalfEdgeMesh {
            val order = polygons.map { loops -> bridged(loops.map { loop -> loop.map { positions[it] } }) }
            return of(positions, polygons.mapIndexed { f, loops -> order[f].map { (l, i) -> loops[l][i] }.toIntArray() },
                texCoords?.mapIndexed { f, uv -> order[f].map { (l, i) -> uv[l][i] } }, groups, colors = colors, layersOf = layersOf, vertexOf = vertexOf, faceOf = faceOf)
        }

        // the corners of an outline and its holes as one loop, each the number of its loop and its place in that
        internal fun bridged(loops: List<List<Vector3>>): List<Pair<Int, Int>> {
            val result = loops[0].indices.map { 0 to it }.toMutableList()
            if (loops.size == 1) return result
            // flat, seen from where the outline goes round to the left
            val n = loops[0].indices.fold(Vector3.ZERO) { m, i -> m + loops[0][i].cross(loops[0][(i + 1) % loops[0].size]) }.normalized
            val u = (if (kotlin.math.abs(n.x) < 0.9) Vector3.UNIT_X else Vector3.UNIT_Y).cross(n).normalized
            val v = n.cross(u)
            val flat = loops.map { loop -> loop.map { Vector2(it.dot(u), it.dot(v)) } }
            fun at(c: Pair<Int, Int>) = flat[c.first][c.second]
            fun cross(a: Vector2, b: Vector2) = a.x * b.y - a.y * b.x
            fun crosses(p: Vector2, q: Vector2, loop: List<Pair<Int, Int>>) = loop.indices.any { i ->
                val a = at(loop[i]); val b = at(loop[(i + 1) % loop.size])
                a != p && a != q && b != p && b != q && cross(q - p, a - p) * cross(q - p, b - p) < 0.0 && cross(b - a, p - a) * cross(b - a, q - a) < 0.0
            }
            // whether the corner of the loop so far at i opens towards q: a vertex at the end of a bridge is in it twice
            fun opens(i: Int, q: Vector2): Boolean {
                val b = at(result[i]); val d = q - b
                val after = at(result[(i + 1) % result.size]) - b; val before = at(result[(i + result.size - 1) % result.size]) - b
                return if (cross(after, before) > 0.0) cross(after, d) > 0.0 && cross(d, before) > 0.0 else !(cross(before, d) >= 0.0 && cross(d, after) >= 0.0)
            }
            // the holes going round the other way than the outline
            val holes = (1 until loops.size).map { k ->
                val area = flat[k].indices.sumOf { cross(flat[k][it], flat[k][(it + 1) % flat[k].size]) }
                flat[k].indices.map { k to it }.let { if (area > 0.0) it.reversed() else it }
            }.toMutableList()
            while (holes.isNotEmpty()) {
                var best = Triple(-1, 0, 0); var least = Double.MAX_VALUE; var any = Triple(0, 0, 0); var leastOfAny = Double.MAX_VALUE
                for ((k, hole) in holes.withIndex()) for (j in hole.indices) for (i in result.indices) {
                    val p = at(result[i]); val q = at(hole[j]); val d = (q - p).squaredLength
                    if (d < leastOfAny) { leastOfAny = d; any = Triple(k, j, i) }
                    if (d < least && opens(i, q) && !crosses(p, q, result) && holes.none { crosses(p, q, it) }) { least = d; best = Triple(k, j, i) }
                }
                // where none see each other, as when a hole is not inside the outline, the nearest
                val (k, j, i) = if (best.first >= 0) best else any
                val hole = holes.removeAt(k)
                result.addAll(i + 1, hole.drop(j) + hole.take(j) + hole[j] + result[i])
            }
            return result
        }

        /**
         * the surface a line through the points [profile] sweeps when spun about the line through [at] along [axis],
         * by [degrees] in [steps], a quad between each stretch of it and the next place it comes to; with a [rise]
         * it also goes that far along the axis over the whole turn, a screw. A [closed] profile comes round to its
         * first point, and sweeps a tube. Points of it on the axis stay one vertex, with triangles about them; a
         * whole turn without rise comes round and is joined. Turned to the left seen from where the axis points:
         * the faces face away from the axis where the profile goes the way the axis points. Its texture goes
         * once round with the turn and once along the profile
         */
        fun spun(profile: List<Vector3>, at: Vector3, axis: Vector3, degrees: Double = 360.0, steps: Int = 32, rise: Double = 0.0, closed: Boolean = false): HalfEdgeMesh {
            val along = axis.normalized
            val round = rise == 0.0 && kotlin.math.abs(degrees) >= 360.0 - 1e-9
            val onAxis = profile.map { p -> (p - at).let { (it - along * it.dot(along)).length < 1e-9 } }
            val positions = (0..steps).flatMap { i ->
                val a = radians(degrees) * i / steps
                profile.map { q -> (q - at).let { p -> at + p * kotlin.math.cos(a) + along.cross(p) * kotlin.math.sin(a) + along * (along.dot(p) * (1.0 - kotlin.math.cos(a)) + rise * i / steps) } }
            }
            // the vertex of a point of the profile at a step: one for all steps on the axis without rise, and the first again when it has come round
            fun vertex(i: Int, j: Int) = (if ((onAxis[j] && rise == 0.0) || (round && i == steps)) 0 else i) * profile.size + j
            // across the texture once round and once along the profile, by how far along it each point is
            val lengths = profile.indices.map { j -> (profile[j] - profile[(j + profile.size - 1) % profile.size]).length }
            val all = lengths.drop(1).sum() + if (closed) lengths[0] else 0.0
            val far = profile.indices.map { j -> lengths.drop(1).take(j).sum() / all }
            val polygons = ArrayList<IntArray>(); val coords = ArrayList<List<Vector2>>()
            for (i in 0 until steps) for (j in 0 until if (closed) profile.size else profile.size - 1) {
                val k = (j + 1) % profile.size
                val beyond = if (k == 0) 1.0 else far[k]
                val corners = listOf(vertex(i, j) to Vector2(i.toDouble() / steps, far[j]), vertex(i + 1, j) to Vector2((i + 1.0) / steps, far[j]),
                    vertex(i + 1, k) to Vector2((i + 1.0) / steps, beyond), vertex(i, k) to Vector2(i.toDouble() / steps, beyond)).distinctBy { it.first }
                if (corners.size >= 3) { polygons += corners.map { it.first }.toIntArray(); coords += corners.map { it.second } }
            }
            return of(positions, polygons, coords)
        }
    }
}

/**
 * numbers kept for each vertex or each face of a [HalfEdgeMesh], [size] of them each, under a name, see
 * [HalfEdgeMesh.layer]: read and written by the number of the vertex or the face, and which of its numbers
 */
class Layer internal constructor(val name: String, val of: Elements, val size: Int) {
    /** all of them, [size] for each vertex or face; another array when the mesh has grown */
    var values = FloatArray(0) ; internal set
    operator fun get(i: Int, k: Int = 0) = values[i * size + k].toDouble()
    operator fun set(i: Int, value: Double) { values[i * size] = value.toFloat() }
    operator fun set(i: Int, k: Int, value: Double) { values[i * size + k] = value.toFloat() }
}
