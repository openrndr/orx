import org.openrndr.WindowMultisample
import org.openrndr.application
import org.openrndr.color.ColorRGBa
import org.openrndr.draw.DrawPrimitive
import org.openrndr.draw.VertexElementType
import org.openrndr.draw.isolated
import org.openrndr.draw.loadFont
import org.openrndr.draw.shadeStyle
import org.openrndr.draw.vertexBuffer
import org.openrndr.draw.vertexFormat
import org.openrndr.extra.camera.Orbital
import org.openrndr.extra.mesh.Point
import org.openrndr.extra.mesh.noise.uniformPoints
import org.openrndr.extra.meshgenerators.cylinderMesh
import org.openrndr.extra.meshgenerators.normals.estimateNormals
import org.openrndr.extra.meshgenerators.tangents.estimateTangents
import org.openrndr.math.Vector3
import kotlin.random.Random

/**
 * Mesh noise tutorial 2: what a point has of the mesh.
 *
 * [uniformPoints] gives a [Point] for each place, with what the mesh has at its corners mixed as much as the place is
 * of each: its texture coordinate, color, normal, tangent and bitangent, or null for what the mesh has not. Mixed,
 * those vectors are not of length 1.
 *
 * With a normal, a tangent and a bitangent, [Point.pose] gives the transform that stands a thing on the surface, its z
 * axis along the normal. The model has normals in its file; [estimateNormals] makes them anew, smooth, and
 * [estimateTangents] makes tangents and bitangents from the texture coordinates. Each spike here is a cylinder posed so,
 * colored by the texture coordinate of its point, red across and green up the picture laid over the head; the mouse
 * makes them longer.
 *
 * Drag to orbit, scroll to zoom.
 */
fun main() = application {
    configure {
        width = 720
        height = 720
        multisample = WindowMultisample.SampleCount(4)
    }
    program {
        val font = loadFont("demo-data/fonts/IBMPlexMono-Regular.ttf", 14.0)
        val mesh = loadSuzanne().triangulate().estimateNormals().estimateTangents()
        val surface = Surface(mesh)
        val points = mesh.uniformPoints(6000, Random(0))
        val poses = points.map { it.pose() }

        // a cylinder from z = -0.5 to z = 0.5, moved to start at 0 and made as long as wanted by the shader, one for each pose
        val spike = cylinderMesh(sides = 6, segments = 1, radius = 0.006, length = 1.0, center = true)
        val instances = vertexBuffer(vertexFormat {
            attribute("tangent", VertexElementType.VECTOR3_FLOAT32)
            attribute("bitangent", VertexElementType.VECTOR3_FLOAT32)
            attribute("normal", VertexElementType.VECTOR3_FLOAT32)
            attribute("offset", VertexElementType.VECTOR3_FLOAT32)
            attribute("color", VertexElementType.VECTOR4_FLOAT32)
        }, poses.size)
        instances.put {
            for ((point, pose) in points.zip(poses)) {
                write(Vector3(pose.c0r0, pose.c0r1, pose.c0r2))
                write(Vector3(pose.c1r0, pose.c1r1, pose.c1r2))
                write(Vector3(pose.c2r0, pose.c2r1, pose.c2r2))
                write(point.position)
                val t = point.textureCoord!!
                write(ColorRGBa(t.x, t.y, 0.3))
            }
        }
        val posed = shadeStyle {
            vertexTransform = """
                mat3 frame = mat3(i_tangent, i_bitangent, i_normal);
                x_position = i_offset + frame * vec3(x_position.xy, (x_position.z + 0.5) * p_length);
                x_normal = frame * x_normal;
            """.trimIndent()
            fragmentTransform = "x_fill = vec4(vi_color.rgb * (0.35 + 0.65 * abs(v_viewNormal.z)), 1.0);"
            parameter("length", 0.1)
        }

        extend(Orbital()) {
            eye = Vector3(0.0, 0.3, 3.2)
            fov = 50.0
        }
        extend {
            drawer.clear(MESH_NOISE_GREY)
            val length = 0.02 + 0.2 * mouseAmount()
            surface.draw(drawer)
            drawer.isolated {
                posed.parameter("length", length)
                shadeStyle = posed
                vertexBufferInstances(listOf(spike), listOf(instances), DrawPrimitive.TRIANGLES, poses.size)
            }
            val p = points.first()
            drawer.caption(font, listOf(
                "uniformPoints(${points.size}, Random(0)), each by pose(), ${"%.2f".format(length)} long",
                "the first: texture coordinate ${"%.2f, %.2f".format(p.textureCoord!!.x, p.textureCoord!!.y)}, normal ${"%.3f".format(p.normal!!.length)} long"
            ))
        }
    }
}
