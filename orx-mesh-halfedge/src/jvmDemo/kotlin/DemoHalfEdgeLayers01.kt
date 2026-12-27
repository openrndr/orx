import org.openrndr.application
import org.openrndr.color.ColorRGBa
import org.openrndr.draw.DrawPrimitive
import org.openrndr.draw.shadeStyle
import org.openrndr.extra.camera.Orbital
import org.openrndr.extra.mesh.halfedge.Elements
import org.openrndr.extra.mesh.halfedge.extrude
import org.openrndr.extra.mesh.halfedge.inset
import org.openrndr.extra.mesh.halfedge.subdivide
import org.openrndr.extra.mesh.halfedge.toHalfEdgeMesh
import org.openrndr.extra.mesh.halfedge.toMeshData
import org.openrndr.extra.mesh.toVertexBuffer
import org.openrndr.extra.meshgenerators.box
import org.openrndr.extra.meshgenerators.buildIndexedMesh
import org.openrndr.math.Vector3
import kotlin.random.Random

/**
 * Layers of a [org.openrndr.extra.mesh.halfedge.HalfEdgeMesh] in a shader: each side of a cube gets a color in a
 * layer for faces, "tint", which the faces inset, pushed in and subdivided from it keep, and each vertex its height
 * in a layer for vertices, "height". [toMeshData] makes them named attributes of the mesh of orx-mesh, and
 * [toVertexBuffer] attributes of the vertex buffer, which the shade style reads as `va_tint` and `va_height`.
 *
 * Drag to orbit the camera.
 */
fun main() = application {
    configure {
        width = 960
        height = 540
    }
    program {
        val mesh = buildIndexedMesh { box(1.6, 1.6, 1.6) }.toHalfEdgeMesh().apply {
            val random = Random(3)
            val tint = layer("tint", Elements.FACES, 3)
            for (f in faceList) for (k in 0 until 3) tint[f, k] = 0.3 + 0.7 * random.nextDouble()
            val sides = faceList
            inset(sides, 0.3)
            for (f in sides) extrude(listOf(f), -0.25)
            repeat(2) { subdivide() }
            val height = layer("height")
            for (v in vertexList) height[v] = position(v).y
        }
        val buffer = mesh.toMeshData(crease = 35.0).toVertexBuffer()

        extend(Orbital()) {
            eye = Vector3(1.0, 1.1, 1.9)
        }
        extend {
            drawer.clear(ColorRGBa.GRAY.shade(0.2))
            drawer.shadeStyle = shadeStyle {
                fragmentTransform = """
                    float bands = step(0.5, fract(va_height * 6.0));
                    x_fill.rgb = va_tint * (0.55 + 0.45 * bands) * (v_viewNormal.z * 0.6 + 0.4);
                """.trimIndent()
            }
            drawer.vertexBuffer(buffer, DrawPrimitive.TRIANGLES)
        }
    }
}
