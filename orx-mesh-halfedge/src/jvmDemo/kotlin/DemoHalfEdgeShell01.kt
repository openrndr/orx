import org.openrndr.application
import org.openrndr.color.ColorRGBa
import org.openrndr.extra.camera.Orbital
import org.openrndr.extra.mesh.halfedge.HalfEdgeMesh
import org.openrndr.extra.mesh.halfedge.deleteFace
import org.openrndr.extra.mesh.halfedge.dual
import org.openrndr.extra.mesh.halfedge.extrude
import org.openrndr.extra.mesh.halfedge.solidified
import org.openrndr.extra.mesh.halfedge.subdivide
import org.openrndr.math.Vector3

/**
 * A shell, by [HalfEdgeMesh]: a dodecahedron, each of its twelve faces extruded and then deleted, so that twelve open
 * tubes stand on it, rounded four times by the subdivision of Catmull and Clark, and given a thickness; white, the
 * rims of the tubes, where the thickness shows, red, its edges drawn on it. After the sketch Ref_HEM_Shell of the
 * examples of HE_Mesh by Frederik Vanhoutte, 2019.
 *
 * Keys: w its edges drawn or not. Drag to orbit, scroll to zoom.
 */
fun main() = application {
    configure {
        width = 960
        height = 960
    }
    program {
        val (shell, rims) = tubedShell()
        val rim = rims.toSet()
        val edged = shell.edged(60.0) { if (it in rim) ColorRGBa.RED else ColorRGBa.WHITE }
        var edgesShown = true
        keyboard.character.listen { if (it.character == 'w') edgesShown = !edgesShown }

        extend(Orbital()) {
            eye = Vector3(1.3, 0.9, 2.0)
            fov = 35.0
            near = 0.02
        }
        extend {
            drawer.clear(ColorRGBa(55 / 255.0, 55 / 255.0, 55 / 255.0))
            edged.draw(drawer, edgesShown)
        }
        ended.listen { edged.close() }
    }
}

/**
 * the shell: a dodecahedron of [radius], each face extruded by [distance] along its normal and deleted, rounded
 * [levels] times, and [thickness] thick. Gives it and its faces along the rims
 */
fun tubedShell(radius: Double = 0.3, distance: Double = 0.3, thickness: Double = 0.03, levels: Int = 4): Pair<HalfEdgeMesh, List<Int>> {
    // the dodecahedron is what the icosahedron is the other way round: a vertex for each of its faces
    val mesh = icosahedron().dual()
    val scale = radius / mesh.position(0).length
    for (v in mesh.vertexList) mesh.position(v, mesh.position(v) * scale)
    for (f in mesh.faceList) { mesh.extrude(listOf(f), distance); mesh.deleteFace(f) }
    repeat(levels) { mesh.subdivide() }
    val shell = mesh.solidified(thickness)
    // its faces are those of the surface and their backs, and after them those along the rims
    return shell to (2 * mesh.faceList.size until shell.faces).toList()
}
