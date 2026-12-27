import org.openrndr.application
import org.openrndr.color.ColorRGBa
import org.openrndr.extra.camera.Orbital
import org.openrndr.extra.mesh.halfedge.HalfEdgeMesh
import org.openrndr.extra.mesh.halfedge.edgeLoop
import org.openrndr.extra.mesh.halfedge.faceLoop
import org.openrndr.extra.mesh.halfedge.loopCut
import org.openrndr.extra.mesh.halfedge.subdivide
import org.openrndr.extra.mesh.halfedge.wireframe
import org.openrndr.math.Vector3
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Edge loops and loop cuts, by [HalfEdgeMesh]: four things, two by two. A ring with an edge loop on it in red, the edges
 * end to end round it, and in pink a face loop, the band of quads that the edge ring of one of them goes across. A
 * cube with loop cuts across it, each a cut through all the quads of an edge ring, as many each way as the mouse is
 * to the right. A cube rounded three times by the subdivision of Catmull and Clark, which makes a ball of it. And the
 * same with two loop cuts each way first, near its edges, as near as the mouse is to the right: the loops hold the
 * surface, and it stays a cube with rounded edges.
 *
 * Drag to orbit, scroll to zoom.
 */
fun main() = application {
    configure {
        width = 720
        height = 720
    }
    program {
        val shown = mutableListOf<EdgedMesh>()
        var last: Double? = null

        extend(Orbital()) {
            eye = Vector3(0.0, 1.3, 3.7)
            fov = 35.0
            near = 0.02
        }
        extend {
            // in twenty steps, so that it is not made anew for every point the mouse moves
            val amount = mouseAmount(20)
            if (amount != last) {
                last = amount
                shown.forEach { it.close() }
                shown.clear()
                shown += loopsAndCuts(amount)
            }
            drawer.clear(HALF_EDGE_GREY)
            for (s in shown) s.draw(drawer)
        }
        ended.listen { shown.forEach { it.close() } }
    }
}

private val pink = ColorRGBa(250 / 255.0, 120 / 255.0, 120 / 255.0)

/**
 * the four of the demo, two by two, for an [amount] from 0 to 1: a ring with an edge loop and a face loop; a cube
 * with one to five loop cuts each way; a cube rounded; and one rounded with loop cuts near its edges, from 0.4 of the
 * way along them to 0.04. Edge loops are drawn as thin red rods
 */
fun loopsAndCuts(amount: Double): List<EdgedMesh> {
    val parts = mutableListOf<EdgedMesh>()
    // an edge loop as rods: the edges of the polygon of its vertices
    fun rods(mesh: HalfEdgeMesh, loop: List<Int>, by: Vector3) {
        parts += HalfEdgeMesh.of(loop.map { mesh.position(mesh.origin[it]) + by }, listOf(IntArray(loop.size) { it }))
            .wireframe(0.006, 6).edged(30.0, edged = false) { ColorRGBa.RED }
    }
    fun show(mesh: HalfEdgeMesh, by: Vector3, band: Set<Int> = emptySet()) {
        parts += mesh.movedBy(by).edged(30.0) { if (it in band) pink else ColorRGBa.WHITE }
    }
    // an edge of a cube along each of the three ways
    fun ways(cube: HalfEdgeMesh) = listOf(Vector3.UNIT_X, Vector3.UNIT_Y, Vector3.UNIT_Z).map { way ->
        cube.edgeList.first { abs((cube.position(cube.target(it)) - cube.position(cube.origin[it])).normalized.dot(way)) > 0.9 }
    }

    val ring = quadRing(24, 12, 0.38, 0.16)
    val at = Vector3(-0.5, 0.5, 0.0)
    // an edge along the top of the ring: its loop goes round the ring, and its ring round the section, a band there
    val along = ring.edgeList.first {
        abs(ring.position(ring.origin[it]).y - 0.16) < 1e-6 && abs(ring.position(ring.target(it)).y - 0.16) < 1e-6 && ring.position(ring.origin[it]).z > 0.3
    }
    rods(ring, ring.edgeLoop(along), at)
    show(ring, at, ring.faceLoop(along).toSet())

    val cuts = gridCube(0.6, 1)
    val count = 1 + (amount * 4.0).roundToInt()
    val made = ways(cuts).flatMap { h -> (1..count).map { k -> cuts.loopCut(h, 1.0 / (count + 2 - k)) } }
    for (cut in made) rods(cuts, cuts.edgeLoop(cut[0]), Vector3(0.5, 0.5, 0.0))
    show(cuts, Vector3(0.5, 0.5, 0.0))

    val ball = gridCube(0.6, 1)
    repeat(3) { ball.subdivide() }
    show(ball, Vector3(-0.5, -0.5, 0.0))

    val held = gridCube(0.6, 1)
    val near = 0.4 - 0.36 * amount
    // two each way: one near either end of the edges it goes across
    for (h in ways(held)) { held.loopCut(h, near); held.loopCut(h, (1.0 - 2.0 * near) / (1.0 - near)) }
    repeat(3) { held.subdivide() }
    show(held, Vector3(0.5, -0.5, 0.0))
    return parts
}

/** a ring lying in the xz plane, of [u] quads round it and [v] round its section, a circle of [tube], [radius] from the middle */
fun quadRing(u: Int, v: Int, radius: Double, tube: Double): HalfEdgeMesh {
    val positions = (0 until u).flatMap { i ->
        val a = 2.0 * PI * i / u
        (0 until v).map { j -> (2.0 * PI * (j + 3) / v).let { b -> Vector3((radius + tube * cos(b)) * cos(a), tube * sin(b), (radius + tube * cos(b)) * sin(a)) } }
    }
    val quads = (0 until u).flatMap { i -> (0 until v).map { j -> intArrayOf(i * v + j, i * v + (j + 1) % v, ((i + 1) % u) * v + (j + 1) % v, ((i + 1) % u) * v + j) } }
    return HalfEdgeMesh.of(positions, quads)
}
