package org.openrndr.extra.mesh.halfedge

/** what a [Selection] is of */
enum class Elements { VERTICES, EDGES, FACES }

/**
 * Some of the vertices, the edges or the faces of a [HalfEdgeMesh], by their numbers, an edge by the even one of its two
 * half-edges: a set of them, in the order they were given, that knows its mesh and so can be asked for what is next
 * to it, [grown] and [shrunk], for what it is made of or part of, [vertices], [edges] and [faces], its [outline], the
 * parts of it that hang together, [islands], and all that hangs together with it, [linked]. It is a collection of
 * numbers, and is given as it is to whatever takes those: `mesh.extrude(mesh.selectFaces { ... }.grown(), 0.1)`.
 *
 * It is not changed, but another made; and it does not follow the mesh as that is changed: what was taken away since
 * is left out by [existing], and after a [HalfEdgeMesh.compact] of faces by [renumbered]
 */
class Selection(val mesh: HalfEdgeMesh, val of: Elements, items: Collection<Int>) : Set<Int> by (if (of == Elements.EDGES) items.mapTo(LinkedHashSet()) { it and 1.inv() } else LinkedHashSet(items)) {
    private fun same(items: Collection<Int>) = Selection(mesh, of, items)
    private fun all() = when (of) { Elements.VERTICES -> mesh.vertexList; Elements.EDGES -> mesh.edgeList; Elements.FACES -> mesh.faceList }

    /** this and [other], this without other, and what is in both */
    operator fun plus(other: Collection<Int>) = same(toList() + other)
    operator fun minus(other: Collection<Int>): Selection = Selection(mesh, of, other).let { o -> same(filter { it !in o }) }
    infix fun and(other: Collection<Int>): Selection = Selection(mesh, of, other).let { o -> same(filter { it in o }) }

    /** all that this is not */
    fun inverted() = same(all().filter { it !in this })

    /** this without what is no longer there */
    fun existing() = same(filter { when (of) { Elements.VERTICES -> it < mesh.vertices && mesh.out[it] >= 0; Elements.EDGES -> it < mesh.halfEdges && mesh.origin[it] >= 0; Elements.FACES -> it < mesh.faces && mesh.edge[it] >= 0 } })

    /** this, of faces, by the numbers they have after a [HalfEdgeMesh.compact], which gives [now] */
    fun renumbered(now: IntArray) = same(filter { it < now.size && now[it] >= 0 }.map { now[it] })

    /** the vertices of what this has: of its edges and its faces */
    fun vertices(): Selection = Selection(mesh, Elements.VERTICES, when (of) {
        Elements.VERTICES -> toList()
        Elements.EDGES -> flatMap { listOf(mesh.origin[it], mesh.target(it)) }
        Elements.FACES -> flatMap { mesh.faceVertices(it) }
    })

    /**
     * the edges of what this has: those round its faces; of vertices those between two of them, or with [touching]
     * all that come to any of them
     */
    fun edges(touching: Boolean = false): Selection = Selection(mesh, Elements.EDGES, when (of) {
        Elements.EDGES -> toList()
        Elements.FACES -> flatMap { mesh.faceEdges(it) }
        Elements.VERTICES -> flatMap { v -> mesh.outgoing(v).filter { touching || mesh.target(it) in this } }
    })

    /**
     * the faces of what this has: those with all their vertices, or all their edges, in it; with [touching] all that
     * any of them is of
     */
    fun faces(touching: Boolean = false): Selection = Selection(mesh, Elements.FACES, when (of) {
        Elements.FACES -> toList()
        Elements.VERTICES -> flatMap { v -> mesh.outgoing(v).map { mesh.face[it] } }.filter { f -> f >= 0 && (touching || mesh.faceVertices(f).all { it in this }) }
        Elements.EDGES -> flatMap { h -> listOf(mesh.face[h], mesh.face[mesh.twin(h)]) }.filter { f -> f >= 0 && (touching || mesh.faceEdges(f).all { (it and 1.inv()) in this }) }
    })

    // what is next to one of them: the vertices along its edges, the edges at its ends, the faces across its edges
    private fun about(it: Int): List<Int> = when (of) {
        Elements.VERTICES -> mesh.outgoing(it).map { h -> mesh.target(h) }
        Elements.EDGES -> (mesh.outgoing(mesh.origin[it]) + mesh.outgoing(mesh.target(it))).map { h -> h and 1.inv() }
        Elements.FACES -> mesh.faceEdges(it).map { h -> mesh.face[mesh.twin(h)] }.filter { f -> f >= 0 }
    }

    /** this with what is next to it, [steps] times: vertices along an edge, edges that meet, faces across an edge */
    fun grown(steps: Int = 1): Selection {
        val all = LinkedHashSet(this)
        var front: Collection<Int> = this
        repeat(steps) { front = front.flatMap { about(it) }.filter { all.add(it) } }
        return same(all)
    }

    /** this without what of it is next to what it is not, [steps] times; what lies on a rim stays */
    fun shrunk(steps: Int = 1): Selection = inverted().grown(steps).inverted()

    /** all that hangs together with this, by what [grown] takes as next to each other */
    fun linked(): Selection {
        val all = LinkedHashSet(this)
        val queue = ArrayDeque(this)
        while (queue.isNotEmpty()) for (n in about(queue.removeFirst())) if (all.add(n)) queue += n
        return same(all)
    }

    /** the parts of this that hang together, each a selection */
    fun islands(): List<Selection> {
        val left = LinkedHashSet(this)
        val parts = ArrayList<Selection>()
        while (left.isNotEmpty()) {
            val part = ArrayList<Int>()
            val queue = ArrayDeque(listOf(left.first().also { left -= it }))
            while (queue.isNotEmpty()) { val i = queue.removeFirst(); part += i; for (n in about(i)) if (left.remove(n)) queue += n }
            parts += same(part)
        }
        return parts
    }

    /** the edges along the outside of this: those with a face of it on one side only; of vertices or edges, of the faces they make up */
    fun outline(): Selection = faces().let { f -> Selection(mesh, Elements.EDGES, mesh.outline(f)) }

    /** this, of edges, with the loops each of them is of, [edgeLoop], or with [rings] the rings, [edgeRing] */
    fun loops(rings: Boolean = false): Selection {
        require(of == Elements.EDGES) { "a selection of edges" }
        return same(flatMap { if (rings) mesh.edgeRing(it) else mesh.edgeLoop(it) })
    }
}

/** the vertices, the edges and the faces of this that [which] holds for, all of them if not said, as a [Selection] */
fun HalfEdgeMesh.selectVertices(which: (Int) -> Boolean = { true }) = Selection(this, Elements.VERTICES, vertexList.filter(which))
fun HalfEdgeMesh.selectEdges(which: (Int) -> Boolean = { true }) = Selection(this, Elements.EDGES, edgeList.filter(which))
fun HalfEdgeMesh.selectFaces(which: (Int) -> Boolean = { true }) = Selection(this, Elements.FACES, faceList.filter(which))

/** the vertices, the edges and the faces of these numbers as a [Selection] */
fun HalfEdgeMesh.vertices(which: Collection<Int>) = Selection(this, Elements.VERTICES, which)
fun HalfEdgeMesh.edges(which: Collection<Int>) = Selection(this, Elements.EDGES, which)
fun HalfEdgeMesh.faces(which: Collection<Int>) = Selection(this, Elements.FACES, which)

/** the edges across which the surface turns by more than [degrees], and those along its rims */
fun HalfEdgeMesh.selectSharp(degrees: Double): Selection {
    val least = kotlin.math.cos(radians(degrees))
    return selectEdges { h -> face[h] >= 0 && face[twin(h)] >= 0 && face[h] != face[twin(h)] && faceNormal(face[h]).normalized.dot(faceNormal(face[twin(h)]).normalized) < least }
}
fun HalfEdgeMesh.selectRim() = selectEdges { isBoundary(it) }

/** the faces of the group [group] */
fun HalfEdgeMesh.selectGroup(group: Int) = selectFaces { groups[it] == group }
