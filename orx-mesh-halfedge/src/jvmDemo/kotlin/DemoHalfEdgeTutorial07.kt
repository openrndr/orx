import org.openrndr.application
import org.openrndr.draw.loadFont
import org.openrndr.extra.camera.Orbital
import org.openrndr.extra.mesh.halfedge.extrude
import org.openrndr.extra.mesh.halfedge.inset
import org.openrndr.extra.mesh.halfedge.subdivide
import org.openrndr.math.Vector3

/**
 * Half-edge tutorial 7: subdivision and creases.
 *
 * A few faces can stand for a smooth surface. On the left is such a cage: a box with its top inset and extruded up,
 * and one side extruded out. [subdivide] makes every face of n sides n quads and moves the vertices to where the
 * surface of Catmull and Clark has them; three times over, it gives the smooth shape in the middle, the cage drawn
 * over it in black.
 *
 * Edges can be kept sharp. On the right the edges round the bottom are creases, sharp each time, and the edges round
 * the top are as sharp as the mouse is to the right: sharpness 0 is smooth, 1 is a crease for one subdivision, 3 for
 * three, and anything between is between. `subdivide(sharpness)` gives the sharpness of the edges it made, to hand to
 * the next subdivision.
 *
 * Drag to orbit, scroll to zoom.
 */
fun main() = application {
    configure {
        width = 720
        height = 720
    }
    program {
        val cage = gridCube(0.5, 1)
        fun facing(way: Vector3) = cage.faceList.first { cage.faceNormal(it).normalized.dot(way) > 0.9 }
        val top = facing(Vector3.UNIT_Y)
        val bottom = facing(-Vector3.UNIT_Y)
        cage.inset(listOf(top), 0.1)
        cage.extrude(listOf(top), 0.25)
        cage.extrude(listOf(facing(Vector3.UNIT_Z)), 0.2)
        val topRim = cage.faceEdges(top)
        val bottomRim = cage.faceEdges(bottom)

        val font = loadFont("demo-data/fonts/IBMPlexMono-Regular.ttf", 14.0)
        var caption = emptyList<String>()
        val places = listOf(Vector3(-0.9, 0.0, 0.0), Vector3.ZERO, Vector3(0.9, 0.0, 0.0))
        val lines = places.drop(1).flatMap { cage.movedBy(it).edgeLines(cage.edgeList, 0.0) }

        val meshes = MouseMeshes { amount ->
            val topSharpness = 3.0 * amount
            val smooth = cage.copy()
            repeat(3) { smooth.subdivide() }

            val creased = cage.copy()
            var sharpness = bottomRim.associateWith { 10.0 } + topRim.associateWith { topSharpness }
            repeat(3) { sharpness = creased.subdivide(sharpness) }

            caption = listOf("sharpness of the top: ${"%.2f".format(topSharpness)}, of the bottom: 10")
            listOf(
                cage.movedBy(places[0]).edged(),
                smooth.movedBy(places[1]).edged(edged = false),
                creased.movedBy(places[2]).edged(edged = false)
            )
        }

        extend(Orbital()) {
            eye = Vector3(0.8, 1.4, 3.6)
            fov = 35.0
            near = 0.02
        }
        extend {
            drawer.clear(HALF_EDGE_GREY)
            for (m in meshes.at(this@program)) m.draw(drawer)
            drawer.screenLines(lines, weight = 1.0)
            drawer.caption(font, caption)
        }
        ended.listen { meshes.close() }
    }
}
