package implicit

import org.openrndr.application
import org.openrndr.draw.loadFont
import org.openrndr.extra.camera.Orbital
import org.openrndr.extra.meshgenerators.implicit.Sdf
import org.openrndr.extra.meshgenerators.implicit.implicitMesh
import org.openrndr.extra.meshgenerators.implicit.parallelSlices
import org.openrndr.math.Vector3

/**
 * Implicit surface tutorial 2: shapes and how to join them.
 *
 * [Sdf] has the signed distances of common shapes, each about the origin, of the place it is given. At the top, from
 * left to right: [Sdf.sphere], [Sdf.roundBox], [Sdf.cylinder], [Sdf.torus], [Sdf.cone] from one point to another,
 * tapering, and [Sdf.ellipsoid]. To put a shape elsewhere, move the place the other way: `Sdf.sphere(p - c, r)` is a
 * sphere about `c`.
 *
 * Fields join by their values: the least of two is their union, the most their intersection, and the most of one and
 * minus the other the first less the second. Below, a box and a sphere by [Sdf.union], [Sdf.subtract] and
 * [Sdf.intersect]: those round where the two meet, over a width `k`, so that they flow into each other; from sharp at
 * the left to `k` = 0.3 as the mouse goes right.
 *
 * Drag to orbit, scroll to zoom.
 */
fun main() = application {
    configure {
        width = 720
        height = 720
    }
    program {
        val font = loadFont("demo-data/fonts/IBMPlexMono-Regular.ttf", 14.0)
        fun mesh(size: Double, cell: Double, field: (Vector3) -> Double) =
            DrawnMesh(implicitMesh(Vector3(-size, -size, -size), Vector3(size, size, size), cell, forEachSlice = parallelSlices, field = field))

        val shapes = listOf<(Vector3) -> Double>(
            { p -> Sdf.sphere(p, 0.22) },
            { p -> Sdf.roundBox(p, Vector3(0.2, 0.2, 0.2), 0.05) },
            { p -> Sdf.cylinder(p, 0.15, 0.22) },
            { p -> Sdf.torus(Vector3(p.x, p.z, p.y), 0.17, 0.06) },
            { p -> Sdf.cone(p, Vector3(-0.1, -0.15, 0.0), Vector3(0.1, 0.15, 0.0), 0.12, 0.05) },
            { p -> Sdf.ellipsoid(p, Vector3(0.24, 0.14, 0.18)) }
        ).map { mesh(0.3, 0.01, it) }

        val booleans = MouseMade(20, { old -> old.forEach { it.destroy() } }) { amount ->
            val k = 0.3 * amount
            val box = { p: Vector3 -> Sdf.box(p, Vector3(0.3, 0.3, 0.3)) }
            val ball = { p: Vector3 -> Sdf.sphere(p - Vector3(0.22, 0.22, 0.22), 0.3) }
            listOf<(Vector3) -> Double>(
                { p -> Sdf.union(box(p), ball(p), k) },
                { p -> Sdf.subtract(box(p), ball(p), k) },
                { p -> Sdf.intersect(box(p), ball(p), k) }
            ).map { field -> mesh(0.65, 0.015) { p -> field(p) } }
        }

        extend(Orbital()) {
            eye = Vector3(0.0, 0.0, 4.6)
            lookAt = Vector3(0.0, 0.1, 0.0)
            fov = 40.0
        }
        extend {
            drawer.clear(IMPLICIT_BACKGROUND)
            for ((i, shape) in shapes.withIndex()) shape.draw(drawer, Vector3(-1.4 + 0.56 * i, 0.75, 0.0))
            for ((i, joined) in booleans.at(this@program).withIndex()) joined.draw(drawer, Vector3(-1.15 + 1.15 * i, -0.45, 0.0))
            drawer.caption(font, listOf(
                "sphere, roundBox, cylinder, torus, cone, ellipsoid",
                "a box and a sphere by union, subtract and intersect, k = ${"%.3f".format(0.3 * mouseAmount(20))}"
            ))
        }
    }
}
