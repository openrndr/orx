package org.openrndr.extra.mesh.halfedge

import org.openrndr.color.ColorRGBa
import org.openrndr.math.Vector3
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos

/*
 * Looking at how a surface bends: its curvature painted on it, the lines a striped sky would leave on it, and the
 * places where its bending changes most from one vertex to the next. What a shaded picture does not show: a flat
 * spot, a kink, a fold that was not meant.
 */

// the mean or the Gaussian curvature at every vertex, by number: of this as triangles, as the mean is of triangles
private fun HalfEdgeMesh.curvatures(gaussian: Boolean): DoubleArray {
    val triangles = copy().also { it.triangulate() }
    return DoubleArray(vertices) { v -> if (out[v] < 0) 0.0 else if (gaussian) triangles.gaussianCurvature(v) else triangles.meanCurvature(v) }
}

/**
 * paints each vertex by how curved the surface is there, see [meanCurvature], or [gaussianCurvature] where
 * [gaussian]: white where it is flat, or where the Gaussian is none, as on a cylinder; red the more it bulges out,
 * blue the more it bulges in, or is a saddle; full red and blue at [most], a twentieth of the vertices more curved
 * than which are as red and as blue, unless given. Gives the most it took. The vertices of a rim are left white, as
 * their curvature is that of the rim
 */
fun HalfEdgeMesh.paintCurvature(gaussian: Boolean = false, most: Double? = null): Double {
    val bent = curvatures(gaussian)
    val within = vertexList.filter { v -> outgoing(v).none { face[it] < 0 || face[twin(it)] < 0 } }
    val full = most ?: within.map { abs(bent[it]) }.sorted().let { if (it.isEmpty()) 1.0 else it[(it.size * 0.95).toInt().coerceAtMost(it.size - 1)] }.coerceAtLeast(1e-12)
    val inner = within.toHashSet()
    for (v in vertexList) {
        val t = if (v in inner) (bent[v] / full).coerceIn(-1.0, 1.0) else 0.0
        val to = if (t >= 0.0) ColorRGBa(0.84, 0.16, 0.12, 1.0) else ColorRGBa(0.13, 0.3, 0.84, 1.0)
        color(v, ColorRGBa(1.0 + (to.r - 1.0) * abs(t), 1.0 + (to.g - 1.0) * abs(t), 1.0 + (to.b - 1.0) * abs(t), 1.0))
    }
    return full
}

/**
 * paints the surface in stripes by how far its normal at each vertex is turned from [from]: [bands] of them from
 * the way it points to the way against it, dark and light in turn, as a sky of stripes would be seen in it. Where the
 * surface is smooth the stripes are smooth lines; where they have a corner its bending changes at once, and where
 * they break the surface has a fold. The finer the mesh, the truer: a stripe needs several vertices across it
 */
fun HalfEdgeMesh.paintIsophotes(from: Vector3 = Vector3(0.3, 1.0, 0.2), bands: Int = 24) {
    val way = from.normalized
    for (v in vertexList) {
        val turned = acos(vertexNormal(v).normalized.dot(way).coerceIn(-1.0, 1.0)) / PI
        val shade = 0.5 + 0.5 * cos(2.0 * PI * turned * bands * 0.5)
        // steeper between dark and light than a cosine, so that the lines are lines
        val line = (0.5 + (shade - 0.5) * 2.6).coerceIn(0.0, 1.0)
        color(v, ColorRGBa(0.08 + 0.9 * line, 0.08 + 0.9 * line, 0.1 + 0.88 * line, 1.0))
    }
}

/**
 * where the bending of the surface changes most from a vertex to those about it: the [count] vertices whose mean
 * curvature is furthest from the mean of that of their neighbours, each the place and by how much, in one over
 * metres, the most first; none of a rim nor next to one. A smooth surface has none that stand out; a crease, a seam between two
 * surfaces that do not bend alike, or a vertex pulled out of line does
 */
fun HalfEdgeMesh.kinks(count: Int = 10): List<Pair<Vector3, Double>> {
    val bent = curvatures(false)
    // not of a rim nor next to one, where the curvature is that of the rim
    fun onRim(v: Int) = outgoing(v).any { face[it] < 0 || face[twin(it)] < 0 }
    return vertexList.filter { v -> !onRim(v) && outgoing(v).none { onRim(target(it)) } }
        .map { v -> val about = outgoing(v).map { bent[target(it)] }; position(v) to abs(bent[v] - about.sum() / about.size) }
        .sortedByDescending { it.second }.take(count)
}
