package org.openrndr.extra.meshgenerators.implicit

import org.openrndr.math.Vector3
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Signed distances of shapes, negative inside, and their smooth booleans, for [implicitMesh] */
object Sdf {
    /** a sphere of [radius] about the origin, at [p] */
    fun sphere(p: Vector3, radius: Double): Double = p.length - radius

    /** an ellipsoid of radii [r] about the origin, at [p], nearly its distance, as Quilez has it */
    fun ellipsoid(p: Vector3, r: Vector3): Double {
        val k0 = Vector3(p.x / r.x, p.y / r.y, p.z / r.z).length
        val k1 = Vector3(p.x / (r.x * r.x), p.y / (r.y * r.y), p.z / (r.z * r.z)).length
        return if (k1 < 1e-12) -minOf(r.x, r.y, r.z) else k0 * (k0 - 1.0) / k1
    }

    /** a capsule from [a] of radius [ra] to [b] of radius [rb], tapering between, at [p] */
    fun cone(p: Vector3, a: Vector3, b: Vector3, ra: Double, rb: Double): Double {
        val ab = b - a
        val t = ((p - a).dot(ab) / ab.dot(ab)).coerceIn(0.0, 1.0)
        return (p - (a + ab * t)).length - (ra + (rb - ra) * t)
    }

    /** the union of [a] and [b], rounded over [k], so that they flow into each other */
    fun union(a: Double, b: Double, k: Double): Double {
        val h = (0.5 + 0.5 * (b - a) / k).coerceIn(0.0, 1.0)
        return b + (a - b) * h - k * h * (1.0 - h)
    }

    /** [a] less [b], rounded over [k] */
    fun subtract(a: Double, b: Double, k: Double) = -union(-a, b, k)

    /** what is in both [a] and [b], its edges rounded over [k] */
    fun intersect(a: Double, b: Double, k: Double) = -union(-a, -b, k)

    /** a box of half sizes [h] about the origin, at [p] */
    fun box(p: Vector3, h: Vector3): Double = roundBox(p, h, 0.0)

    /** a box of half sizes [h] about the origin, its edges rounded by [r], within those sizes, at [p] */
    fun roundBox(p: Vector3, h: Vector3, r: Double): Double {
        val q = Vector3(abs(p.x) - h.x + r, abs(p.y) - h.y + r, abs(p.z) - h.z + r)
        return sqrt(max(q.x, 0.0) * max(q.x, 0.0) + max(q.y, 0.0) * max(q.y, 0.0) + max(q.z, 0.0) * max(q.z, 0.0)) +
            min(max(q.x, max(q.y, q.z)), 0.0) - r
    }

    /** a cylinder upright about the y axis, [radius] wide and [halfHeight] each way from the origin, at [p] */
    fun cylinder(p: Vector3, radius: Double, halfHeight: Double): Double {
        val dr = sqrt(p.x * p.x + p.z * p.z) - radius
        val dy = abs(p.y) - halfHeight
        return sqrt(max(dr, 0.0) * max(dr, 0.0) + max(dy, 0.0) * max(dy, 0.0)) + min(max(dr, dy), 0.0)
    }

    /** a ring of [major] radius about the y axis, its tube [minor] thick, at [p] */
    fun torus(p: Vector3, major: Double, minor: Double): Double {
        val r = sqrt(p.x * p.x + p.z * p.z) - major
        return sqrt(r * r + p.y * p.y) - minor
    }

    /** a rectangle of half sizes [hx] by [hy] about the origin, in the plane, at [x], [y] */
    fun box2(x: Double, y: Double, hx: Double, hy: Double): Double {
        val dx = abs(x) - hx
        val dy = abs(y) - hy
        return sqrt(max(dx, 0.0) * max(dx, 0.0) + max(dy, 0.0) * max(dy, 0.0)) + min(max(dx, dy), 0.0)
    }

    /**
     * a shape of the plane, its distance [d2] at the point, extruded [half] each way along z from the origin, at [z],
     * its edges rounded by [r]
     */
    fun extrude(d2: Double, z: Double, half: Double, r: Double = 0.0): Double {
        val a = d2 + r
        val b = abs(z) - half + r
        return sqrt(max(a, 0.0) * max(a, 0.0) + max(b, 0.0) * max(b, 0.0)) + min(max(a, b), 0.0) - r
    }
}
