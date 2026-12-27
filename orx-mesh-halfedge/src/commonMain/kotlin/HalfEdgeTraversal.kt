package org.openrndr.extra.mesh.halfedge

/*
 * Going along a [HalfEdgeMesh]: edge loops, edge rings and the bands of faces they go across
 */

// from h on by step until it comes round to h or step gives nothing, and if it did not come round, from h back by the same step on its twin
internal fun HalfEdgeMesh.walk(h: Int, step: (Int) -> Int?): List<Int> {
    fun from(start: Int): List<Int> {
        val way = mutableListOf(start)
        while (way.size <= halfEdges) { val on = step(way.last()) ?: break; if (on == start) return way; way += on }
        return way
    }
    val on = from(h)
    if (step(on.last()) == h) return on
    return from(twin(h)).drop(1).reversed().map { twin(it) } + on
}

/**
 * the edge loop of [h]: the edges end to end through it, each going on at a vertex of four edges with the one
 * across from it, until it comes round or to a vertex of another number of edges or to a rim; as half-edges all
 * one way
 */
fun HalfEdgeMesh.edgeLoop(h: Int): List<Int> = walk(h) { e ->
    val v = target(e)
    twin(e).let { back -> around(around(back)).takeIf { around(around(it)) == back && outgoing(v).none { o -> isBoundary(o) } } }
}

/**
 * the edge ring of [h]: the edges side by side through it, each across a quad from the one before, until it
 * comes round or to a face that is no quad or to a rim; as half-edges all one way, each in the quad between it
 * and the next
 */
fun HalfEdgeMesh.edgeRing(h: Int): List<Int> = walk(h) { e -> if (face[e] >= 0 && next[next[next[next[e]]]] == e) twin(next[next[e]]) else null }

/** the faces the edge ring of [h] goes across, see [edgeRing]: a band of quads */
fun HalfEdgeMesh.faceLoop(h: Int): List<Int> = edgeRing(h).let { ring -> ring.filterIndexed { i, e -> face[e] >= 0 && next[next[next[next[e]]]] == e && (i < ring.size - 1 || twin(next[next[e]]) == ring[0]) }.map { face[it] } }
