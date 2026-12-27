import org.openrndr.application
import org.openrndr.color.ColorRGBa
import org.openrndr.draw.DrawPrimitive
import org.openrndr.draw.shadeStyle
import org.openrndr.extra.camera.Orbital
import org.openrndr.extra.mesh.halfedge.bevelEdges
import org.openrndr.extra.mesh.halfedge.extrude
import org.openrndr.extra.mesh.halfedge.inset
import org.openrndr.extra.mesh.halfedge.subdivide
import org.openrndr.extra.mesh.halfedge.toHalfEdgeMesh
import org.openrndr.extra.mesh.halfedge.toMeshData
import org.openrndr.extra.mesh.toVertexBuffer
import org.openrndr.extra.mesh.transform
import org.openrndr.extra.meshgenerators.box
import org.openrndr.extra.meshgenerators.buildIndexedMesh
import org.openrndr.math.Vector3
import org.openrndr.math.transforms.buildTransform

/**
 * Modelling with [org.openrndr.extra.mesh.halfedge.HalfEdgeMesh]: a cube with each of its faces inset and pushed
 * in, top left; the same with its edges bevelled, top right; and that subdivided twice, below them. Each is made a
 * mesh of orx-mesh with creased normals and drawn with its normals as colors.
 *
 * Drag to orbit the camera.
 */
fun main() = application {
    configure {
        width = 720
        height = 720
    }
    program {
        val pocketed = buildIndexedMesh { box(1.6, 1.6, 1.6) }.toHalfEdgeMesh().apply {
            val sides = faceList
            inset(sides, 0.3)
            for (f in sides) extrude(listOf(f), -0.25)
        }
        val bevelled = pocketed.copy().apply { bevelEdges(0.06, segments = 2) }
        val smooth = pocketed.copy().apply { repeat(2) { subdivide() } }

        val buffers = listOf(pocketed to Vector3(-1.1, 1.1, 0.0), bevelled to Vector3(1.1, 1.1, 0.0), smooth to Vector3(0.0, -1.1, 0.0)).map { (mesh, at) ->
            mesh.toMeshData(crease = 35.0).transform(buildTransform { translate(at) }).toVertexBuffer()
        }

        extend(Orbital()) {
            eye = Vector3(0.8, 1.3, 3.2)
        }
        extend {
            drawer.clear(ColorRGBa.GRAY.shade(0.2))
            drawer.shadeStyle = shadeStyle {
                fragmentTransform = "x_fill.rgb = (normalize(va_normal) * 0.5 + 0.5) * (v_viewNormal.z * 0.6 + 0.4);"
            }
            for (b in buffers) drawer.vertexBuffer(b, DrawPrimitive.TRIANGLES)
        }
    }
}
