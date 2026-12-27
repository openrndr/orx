import org.openrndr.application
import org.openrndr.color.ColorRGBa
import org.openrndr.extra.camera.Orbital
import org.openrndr.extra.mesh.halfedge.HalfEdgeMesh
import org.openrndr.extra.mesh.halfedge.Selection
import org.openrndr.extra.mesh.halfedge.distances
import org.openrndr.extra.mesh.halfedge.extrude
import org.openrndr.extra.mesh.halfedge.faces
import org.openrndr.extra.mesh.halfedge.index
import org.openrndr.extra.mesh.halfedge.inset
import org.openrndr.math.Vector3
import org.openrndr.math.Vector4

/**
 * Picking and selections, by [HalfEdgeMesh]: a geodesic sphere, and under the mouse the face that the line from the
 * camera through it meets first, found by an index of the mesh, red; with the faces next to it, and those next to
 * them, as far as asked, a selection grown, pink; and every vertex colored by how far it is from that selection along
 * the edges, blue near it and white far off.
 *
 * Keys: 1 to 5 how far the selection is grown, space the selection raised, i each of its faces inset, r the sphere as
 * it was. Drag to orbit, scroll to zoom.
 */
fun main() = application {
    configure {
        width = 1280
        height = 720
    }
    program {
        var mesh = geodesicSphere(0.5)
        var index = mesh.index()
        var shown: EdgedMesh? = null
        var picked = -1
        var steps = 2
        fun build() {
            shown?.close()
            shown = pickedMesh(mesh, picked, steps)
        }
        // the mesh changed: what was picked is another face now, and the index is of the mesh as it was
        fun changed() { index = mesh.index(); picked = -1; build() }
        build()
        keyboard.character.listen { e ->
            when (e.character) {
                in '1'..'5' -> { steps = e.character - '1'; build() }
                ' ' -> if (picked >= 0) { mesh.extrude(pickedSelection(mesh, picked, steps), 0.03); changed() }
                'i' -> if (picked >= 0) { mesh.inset(pickedSelection(mesh, picked, steps), 0.006); changed() }
                'r' -> { mesh = geodesicSphere(0.5); changed() }
            }
        }

        extend(Orbital()) {
            eye = Vector3(0.0, 0.6, 2.2)
            fov = 35.0
            near = 0.02
        }
        extend {
            // the line from the camera through the mouse: from where it is on the near side of what the camera sees to where it is on the far side
            val back = (drawer.projection * drawer.view).inversed
            fun at(depth: Double) = (back * Vector4(2.0 * mouse.position.x / width - 1.0, 1.0 - 2.0 * mouse.position.y / height, depth, 1.0)).let { it.xyz / it.w }
            val from = at(-1.0)
            val under = index.raycast(from, at(1.0) - from)?.first ?: -1
            if (under != picked) { picked = under; build() }
            drawer.clear(HALF_EDGE_GREY)
            shown?.draw(drawer)
        }
        ended.listen { shown?.close() }
    }
}

/** the face [picked] of [mesh] with the faces next to it, and those next to them, [steps] times; nothing where none is picked */
fun pickedSelection(mesh: HalfEdgeMesh, picked: Int, steps: Int): Selection = mesh.faces(if (picked >= 0) listOf(picked) else emptyList()).grown(steps)

/**
 * [mesh] to draw: the face [picked] red, the rest of its [pickedSelection] pink, and every vertex colored by how far it
 * is from the selection along the edges, blue next to it and white from 0.7 on; all white where nothing is picked.
 * The colors of the vertices are given to the mesh for it, and stay
 */
fun pickedMesh(mesh: HalfEdgeMesh, picked: Int, steps: Int): EdgedMesh {
    val selection = pickedSelection(mesh, picked, steps)
    val far = if (selection.isEmpty()) null else mesh.distances(selection.vertices())
    val near = ColorRGBa(0.05, 0.2, 1.0)
    val pink = ColorRGBa(1.0, 0.25, 0.25)
    mesh.mapColors { v -> if (far == null) ColorRGBa.WHITE else (far[v] / 0.7).coerceIn(0.0, 1.0).let { t -> ColorRGBa(near.r + (1.0 - near.r) * t, near.g + (1.0 - near.g) * t, 1.0) } }
    // the selection in its own colors, not in those of its vertices
    for (v in selection.vertices()) mesh.color(v, ColorRGBa.WHITE)
    return mesh.edged(30.0) { f -> if (f == picked) ColorRGBa.RED else if (f in selection) pink else ColorRGBa.WHITE }
}
