import org.openrndr.application
import org.openrndr.color.ColorRGBa
import org.openrndr.draw.DrawPrimitive
import org.openrndr.draw.isolated
import org.openrndr.draw.shadeStyle
import org.openrndr.extra.bvh.Ray3D
import org.openrndr.extra.bvh.bvh
import org.openrndr.extra.camera.Orbital
import org.openrndr.extra.mesh.toVertexBuffer
import org.openrndr.extra.meshgenerators.sphereMesh
import org.openrndr.extra.objloader.loadOBJMeshData
import org.openrndr.math.Vector3
import org.openrndr.math.Vector4
import java.io.File

/**
 * Picks a mesh with the mouse: a ray from the camera through the mouse is cast on a [org.openrndr.extra.bvh.MeshBVH]
 * of the mesh, and the hit point is drawn with the normal of the mesh there.
 *
 * Drag to orbit the camera.
 */
fun main() = application {
    configure {
        width = 720
        height = 720
    }
    program {
        val mesh = loadOBJMeshData(File("demo-data/obj-models/suzanne/Suzanne.obj")).toMeshData()
        val meshBuffer = mesh.toVertexBuffer()
        val bvh = mesh.bvh()
        val marker = sphereMesh(radius = 0.03)

        extend(Orbital()) {
            eye = Vector3(0.5, 0.4, 2.5)
        }
        extend {
            // the ray from the camera through the mouse, from the near plane to the far plane
            val inverse = (drawer.projection * drawer.view).inversed
            val x = 2.0 * mouse.position.x / width - 1.0
            val y = 1.0 - 2.0 * mouse.position.y / height
            fun unproject(z: Double) = (inverse * Vector4(x, y, z, 1.0)).let { it.xyz / it.w }
            val near = unproject(-1.0)
            val hit = bvh.intersect(Ray3D(near, unproject(1.0) - near))

            drawer.isolated {
                drawer.shadeStyle = shadeStyle {
                    fragmentTransform = "x_fill.rgb = vec3(v_viewNormal.z * 0.45 + 0.1);"
                }
                drawer.vertexBuffer(meshBuffer, DrawPrimitive.TRIANGLES)
            }
            if (hit != null) {
                val normal = hit.normal ?: hit.faceNormal
                drawer.isolated {
                    drawer.translate(hit.position)
                    drawer.fill = ColorRGBa.PINK
                    drawer.vertexBuffer(marker, DrawPrimitive.TRIANGLES)
                }
                drawer.stroke = ColorRGBa.PINK
                drawer.strokeWeight = 2.0
                drawer.lineSegment(hit.position, hit.position + normal * 0.3)
            }
        }
    }
}
