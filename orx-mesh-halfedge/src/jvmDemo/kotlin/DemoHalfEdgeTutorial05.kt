import org.openrndr.application
import org.openrndr.color.ColorRGBa
import org.openrndr.extra.camera.Orbital
import org.openrndr.extra.mesh.halfedge.HalfEdgeMesh
import org.openrndr.extra.mesh.halfedge.extrude
import org.openrndr.extra.mesh.halfedge.inset
import org.openrndr.extra.mesh.halfedge.selectFaces
import org.openrndr.math.Vector3

/**
 * Half-edge tutorial 5: extrude and inset.
 *
 * [extrude] moves faces out and builds walls between them and the faces they were joined to. Which faces are moved
 * together matters. On the left each face of the top is extruded on its own, each by a height of its own: a wall
 * goes round every one of them. In the middle the same faces are extruded together, as one region: they stay joined,
 * and the walls go round the outside only.
 *
 * [inset] makes a face smaller within itself, with a ring of quads between it and where its edges were. On the right
 * every face of the cube is inset, the rings yellow, and then extruded inwards, by a distance under nothing, which
 * leaves a pocket in each. The moved faces are red and the walls pink.
 *
 * Move the mouse to the right to extrude further. Drag to orbit, scroll to zoom.
 */
fun main() = application {
    configure {
        width = 720
        height = 720
    }
    program {
        val meshes = MouseMeshes { amount ->
            val distance = 0.02 + 0.28 * amount
            val cube = gridCube(0.6, 3)
            fun topOf(mesh: HalfEdgeMesh) = mesh.selectFaces { mesh.faceNormal(it).normalized.y > 0.9 }

            // each face of the top alone, each to a height of its own
            val alone = cube.copy()
            val aloneTop = topOf(alone)
            val aloneWalls = aloneTop.withIndex().flatMap { (i, f) -> alone.extrude(listOf(f), distance * (0.3 + 0.7 * ((i * 5) % 9) / 8.0)) }.toSet()

            // the faces of the top together
            val together = cube.copy()
            val togetherTop = topOf(together)
            val togetherWalls = together.extrude(togetherTop, distance).toSet()

            // every face inset, then pushed in
            val pocketed = cube.copy()
            val sides = pocketed.faceList
            val rings = pocketed.inset(sides, 0.04).toSet()
            val pocketWalls = sides.flatMap { pocketed.extrude(listOf(it), -distance * 0.4) }.toSet()

            fun tint(top: Set<Int>, walls: Set<Int>) = { f: Int -> if (f in top) ColorRGBa.RED else if (f in walls) HALF_EDGE_PINK else ColorRGBa.WHITE }
            listOf(
                alone.movedBy(Vector3(-0.9, 0.0, 0.0)).edged(tint = tint(aloneTop, aloneWalls)),
                together.edged(tint = tint(togetherTop, togetherWalls)),
                pocketed.movedBy(Vector3(0.9, 0.0, 0.0)).edged { f -> if (f in sides) ColorRGBa.RED else if (f in pocketWalls) HALF_EDGE_PINK else if (f in rings) HALF_EDGE_YELLOW else ColorRGBa.WHITE }
            )
        }

        extend(Orbital()) {
            eye = Vector3(0.8, 1.8, 3.6)
            fov = 35.0
            near = 0.02
        }
        extend {
            drawer.clear(HALF_EDGE_GREY)
            for (m in meshes.at(this@program)) m.draw(drawer)
        }
        ended.listen { meshes.close() }
    }
}
