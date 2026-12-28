import org.openrndr.application
import org.openrndr.color.ColorRGBa
import org.openrndr.draw.loadFont
import org.openrndr.extra.camera.Orbital
import org.openrndr.extra.mesh.halfedge.HalfEdgeMesh
import org.openrndr.extra.mesh.halfedge.poke
import org.openrndr.math.Vector3

/**
 * Half-edge tutorial 3: Euler operators.
 *
 * A mesh is changed by a few small operations that always leave a sound mesh behind, the Euler operators.
 * [HalfEdgeMesh.splitEdge] puts a new vertex on an edge. [HalfEdgeMesh.splitFace] cuts a face in two with a new edge
 * between two of its corners. [HalfEdgeMesh.splitVertex] makes a vertex two, with an edge between them.
 * [HalfEdgeMesh.collapseEdge] and [HalfEdgeMesh.joinFaces] undo these. Everything else, extruding, bevelling,
 * subdividing, is built from them.
 *
 * Three cubes. The middle one gets a roof with a ridge: two of the edges of its top split, the top split in two
 * between the new vertices, and those two moved up. The right one gets a pointed roof with [poke], which is a
 * splitVertex into the top and a splitFace from the new vertex to every other corner; then the new vertex is moved up.
 * The counts at the top show that each operation changes vertices, edges and faces so that V - E + F stays 2.
 *
 * Move the mouse to the right to raise the roofs. Drag to orbit, scroll to zoom.
 */
fun main() = application {
    configure {
        width = 720
        height = 720
    }
    program {
        val font = loadFont("demo-data/fonts/IBMPlexMono-Regular.ttf", 14.0)
        var counts = emptyList<String>()
        fun count(name: String, mesh: HalfEdgeMesh) =
            "$name: ${mesh.vertexList.size} V, ${mesh.edgeList.size} E, ${mesh.faceList.size} F"

        val meshes = MouseMeshes { amount ->
            val height = 0.05 + 0.4 * amount
            val cube = gridCube(0.6, 1)
            fun topOf(mesh: HalfEdgeMesh) = mesh.faceList.first { mesh.faceNormal(it).normalized.y > 0.9 }

            // a ridge: two opposite edges of the top split; each half-edge then leaves the new vertex on it
            val ridged = cube.copy()
            val top = ridged.faceEdges(topOf(ridged))
            val a = ridged.splitEdge(top[0])
            val b = ridged.splitEdge(top[2])
            // the top cut in two along an edge from a to b, and the ridge raised
            val ridge = ridged.splitFace(top[0], top[2])
            for (v in listOf(a, b)) ridged.position(v, ridged.position(v) + Vector3(0.0, height, 0.0))

            // a point: a new vertex in the middle of the top, joined to every corner, and raised
            val pointed = cube.copy()
            val tip = pointed.poke(topOf(pointed))
            pointed.position(tip, pointed.position(tip) + Vector3(0.0, height, 0.0))

            counts = listOf(
                count("cube", cube),
                count("ridge, 2 splitEdge + 1 splitFace", ridged),
                count("point, 1 splitVertex + 3 splitFace", pointed)
            )
            val roof = setOf(ridged.face[ridge], ridged.face[ridged.twin(ridge)])
            listOf(
                cube.movedBy(Vector3(-0.9, 0.0, 0.0)).edged(),
                ridged.edged { if (it in roof) ColorRGBa.RED else ColorRGBa.WHITE },
                pointed.movedBy(Vector3(0.9, 0.0, 0.0)).let { m -> m.edged { f -> if (tip in m.faceVertices(f)) ColorRGBa.RED else ColorRGBa.WHITE } }
            )
        }

        extend(Orbital()) {
            eye = Vector3(0.8, 1.6, 3.8)
            fov = 35.0
            near = 0.02
        }
        extend {
            drawer.clear(HALF_EDGE_GREY)
            for (m in meshes.at(this@program)) m.draw(drawer)
            drawer.caption(font, counts)
        }
        ended.listen { meshes.close() }
    }
}
