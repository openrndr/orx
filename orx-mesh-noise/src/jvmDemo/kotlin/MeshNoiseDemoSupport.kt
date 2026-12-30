import org.openrndr.Program
import org.openrndr.color.ColorRGBa
import org.openrndr.draw.DrawPrimitive
import org.openrndr.draw.Drawer
import org.openrndr.draw.FontImageMap
import org.openrndr.draw.VertexBuffer
import org.openrndr.draw.VertexElementType
import org.openrndr.draw.isolated
import org.openrndr.draw.shadeStyle
import org.openrndr.draw.vertexBuffer
import org.openrndr.draw.vertexFormat
import org.openrndr.extra.mesh.IMeshData
import org.openrndr.extra.mesh.toVertexBuffer
import org.openrndr.extra.meshgenerators.sphereMesh
import org.openrndr.extra.objloader.loadOBJMeshData
import org.openrndr.math.Vector3
import java.io.File
import kotlin.math.roundToInt

/*
 * What the mesh noise tutorial shares: the model, drawn dark, points on it drawn as small spheres of a color each, a
 * caption, and how far the mouse is across the window
 */

/** the grey the tutorial is drawn before */
val MESH_NOISE_GREY = ColorRGBa.GRAY.shade(0.25)

/** the model the tutorial puts points on, its polygons as in the file, of four sides and three */
fun loadSuzanne(): IMeshData = loadOBJMeshData(File("demo-data/obj-models/suzanne/Suzanne.obj")).toMeshData()

/** [mesh] to draw dark, beneath the points */
class Surface(mesh: IMeshData) {
    private val buffer = mesh.toVertexBuffer()
    private val dark = shadeStyle {
        fragmentTransform = "x_fill = vec4(vec3(0.12) * (v_viewNormal.z * 0.5 + 0.5), 1.0);"
    }

    fun draw(drawer: Drawer, at: Vector3 = Vector3.ZERO) = drawer.isolated {
        translate(at)
        shadeStyle = dark
        vertexBuffer(buffer, DrawPrimitive.TRIANGLES)
    }
}

/** points drawn as spheres of [radius], all in one draw, as many as [most] at once */
class Dots(radius: Double, private val most: Int = 20000) {
    private val sphere = sphereMesh(radius = radius, sides = 8, segments = 6)
    private val instances: VertexBuffer = vertexBuffer(vertexFormat {
        attribute("offset", VertexElementType.VECTOR3_FLOAT32)
        attribute("color", VertexElementType.VECTOR4_FLOAT32)
    }, most)
    private val lit = shadeStyle {
        vertexTransform = "x_position += i_offset;"
        fragmentTransform = "x_fill = vec4(vi_color.rgb * (0.35 + 0.65 * max(v_viewNormal.z, 0.0)), 1.0);"
    }

    /** [points] moved by [at], each in the color [color] gives it by its number */
    fun draw(drawer: Drawer, points: List<Vector3>, at: Vector3 = Vector3.ZERO, color: (Int) -> ColorRGBa = { ColorRGBa.WHITE }) {
        val n = minOf(points.size, most)
        if (n == 0) return
        instances.put {
            for (i in 0 until n) {
                write(points[i] + at)
                write(color(i))
            }
        }
        drawer.isolated {
            shadeStyle = lit
            vertexBufferInstances(listOf(sphere), listOf(instances), DrawPrimitive.TRIANGLES, n)
        }
    }
}

/** a color for a direction, as the demos of orx have their normals */
fun normalColor(n: Vector3): ColorRGBa = n.normalized.let { ColorRGBa(it.x * 0.5 + 0.5, it.y * 0.5 + 0.5, it.z * 0.5 + 0.5) }

/** [lines] of text at the top left of the window */
fun Drawer.caption(font: FontImageMap, lines: List<String>) = isolated {
    defaults()
    fontMap = font
    fill = ColorRGBa.WHITE
    for ((i, line) in lines.withIndex()) text(line, 16.0, 28.0 + 20.0 * i)
}

/** how far the mouse is across the window, from 0 at the left to 1 at the right, in [steps] steps */
fun Program.mouseAmount(steps: Int = 40) = ((mouse.position.x / width).coerceIn(0.0, 1.0) * steps).roundToInt() / steps.toDouble()

/** what [make] makes anew for each step of the mouse across the window, see [mouseAmount] */
class MouseMade<T>(private val steps: Int = 40, private val make: (amount: Double) -> T) {
    private var last: Double? = null
    private var made: T? = null

    /** what is made for where the mouse of [program] is now */
    fun at(program: Program): T {
        val amount = program.mouseAmount(steps)
        if (amount != last) {
            last = amount
            made = make(amount)
        }
        return made!!
    }
}
