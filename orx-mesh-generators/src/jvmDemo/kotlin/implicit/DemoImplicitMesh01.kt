package implicit

import org.openrndr.application
import org.openrndr.color.ColorRGBa
import org.openrndr.draw.DrawPrimitive
import org.openrndr.draw.shadeStyle
import org.openrndr.extra.camera.Orbital
import org.openrndr.extra.mesh.toVertexBuffer
import org.openrndr.extra.meshgenerators.implicit.Sdf
import org.openrndr.extra.meshgenerators.implicit.implicitMesh
import org.openrndr.math.Vector3

/**
 * A figure of signed distances flowing into each other, a body, a head, arms and a ring, meshed by surface nets with
 * [implicitMesh]: smooth, its normals those of the gradient of the field.
 */
fun main() = application {
    configure {
        width = 720
        height = 720
    }
    program {
        val mesh = implicitMesh(Vector3(-1.2, -1.0, -0.8), Vector3(1.2, 1.4, 0.8), 0.02) { p ->
            val body = Sdf.ellipsoid(p, Vector3(0.45, 0.6, 0.35))
            val head = Sdf.sphere(p - Vector3(0.0, 0.85, 0.0), 0.3)
            val arms = minOf(
                Sdf.cone(p, Vector3(0.3, 0.3, 0.0), Vector3(0.95, 0.75, 0.2), 0.14, 0.07),
                Sdf.cone(p, Vector3(-0.3, 0.3, 0.0), Vector3(-0.95, -0.1, 0.25), 0.14, 0.07)
            )
            val ring = Sdf.torus(p - Vector3(0.0, -0.55, 0.0), 0.55, 0.08)
            Sdf.union(Sdf.union(Sdf.union(body, head, 0.15), arms, 0.12), ring, 0.1)
        }
        val vertexBuffer = mesh.toVertexBuffer()

        extend(Orbital()) {
            eye = Vector3(0.6, 0.6, 3.2)
            lookAt = Vector3(0.0, 0.2, 0.0)
        }
        extend {
            drawer.clear(ColorRGBa.fromHex("#20242a"))
            drawer.shadeStyle = shadeStyle {
                fragmentTransform = "x_fill.rgb = v_viewNormal * 0.5 + 0.5;"
            }
            drawer.vertexBuffer(vertexBuffer, DrawPrimitive.TRIANGLES)
        }
    }
}
