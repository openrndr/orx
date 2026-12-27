import org.openrndr.application
import org.openrndr.color.ColorRGBa
import org.openrndr.extra.camera.Orbital
import org.openrndr.extra.mesh.halfedge.HalfEdgeMesh
import org.openrndr.extra.mesh.halfedge.edgeLoop
import org.openrndr.extra.mesh.halfedge.extrude
import org.openrndr.extra.mesh.halfedge.knife
import org.openrndr.extra.mesh.halfedge.loopCut
import org.openrndr.extra.mesh.halfedge.slide
import org.openrndr.extra.mesh.halfedge.subdivide
import org.openrndr.math.Vector3
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Knife cuts and sliding edges, by [HalfEdgeMesh]: four cubes, two by two. On the first a knife is drawn across the top
 * in a zigzag, held from above: it cuts the faces under its line, and turns within them. On the second it goes round a
 * pentagon, and what it cut out is raised. The third has a loop cut round it, slid up and down along the edges it
 * crosses; and the fourth is the third rounded three times by the subdivision of Catmull and Clark, where the loop
 * draws the roundness to the end it is near. The cuts and the loop are red, what is raised pink.
 *
 * Move the mouse left and right to turn the knife and to slide the loop. Drag to orbit, scroll to zoom.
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
            eye = Vector3(0.0, 1.9, 3.1)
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
                shown += knivesAndSlides(amount)
            }
            drawer.clear(HALF_EDGE_GREY)
            for (s in shown) s.draw(drawer)
        }
        ended.listen { shown.forEach { it.close() } }
    }
}

private val pink = ColorRGBa(250 / 255.0, 120 / 255.0, 120 / 255.0)

/**
 * the four of the demo, two by two, for an [amount] from 0 to 1: a cube of four by four faces a side with a zigzag
 * cut across its top, turned a quarter turn over the amount; one with a pentagon cut into its top, turned so, and
 * raised; a cube with a loop cut slid from near its foot to near its top; and that rounded. The cuts and the loop are
 * drawn as thin red rods
 */
fun knivesAndSlides(amount: Double): List<EdgedMesh> {
    val parts = mutableListOf<EdgedMesh>()
    // an edge as a thin rod of four sides
    fun rod(a: Vector3, b: Vector3, by: Vector3): EdgedMesh {
        val along = (b - a).normalized
        val u = (if (abs(along.y) < 0.9) Vector3.UNIT_Y else Vector3.UNIT_X).cross(along).normalized * 0.005
        val v = along.cross(u)
        val p = listOf(a, b).flatMap { e -> listOf(e - u - v, e + u - v, e + u + v, e - u + v).map { it + by } }
        return HalfEdgeMesh.of(p, listOf(intArrayOf(0, 1, 5, 4), intArrayOf(1, 2, 6, 5), intArrayOf(2, 3, 7, 6), intArrayOf(3, 0, 4, 7), intArrayOf(3, 2, 1, 0), intArrayOf(4, 5, 6, 7)))
            .edged(30.0, edged = false) { ColorRGBa.RED }
    }
    fun rods(mesh: HalfEdgeMesh, edges: List<Int>, by: Vector3) { for (h in edges) parts += rod(mesh.position(mesh.origin[h]), mesh.position(mesh.target(h)), by) }
    fun show(mesh: HalfEdgeMesh, by: Vector3, raised: Set<Int> = emptySet()) {
        parts += mesh.movedBy(by).edged(30.0) { if (it in raised) pink else ColorRGBa.WHITE }
    }
    val angle = amount * PI / 2.0
    // a place over the top of a cube, turned about its middle
    fun over(x: Double, z: Double) = Vector3(x * cos(angle) - z * sin(angle), 1.0, x * sin(angle) + z * cos(angle))
    val down = Vector3(0.0, -1.0, 0.0)

    val zigzag = gridCube(0.6, 4)
    val at = Vector3(-0.5, 0.5, 0.0)
    val cut = zigzag.knife(listOf(over(-0.6, -0.1), over(-0.11, 0.17), over(0.07, -0.16), over(0.6, 0.12)), down)
    rods(zigzag, cut, at)
    show(zigzag, at)

    val pentagon = gridCube(0.6, 4)
    val corners = (0 until 5).map { k -> (2.0 * PI * k / 5).let { over(0.22 * cos(it), 0.22 * sin(it)) } }
    val outline = pentagon.knife(corners + corners[0], down)
    // within it: the faces of the top with every vertex to the same side of all five of its sides
    val turn = (corners[1] - corners[0]).cross(corners[2] - corners[1]).y
    val within = pentagon.faceList.filter { f ->
        pentagon.faceNormal(f).normalized.y > 0.9 && pentagon.faceVertices(f).all { v ->
            val p = pentagon.position(v)
            corners.indices.all { k -> (corners[(k + 1) % 5] - corners[k]).cross(p - corners[k]).y * turn > -1e-6 }
        }
    }
    val raised = HashSet<Int>()
    if (within.isNotEmpty()) { raised += pentagon.extrude(within, 0.12); raised += within }
    // the edges of the outline went up with what they are about
    rods(pentagon, outline, Vector3(0.5, 0.5, 0.0))
    show(pentagon, Vector3(0.5, 0.5, 0.0), raised)

    val t = -0.85 + 1.7 * amount
    for ((levels, x) in listOf(0 to -0.5, 3 to 0.5)) {
        val cube = gridCube(0.6, 1)
        val upright = cube.edgeList.first { abs(cube.position(cube.target(it)).y - cube.position(cube.origin[it]).y) > 0.5 }
        val loop = cube.loopCut(upright)
        // to the side of the loop that is up, whichever way it goes round
        val up = cube.position(cube.target(cube.twin(cube.prev[loop[0]]))).y > 0.0
        cube.slide(loop, if (up) t else -t)
        if (levels == 0) rods(cube, cube.edgeLoop(loop[0]), Vector3(x, -0.5, 0.0))
        repeat(levels) { cube.subdivide() }
        show(cube, Vector3(x, -0.5, 0.0))
    }
    return parts
}
