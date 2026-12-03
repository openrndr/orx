import org.openrndr.application
import org.openrndr.color.ColorRGBa
import org.openrndr.draw.DrawPrimitive
import org.openrndr.draw.shadeStyle
import org.openrndr.extra.camera.Orbital
import org.openrndr.extra.mesh.csg.solidOf
import org.openrndr.extra.mesh.toVertexBuffer
import org.openrndr.extra.mesh.transform
import org.openrndr.extra.meshgenerators.box
import org.openrndr.extra.meshgenerators.buildMeshData
import org.openrndr.extra.meshgenerators.cylinder
import org.openrndr.extra.meshgenerators.sphere
import org.openrndr.math.Vector3
import org.openrndr.math.transforms.buildTransform

/**
 * Constructive solid geometry with [org.openrndr.extra.mesh.csg.Solid]: a box and a ball intersected, less three
 * cylinders along the axes. The meshes are made with orx-mesh-generators' [buildMeshData] and the result is drawn
 * with its normals as colors.
 *
 * Drag to orbit the camera.
 */
fun main() = application {
    configure {
        width = 720
        height = 720
    }
    program {
        val box = solidOf(buildMeshData { box(2.0, 2.0, 2.0) })
        val ball = solidOf(buildMeshData { sphere(48, 24, 1.35) })
        val shaft = buildMeshData { cylinder(32, 1, 0.55, 3.0, center = true) }
        val shafts = listOf(
            buildTransform { },
            buildTransform { rotate(Vector3.UNIT_X, 90.0) },
            buildTransform { rotate(Vector3.UNIT_Y, 90.0) }
        ).map { solidOf(shaft.transform(it)) }

        val solid = shafts.fold(box.intersect(ball)) { s, cut -> s - cut }
        val buffer = solid.toMeshData().toVertexBuffer()

        extend(Orbital()) {
            eye = Vector3(1.8, 1.5, 2.6)
        }
        extend {
            drawer.clear(ColorRGBa.GRAY.shade(0.2))
            drawer.shadeStyle = shadeStyle {
                fragmentTransform = "x_fill.rgb = (normalize(va_normal) * 0.5 + 0.5) * (v_viewNormal.z * 0.6 + 0.4);"
            }
            drawer.vertexBuffer(buffer, DrawPrimitive.TRIANGLES)
        }
    }
}
