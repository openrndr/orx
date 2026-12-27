package org.openrndr.extra.mesh.csg

import org.openrndr.extra.mesh.IMeshData
import org.openrndr.extra.mesh.IndexedPolygon
import org.openrndr.extra.mesh.MeshData
import org.openrndr.extra.mesh.VertexData
import org.openrndr.math.Vector2
import org.openrndr.math.Vector3

/*
 * Constructive solid geometry: the union, difference and intersection of closed meshes, after csg.js of Evan Wallace,
 * https://github.com/evanw/csg.js, by its binary space partitioning trees: each solid is a tree of the planes of its
 * polygons, and a solid is clipped against the tree of another, losing what lies inside it, or outside, as the
 * operation asks. The algorithm is that of csg.js, written anew in Kotlin; its trees are walked with stacks rather than
 * by recursion, so that a mesh of many triangles does not run out of stack, and its vertices carry texture
 * coordinates as well as normals, interpolated where a polygon is split. csg.js is under this license:
 *
 * Copyright (c) 2011 Evan Wallace (http://madebyevan.com/)
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy of this software and associated
 * documentation files (the "Software"), to deal in the Software without restriction, including without limitation the
 * rights to use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of the Software, and to
 * permit persons to whom the Software is furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all copies or substantial portions of the
 * Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE
 * WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS
 * OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR
 * OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.
 */

/** how far a point may be from a plane to be on it, in units of the mesh, as csg.js has it */
private const val CSG_EPSILON = 1e-5

/** a corner of a polygon of a [Solid]: where it is, its normal, its texture coordinate */
class CsgVertex(val position: Vector3, val normal: Vector3, val texCoord: Vector2) {
    /** the vertex [t] of the way to [other], all of it interpolated */
    fun towards(other: CsgVertex, t: Double) = CsgVertex(
        position + (other.position - position) * t,
        normal + (other.normal - normal) * t,
        texCoord + (other.texCoord - texCoord) * t
    )

    /** the vertex facing the other way */
    fun flipped() = CsgVertex(position, -normal, texCoord)
}

/** a plane, where the dot of [normal] with a point is [w] */
class CsgPlane(val normal: Vector3, val w: Double) {
    fun flipped() = CsgPlane(-normal, -w)

    /**
     * [polygon] put on the side of this plane it is on: into [coplanarFront] or [coplanarBack] when it lies in it, by
     * which way it faces, into [front] or [back] when it lies on one side, else split in two by it, a part into each
     */
    fun split(
        polygon: CsgPolygon,
        coplanarFront: MutableList<CsgPolygon>, coplanarBack: MutableList<CsgPolygon>,
        front: MutableList<CsgPolygon>, back: MutableList<CsgPolygon>
    ) {
        val vs = polygon.vertices
        val sides = IntArray(vs.size)
        var kind = 0
        for (i in vs.indices) {
            val t = normal.dot(vs[i].position) - w
            sides[i] = if (t < -CSG_EPSILON) BACK else if (t > CSG_EPSILON) FRONT else COPLANAR
            kind = kind or sides[i]
        }
        when (kind) {
            COPLANAR -> (if (normal.dot(polygon.plane.normal) > 0.0) coplanarFront else coplanarBack).add(polygon)
            FRONT -> front.add(polygon)
            BACK -> back.add(polygon)
            else -> {
                val f = ArrayList<CsgVertex>(vs.size + 1)
                val b = ArrayList<CsgVertex>(vs.size + 1)
                for (i in vs.indices) {
                    val j = (i + 1) % vs.size
                    val vi = vs[i]
                    val vj = vs[j]
                    if (sides[i] != BACK) f.add(vi)
                    if (sides[i] != FRONT) b.add(vi)
                    if ((sides[i] or sides[j]) == SPANNING) {
                        val t = (w - normal.dot(vi.position)) / normal.dot(vj.position - vi.position)
                        val v = vi.towards(vj, t)
                        f.add(v)
                        b.add(v)
                    }
                }
                if (f.size >= 3) front.add(CsgPolygon(f, polygon.plane, polygon.shared))
                if (b.size >= 3) back.add(CsgPolygon(b, polygon.plane, polygon.shared))
            }
        }
    }

    companion object {
        private const val COPLANAR = 0
        private const val FRONT = 1
        private const val BACK = 2
        private const val SPANNING = 3

        /** the plane through [a], [b] and [c], counterclockwise seen from its front; null where they are in a line */
        fun through(a: Vector3, b: Vector3, c: Vector3): CsgPlane? {
            val n = (b - a).cross(c - a)
            val length = n.length
            if (length < 1e-12) return null
            val unit = n / length
            return CsgPlane(unit, unit.dot(a))
        }
    }
}

/**
 * a convex polygon of a [Solid], its [vertices] counterclockwise seen from the front of its [plane]; [shared] is the
 * caller's, as of the face it was made of, and goes along to the parts it is split into, as csg.js has it
 */
class CsgPolygon(val vertices: List<CsgVertex>, val plane: CsgPlane, val shared: Any? = null) {
    fun flipped() = CsgPolygon(vertices.reversed().map { it.flipped() }, plane.flipped(), shared)
}

/** a node of a binary space partitioning tree: its plane, the polygons in it, the trees in front of it and behind it */
private class CsgNode {
    var plane: CsgPlane? = null
    var front: CsgNode? = null
    var back: CsgNode? = null
    val polygons = ArrayList<CsgPolygon>()

    /** all the nodes of the tree under this one, this one first */
    fun nodes(): List<CsgNode> {
        val out = ArrayList<CsgNode>()
        val stack = ArrayDeque(listOf(this))
        while (stack.isNotEmpty()) {
            val n = stack.removeLast()
            out += n
            n.front?.let { stack += it }
            n.back?.let { stack += it }
        }
        return out
    }

    /** the tree of the solid's complement: every polygon and plane turned around, front and back swapped */
    fun invert() {
        for (n in nodes()) {
            for (i in n.polygons.indices) n.polygons[i] = n.polygons[i].flipped()
            n.plane = n.plane?.flipped()
            val f = n.front
            n.front = n.back
            n.back = f
        }
    }

    /** of [polygons], what lies outside the solid of this tree, split where they cross its planes */
    fun clip(polygons: List<CsgPolygon>): List<CsgPolygon> {
        val kept = ArrayList<CsgPolygon>()
        val stack = ArrayDeque(listOf(this to polygons))
        while (stack.isNotEmpty()) {
            val (n, list) = stack.removeLast()
            val plane = n.plane
            if (plane == null) { kept += list; continue }
            val front = ArrayList<CsgPolygon>()
            val back = ArrayList<CsgPolygon>()
            for (p in list) plane.split(p, front, back, front, back)
            val f = n.front
            if (f != null) stack += f to front else kept += front
            // behind a plane with nothing further behind it is inside the solid: dropped
            n.back?.let { stack += it to back }
        }
        return kept
    }

    /** every polygon of this tree clipped to the solid of [other] */
    fun clipTo(other: CsgNode) {
        for (n in nodes()) {
            val clipped = other.clip(n.polygons)
            n.polygons.clear()
            n.polygons += clipped
        }
    }

    fun all(): List<CsgPolygon> = nodes().flatMap { it.polygons }

    /** [polygons] added to the tree: in the nodes whose planes they lie in, split down to them */
    fun build(polygons: List<CsgPolygon>) {
        val stack = ArrayDeque(listOf(this to polygons))
        while (stack.isNotEmpty()) {
            val (n, list) = stack.removeLast()
            if (list.isEmpty()) continue
            val plane = n.plane ?: list[0].plane.also { n.plane = it }
            val front = ArrayList<CsgPolygon>()
            val back = ArrayList<CsgPolygon>()
            for (p in list) plane.split(p, n.polygons, n.polygons, front, back)
            if (front.isNotEmpty()) stack += (n.front ?: CsgNode().also { n.front = it }) to front
            if (back.isNotEmpty()) stack += (n.back ?: CsgNode().also { n.back = it }) to back
        }
    }

    companion object {
        fun of(polygons: List<CsgPolygon>) = CsgNode().also { it.build(polygons) }
    }
}

/**
 * a solid of constructive solid geometry: its [polygons], which close it; combined with others by [union] (also
 * `+`), [subtract] (also `-`) and [intersect], as csg.js does, see above; made of a closed mesh by [solidOf] and made
 * a mesh again by [toMeshData]
 */
class Solid(val polygons: List<CsgPolygon>) {
    /** what is in this or in [other] */
    fun union(other: Solid): Solid {
        val a = CsgNode.of(polygons)
        val b = CsgNode.of(other.polygons)
        a.clipTo(b)
        b.clipTo(a)
        b.invert()
        b.clipTo(a)
        b.invert()
        a.build(b.all())
        return Solid(a.all())
    }

    /** what is in this but not in [other] */
    fun subtract(other: Solid): Solid {
        val a = CsgNode.of(polygons)
        val b = CsgNode.of(other.polygons)
        a.invert()
        a.clipTo(b)
        b.clipTo(a)
        b.invert()
        b.clipTo(a)
        b.invert()
        a.build(b.all())
        a.invert()
        return Solid(a.all())
    }

    /** what is in both this and [other] */
    fun intersect(other: Solid): Solid {
        val a = CsgNode.of(polygons)
        val b = CsgNode.of(other.polygons)
        a.invert()
        b.clipTo(a)
        b.invert()
        a.clipTo(b)
        b.clipTo(a)
        a.build(b.all())
        a.invert()
        return Solid(a.all())
    }

    operator fun plus(other: Solid) = union(other)
    operator fun minus(other: Solid) = subtract(other)

    /** everything outside this, its polygons turned around */
    fun inverse() = Solid(polygons.map { it.flipped() })

    /**
     * this as a mesh: every polygon of the solid one convex polygon of the mesh, with the positions, normals and texture
     * coordinates of its corners; normals that vanished where a polygon was split are those of its plane
     */
    fun toMeshData(): MeshData {
        val positions = ArrayList<Vector3>()
        val normals = ArrayList<Vector3>()
        val textureCoords = ArrayList<Vector2>()
        val indexed = ArrayList<IndexedPolygon>(polygons.size)
        for (p in polygons) {
            val indices = List(p.vertices.size) { positions.size + it }
            for (c in p.vertices) {
                positions += c.position
                normals += c.normal.let { if (it.squaredLength > 1e-24) it.normalized else p.plane.normal }
                textureCoords += c.texCoord
            }
            indexed += IndexedPolygon(indices, indices, emptyList(), indices, emptyList(), emptyList())
        }
        return MeshData(VertexData(positions, textureCoords, emptyList(), normals), indexed)
    }
}

/**
 * the solid closed by [mesh], its polygons counterclockwise seen from outside; with its normals and texture
 * coordinates when it has them, else those of its faces and none; polygons of no area left out. Polygons that are not
 * convex or have holes are triangulated first
 */
fun solidOf(mesh: IMeshData): Solid {
    val convex = mesh.polygons.all {
        it.holes.isEmpty() && (it.positions.size == 3 || (it.isConvex(mesh.vertexData) && isFlat(it.positions, mesh.vertexData.positions)))
    }
    val source = if (convex) mesh else mesh.triangulate()
    val vertexData = source.vertexData
    val polygons = ArrayList<CsgPolygon>(source.polygons.size)
    for (polygon in source.polygons) {
        val p = polygon.positions
        val plane = (1 until p.size - 1).firstNotNullOfOrNull { i ->
            CsgPlane.through(vertexData.positions[p[0]], vertexData.positions[p[i]], vertexData.positions[p[i + 1]])
        } ?: continue
        val vertices = p.indices.map { k ->
            CsgVertex(
                vertexData.positions[p[k]],
                polygon.normals.getOrNull(k)?.let { vertexData.normals[it] } ?: plane.normal,
                polygon.textureCoords.getOrNull(k)?.let { vertexData.textureCoords[it] } ?: Vector2.ZERO
            )
        }
        polygons += CsgPolygon(vertices, plane)
    }
    return Solid(polygons)
}

/** whether the corners [indices] of [positions] lie in one plane, within the epsilon, by the plane of their Newell normal */
private fun isFlat(indices: List<Int>, positions: List<Vector3>): Boolean {
    var n = Vector3.ZERO
    var centre = Vector3.ZERO
    for (k in indices.indices) {
        val a = positions[indices[k]]
        val b = positions[indices[(k + 1) % indices.size]]
        n += Vector3((a.y - b.y) * (a.z + b.z), (a.z - b.z) * (a.x + b.x), (a.x - b.x) * (a.y + b.y))
        centre += a
    }
    if (n.squaredLength < 1e-24) return true
    val unit = n.normalized
    centre /= indices.size.toDouble()
    return indices.all { kotlin.math.abs(unit.dot(positions[it] - centre)) <= CSG_EPSILON / 2 }
}

/** this mesh as a solid, see [solidOf] */
fun IMeshData.toSolid() = solidOf(this)
