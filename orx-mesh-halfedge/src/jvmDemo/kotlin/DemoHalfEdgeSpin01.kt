import org.openrndr.application
import org.openrndr.color.ColorRGBa
import org.openrndr.extra.camera.Orbital
import org.openrndr.extra.mesh.halfedge.HalfEdgeMesh
import org.openrndr.extra.mesh.halfedge.fillHole
import org.openrndr.extra.mesh.halfedge.solidified
import org.openrndr.extra.mesh.halfedge.spin
import org.openrndr.math.Vector3
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Spinning and screwing, by [HalfEdgeMesh]: four things, two by two. A vase: the line of its side spun all the way round
 * an axis, and given a thickness. The same line spun part of the way only, as far as the mouse is to the right. A coil:
 * the outline of an octagon spun about the axis while it rises, a screw, of as many turns as the mouse is to the right,
 * with a face on each end. And a cube with one side spun about a line beside it, extruded and turned step by step, so
 * that it grows an arm round a bend. The rims and ends are red, what the side went through pink, the edges drawn on all.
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
            eye = Vector3(0.0, 1.3, 2.9)
            fov = 35.0
            near = 0.02
        }
        extend {
            // in forty steps, so that it is not made anew for every point the mouse moves
            val amount = mouseAmount()
            if (amount != last) {
                last = amount
                shown.forEach { it.close() }
                shown.clear()
                shown += spinsAndScrews(amount)
            }
            drawer.clear(HALF_EDGE_GREY)
            for (s in shown) s.draw(drawer)
        }
        ended.listen { shown.forEach { it.close() } }
    }
}

private val pink = ColorRGBa(250 / 255.0, 120 / 255.0, 120 / 255.0)

/**
 * the four of the demo, two by two, for an [amount] from 0 to 1: a vase, its side spun all round and made 12
 * millimeters thick; the same spun from 30 to 330 degrees; a coil of an octagon screwed from one turn to four; and a
 * cube with a side spun from 15 to 200 degrees about a line beside it
 */
fun spinsAndScrews(amount: Double): List<EdgedMesh> {
    val parts = mutableListOf<EdgedMesh>()
    fun show(mesh: HalfEdgeMesh, by: Vector3, tint: (Int) -> ColorRGBa) { parts += mesh.movedBy(by).edged(30.0, tint = tint) }
    // the side of the vase, from the axis under it out and up to its mouth
    val side = listOf(0.0 to -0.3, 0.13 to -0.3, 0.2 to -0.16, 0.21 to -0.03, 0.14 to 0.12, 0.09 to 0.2, 0.11 to 0.3).map { (r, y) -> Vector3(r, y, 0.0) }
    for ((degrees, x) in listOf(360.0 to -0.5, 30.0 + 300.0 * amount to 0.5)) {
        val surface = HalfEdgeMesh.spun(side, Vector3.ZERO, Vector3.UNIT_Y, degrees, 32)
        val vase = surface.solidified(0.012, even = true)
        // its faces and their backs come first, then those along its rims
        val first = 2 * surface.faceList.size
        show(vase, Vector3(x, 0.4, 0.0)) { if (it >= first) ColorRGBa.RED else ColorRGBa.WHITE }
    }

    val turns = 1.0 + 3.0 * amount
    val octagon = (0 until 8).map { k -> (2.0 * PI * k / 8).let { Vector3(0.2 + 0.04 * cos(it), -0.26 + 0.04 * sin(it), 0.0) } }
    val coil = HalfEdgeMesh.spun(octagon, Vector3.ZERO, Vector3.UNIT_Y, 360.0 * turns, (24 * turns).toInt(), rise = 0.13 * turns, closed = true)
    val ends = (0 until coil.halfEdges).filter { coil.face[it] < 0 }.mapNotNull { h -> if (coil.face[h] < 0) coil.fillHole(h) else null }.toSet()
    show(coil, Vector3(-0.5, -0.4, 0.0)) { if (it in ends) ColorRGBa.RED else ColorRGBa.WHITE }

    val cube = gridCube(0.24, 1)
    for (v in cube.vertexList) cube.position(v, cube.position(v) - Vector3(0.2, 0.0, 0.1))
    val turned = cube.faceList.first { cube.faceNormal(it).normalized.x > 0.9 }
    // away from the cube: to the right seen from above, by less than nothing
    val swept = cube.spin(listOf(turned), Vector3(-0.08, 0.0, 0.25), Vector3.UNIT_Y, -(15.0 + 185.0 * amount), 14).toSet()
    show(cube, Vector3(0.5, -0.4, 0.0)) { if (it in swept) pink else if (it == turned) ColorRGBa.RED else ColorRGBa.WHITE }
    return parts
}
