package org.openrndr.extra.meshgenerators

import org.openrndr.math.Matrix44
import org.openrndr.math.Spherical
import org.openrndr.math.Vector2
import org.openrndr.math.Vector3
import org.openrndr.math.YPolarity
import org.openrndr.math.mix
import org.openrndr.math.transforms.rotateY
import org.openrndr.math.transforms.rotateZ
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * The primitives of [IndexedMeshBuilder]: the same shapes, texture coordinates and normals as those of
 * [TriangleMeshBuilder], but with their vertices shared and their quads kept
 */

/** adds [indices] as a polygon, the other way round when [flip], from the same first vertex */
private fun IndexedMeshBuilder.polygon(flip: Boolean, vararg indices: Int) {
    polygon(if (flip) listOf(indices[0]) + indices.drop(1).reversed() else indices.toList())
}

/**
 * The vertices and polygons of a sphere, or the part of one from its north pole to [phiMax] degrees: rows of quads,
 * triangles at the poles, see [sphere] and [hemisphere].
 */
private fun IndexedMeshBuilder.sphericalGrid(
    sides: Int,
    segments: Int,
    radius: Double,
    phiMax: Double,
    uOffset: Double,
    southPole: Boolean,
    flipNormals: Boolean
) {
    val invertFactor = if (flipNormals) -1.0 else 1.0
    val indices = mutableMapOf<Int, Int>()
    // a vertex at every crossing of a meridian and a parallel, made when a polygon needs it
    fun at(s: Int, t: Int): Int = indices.getOrPut(t * (sides + 1) + s) {
        val st = Spherical(s * 360.0 / sides, t * phiMax / segments, radius)
        vertex(st.cartesian, st.cartesian.normalized * invertFactor, Vector2(st.theta / 360.0 + uOffset, 1.0 - st.phi / phiMax))
    }
    for (t in 0 until segments) {
        for (s in 0 until sides) {
            when {
                t == 0 -> polygon(flipNormals, at(s, t), at(s, t + 1), at(s + 1, t + 1))
                southPole && t == segments - 1 -> polygon(flipNormals, at(s + 1, t + 1), at(s + 1, t), at(s, t))
                else -> polygon(flipNormals, at(s, t), at(s, t + 1), at(s + 1, t + 1), at(s + 1, t))
            }
        }
    }
}

/**
 * Adds a sphere centered at the origin, its poles on the y-axis: rows of quads between triangles at the poles.
 *
 * @param sides the number of steps around its axis
 * @param segments the number of steps from pole to pole
 * @param radius the radius of the sphere
 * @param flipNormals creates an inside-out shape if true
 */
fun IndexedMeshBuilder.sphere(sides: Int, segments: Int, radius: Double, flipNormals: Boolean = false) =
    sphericalGrid(sides, segments, radius, 180.0, 0.0, southPole = true, flipNormals = flipNormals)

/**
 * Adds the upper half of a sphere centered at the origin, its pole on the y-axis.
 *
 * @param sides the number of steps around its axis
 * @param segments the number of steps from the pole to the equator
 * @param radius the radius of the sphere
 * @param flipNormals creates an inside-out shape if true
 */
fun IndexedMeshBuilder.hemisphere(sides: Int, segments: Int, radius: Double, flipNormals: Boolean = false) =
    sphericalGrid(sides, segments, radius, 90.0, 0.5, southPole = false, flipNormals = flipNormals)

/**
 * Adds a tapered cylinder along the z-axis, open at its ends: a grid of quads. Its texture coordinates run around it in
 * u, to the right seen from outside, and along it in v, from 0 at the start to 1 at the end.
 *
 * @param sides the number of sides
 * @param segments the number of segments along the z-axis
 * @param startRadius the radius at the start
 * @param endRadius the radius at the end
 * @param length the length
 * @param flipNormals creates an inside-out shape if true
 * @param center centers it on the xy-plane if true
 */
fun IndexedMeshBuilder.taperedCylinder(
    sides: Int,
    segments: Int,
    startRadius: Double,
    endRadius: Double,
    length: Double,
    flipNormals: Boolean = false,
    center: Boolean = false
) {
    val dphi = (PI * 2) / sides
    val ddeg = 360.0 / sides
    val invertFactor = if (flipNormals) 1.0 else -1.0
    val baseNormal = Vector2(length, endRadius - startRadius).normalized.perpendicular()
        .let { Vector3(x = it.y, y = 0.0, z = it.x) }
    val zOffset = if (center) -length / 2.0 else 0.0

    val grid = List(segments + 1) { segment ->
        val radius = mix(startRadius, endRadius, segment * 1.0 / segments)
        val z = (length / segments) * segment + zOffset
        List(sides + 1) { side ->
            val normal = (Matrix44.rotateZ(side * ddeg) * baseNormal.xyz0).xyz.normalized * invertFactor
            vertex(
                Vector3(cos(side * dphi) * radius, sin(side * dphi) * radius, z),
                normal,
                // seen from outside, u to the right around the axis and v up along it; inside out, u the other way
                Vector2(if (flipNormals) 1.0 - side.toDouble() / sides else side.toDouble() / sides, segment.toDouble() / segments)
            )
        }
    }
    for (segment in 0 until segments) {
        for (side in 0 until sides) {
            polygon(
                flipNormals,
                grid[segment][side], grid[segment][side + 1], grid[segment + 1][side + 1], grid[segment + 1][side]
            )
        }
    }
}

/**
 * Adds a cylinder along the z-axis, open at its ends: a grid of quads.
 *
 * @param sides the number of sides
 * @param segments the number of segments along the z-axis
 * @param radius the radius
 * @param length the length
 * @param flipNormals creates an inside-out shape if true
 * @param center centers it on the xy-plane if true
 */
fun IndexedMeshBuilder.cylinder(
    sides: Int,
    segments: Int,
    radius: Double,
    length: Double,
    flipNormals: Boolean = false,
    center: Boolean = false
) = taperedCylinder(sides, segments, radius, radius, length, flipNormals, center)

/**
 * Adds a plane centered at [center], spanned by [right] and [forward], facing [up]: a grid of quads, counterclockwise
 * seen from `forward × right`, which [up] is by default.
 *
 * Its texture coordinates are those of OpenRNDR's images, (0, 0) at the bottom left of an image: seen from where [up]
 * points, u grows along [right] and v against [forward], so that an image reads upright and unmirrored with its top
 * towards `-forward`. For a positive [width] and [height], u is 0 at the `-right` edge and 1 at the `+right` edge, v is
 * 0 at the `+forward` edge and 1 at the `-forward` edge; with [textureSize] they go up to the number of its repeats
 * instead of 1.
 *
 * @param width the size along [right]
 * @param height the size along [forward]
 * @param widthSegments the number of quads along [right]
 * @param heightSegments the number of quads along [forward]
 * @param textureSize the size of one repeat of the texture, so that it has the same scale on planes of any size; by
 * default the texture covers the plane once
 */
fun IndexedMeshBuilder.plane(
    center: Vector3,
    right: Vector3,
    forward: Vector3,
    up: Vector3 = forward.cross(right).normalized,
    width: Double = 1.0,
    height: Double = 1.0,
    widthSegments: Int = 1,
    heightSegments: Int = 1,
    textureSize: Double? = null
) {
    val forwardStep = forward.normalized * (height / heightSegments)
    val rightStep = right.normalized * (width / widthSegments)
    val corner = center - forward.normalized * (height * 0.5) - right.normalized * (width * 0.5)
    val repeats = textureSize?.let { Vector2(abs(width) / it, abs(height) / it) } ?: Vector2.ONE

    val grid = List(heightSegments + 1) { v ->
        List(widthSegments + 1) { u ->
            vertex(
                corner + forwardStep * v.toDouble() + rightStep * u.toDouble(),
                up,
                Vector2(u.toDouble() / widthSegments, 1.0 - v.toDouble() / heightSegments) * repeats
            )
        }
    }
    for (v in 0 until heightSegments) {
        for (u in 0 until widthSegments) {
            polygon(grid[v + 1][u + 1], grid[v][u + 1], grid[v][u], grid[v + 1][u])
        }
    }
}

/**
 * Adds a box centered at the origin: six planes of quads, see [plane].
 *
 * Its texture coordinates are those of OpenRNDR's images, with (0, 0) at the bottom left: seen from outside every face,
 * u runs to the right and v up, the four sides upright with +y up, the top with -z up and the bottom with +z up. Per
 * face, its normal, the direction of u and the direction of v:
 * +x: (-z, +y), -x: (+z, +y), +y: (+x, -z), -y: (+x, +z), +z: (+x, +y), -z: (-x, +y). Inside out, by [flipNormals],
 * every face is so seen from inside, with v the other way.
 *
 * @param width the size along the x-axis
 * @param height the size along the y-axis
 * @param depth the size along the z-axis
 * @param widthSegments the number of quads along the x-axis
 * @param heightSegments the number of quads along the y-axis
 * @param depthSegments the number of quads along the z-axis
 * @param flipNormals creates an inside-out shape if true
 * @param textureSize the size of one repeat of the texture, so that it has the same scale on every face of boxes of
 * any size; by default the texture covers every face once
 */
fun IndexedMeshBuilder.box(
    width: Double = 1.0,
    height: Double = 1.0,
    depth: Double = 1.0,
    widthSegments: Int = 1,
    heightSegments: Int = 1,
    depthSegments: Int = 1,
    flipNormals: Boolean = false,
    textureSize: Double? = null
) {
    val sizes = Vector3(width, height, depth)
    val segments = listOf(widthSegments, heightSegments, depthSegments)
    fun size(axis: Vector3) = abs(axis.dot(sizes))
    fun segmentsAlong(axis: Vector3) = segments[listOf(abs(axis.x), abs(axis.y), abs(axis.z)).indexOf(1.0)]
    // every face: its normal, the direction of u and the direction of v, normal = u × v
    val faces = listOf(
        Triple(Vector3.UNIT_X, -Vector3.UNIT_Z, Vector3.UNIT_Y),
        Triple(-Vector3.UNIT_X, Vector3.UNIT_Z, Vector3.UNIT_Y),
        Triple(Vector3.UNIT_Y, Vector3.UNIT_X, -Vector3.UNIT_Z),
        Triple(-Vector3.UNIT_Y, Vector3.UNIT_X, Vector3.UNIT_Z),
        Triple(Vector3.UNIT_Z, Vector3.UNIT_X, Vector3.UNIT_Y),
        Triple(-Vector3.UNIT_Z, -Vector3.UNIT_X, Vector3.UNIT_Y)
    )
    for ((normal, u, v) in faces) {
        // forward is against v, so that v runs against forward; inside out, forward is along v and the face looks in
        plane(
            center = normal * (size(normal) / 2.0),
            right = u,
            forward = if (flipNormals) v else -v,
            up = if (flipNormals) -normal else normal,
            width = size(u),
            height = size(v),
            widthSegments = segmentsAlong(u),
            heightSegments = segmentsAlong(v),
            textureSize = textureSize
        )
    }
}

/**
 * The vertices of an envelope turned about the y-axis, with the normals of its segments, and between them a polygon
 * of the [corners] of every step, each a column, 0 or 1, and an end of the segment, 0 or 1; a corner on the axis is
 * the same in both columns and kept once, which makes a triangle; see [cap] and [revolve]
 */
private fun IndexedMeshBuilder.turned(
    sides: Int,
    basePositions: List<Vector3>,
    baseNormals: List<Vector3>,
    corners: List<Pair<Int, Int>>
) {
    val rotations = List(sides + 1) { Matrix44.rotateY(360.0 / sides * it) }
    for (segment in 0 until basePositions.size - 1) {
        val onAxis = listOf(basePositions[segment].x == 0.0, basePositions[segment + 1].x == 0.0)
        // the vertices of a segment take its normal, so they are not shared with the next segment
        val columns = rotations.map { r ->
            val n = (r * baseNormals[segment].xyz0).xyz
            listOf(
                vertex((r * basePositions[segment].xyz0).xyz, n, Vector2.ZERO),
                vertex((r * basePositions[segment + 1].xyz0).xyz, n, Vector2.ZERO)
            )
        }
        val kept = corners.filter { (column, end) -> column == 0 || !onAxis[end] }
        if (kept.size < 3) continue
        for (side in 0 until sides) {
            polygon(kept.map { (column, end) -> columns[side + column][end] })
        }
    }
}

/**
 * Adds a shape made by turning [envelope] about the y-axis, its x the distance to the axis scaled such that the
 * largest is [radius]: a flat disk by default, a bowl or a dome by other envelopes. Quads facing up for an envelope
 * from the axis outward.
 *
 * @param sides the number of steps around the axis
 */
fun IndexedMeshBuilder.cap(
    sides: Int,
    radius: Double,
    envelope: List<Vector2> = listOf(Vector2(0.0, 0.0), Vector2(1.0, 0.0))
) {
    val a = (envelope.maxByOrNull { it.x } ?: Vector2(1.0, 0.0)).x
    val basePositions = envelope.map { Vector3((it.x / a) * radius, it.y, 0.0) }
    val baseNormals = envelope.zipWithNext().map { (p, q) ->
        (q - p).normalized.perpendicular(YPolarity.CCW_POSITIVE_Y).let { Vector3(it.x, it.y, 0.0) }
    }
    turned(sides, basePositions, baseNormals, listOf(0 to 0, 0 to 1, 1 to 1, 1 to 0))
}

/**
 * Adds a shape made by turning [envelope] about the y-axis, its y scaled to [length] and centered: an open cylinder
 * by default. Quads facing outward for an envelope going up.
 *
 * @param sides the number of steps around the axis
 */
fun IndexedMeshBuilder.revolve(
    sides: Int,
    length: Double,
    envelope: List<Vector2> = listOf(Vector2(1.0, 0.0), Vector2(1.0, 1.0))
) {
    val a = (envelope.maxByOrNull { it.y } ?: Vector2(0.0, 1.0)).y
    val basePositions = envelope.map { Vector3(it.x, (it.y / a - 0.5) * length, 0.0) }
    val baseNormals = envelope.zipWithNext().map { (p, q) ->
        ((q - p).normalized.perpendicular() * Vector2(1.0, -1.0)).let { Vector3(it.x, it.y, 0.0) }
    }
    turned(sides, basePositions, baseNormals, listOf(0 to 0, 1 to 0, 1 to 1, 0 to 1))
}

/**
 * Adds a dodecahedron centered at the origin: twelve pentagons with the normals of their faces.
 *
 * @param radius the scale of the dodecahedron: its corners are √3 × [radius] from its center
 */
fun IndexedMeshBuilder.dodecahedron(radius: Double = 1.0) {
    val t = (1.0 + sqrt(5.0)) / 2
    val r = 1 / t
    val corners = listOf(
        // (±1, ±1, ±1)
        Vector3(-1.0, -1.0, -1.0), Vector3(-1.0, -1.0, 1.0), Vector3(-1.0, 1.0, -1.0), Vector3(-1.0, 1.0, 1.0),
        Vector3(1.0, -1.0, -1.0), Vector3(1.0, -1.0, 1.0), Vector3(1.0, 1.0, -1.0), Vector3(1.0, 1.0, 1.0),
        // (0, ±1/φ, ±φ)
        Vector3(0.0, -r, -t), Vector3(0.0, -r, t), Vector3(0.0, r, -t), Vector3(0.0, r, t),
        // (±1/φ, ±φ, 0)
        Vector3(-r, -t, 0.0), Vector3(-r, t, 0.0), Vector3(r, -t, 0.0), Vector3(r, t, 0.0),
        // (±φ, 0, ±1/φ)
        Vector3(-t, 0.0, -r), Vector3(t, 0.0, -r), Vector3(-t, 0.0, r), Vector3(t, 0.0, r)
    ).map { it * radius }
    val faces = listOf(
        listOf(3, 11, 7, 15, 13), listOf(7, 19, 17, 6, 15), listOf(17, 4, 8, 10, 6), listOf(8, 0, 16, 2, 10),
        listOf(0, 12, 1, 18, 16), listOf(6, 10, 2, 13, 15), listOf(2, 16, 18, 3, 13), listOf(18, 1, 9, 11, 3),
        listOf(4, 14, 12, 0, 8), listOf(11, 9, 5, 19, 7), listOf(19, 5, 14, 4, 17), listOf(1, 12, 14, 5, 9)
    )
    for (face in faces) {
        val p = face.map { corners[it] }
        val normal = (p[1] - p[0]).cross(p[2] - p[0]).normalized
        polygon(p.map { vertex(it, normal, it.sphericalTextureCoord()) })
    }
}

/** a texture coordinate of the direction of this vector, wrapped around the y-axis */
private fun Vector3.sphericalTextureCoord(): Vector2 {
    val spherical = Spherical.fromVector(this.normalized)
    return Vector2(spherical.theta / 360.0 + 0.5, 1.0 - spherical.phi / 180.0)
}
