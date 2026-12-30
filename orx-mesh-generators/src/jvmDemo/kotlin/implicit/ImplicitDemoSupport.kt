package implicit

import org.openrndr.Program
import org.openrndr.color.ColorRGBa
import org.openrndr.draw.DepthTestPass
import org.openrndr.draw.DrawPrimitive
import org.openrndr.draw.Drawer
import org.openrndr.draw.FontImageMap
import org.openrndr.draw.VertexBuffer
import org.openrndr.draw.isolated
import org.openrndr.draw.shadeStyle
import org.openrndr.draw.vertexBuffer
import org.openrndr.draw.vertexFormat
import org.openrndr.extra.mesh.IMeshData
import org.openrndr.extra.mesh.toVertexBuffer
import org.openrndr.math.Vector3
import kotlin.math.roundToInt

/*
 * What the implicit surface tutorial shares: a mesh drawn lit, with its edges if wanted, a caption, and how far the
 * mouse is across the window
 */

/** the dark blue grey the tutorial is drawn before */
val IMPLICIT_BACKGROUND: ColorRGBa = ColorRGBa.fromHex("#20242a")

/** faces lit by a light from the top left and a weaker one from behind, their backs, seen through a cut, darker; cut away beyond z of "cut" */
val implicitLit = shadeStyle {
    fragmentTransform = """
        if (v_worldPosition.z > p_cut) discard;
        vec3 n = normalize(va_normal) * (gl_FrontFacing ? 1.0 : -1.0);
        float light = 0.2 + 0.7 * max(dot(n, normalize(vec3(-0.4, 0.7, 0.6))), 0.0) + 0.25 * max(dot(n, normalize(vec3(0.5, -0.3, -0.8))), 0.0);
        x_fill.rgb = (gl_FrontFacing ? p_color.rgb : vec3(0.35, 0.12, 0.1)) * light;
    """.trimIndent()
    parameter("color", ColorRGBa.fromHex("#e8dcc8"))
    parameter("cut", 1e9)
}

/** [mesh] to draw: its triangles and, as lines lifted a little off them, their edges */
class DrawnMesh(mesh: IMeshData) {
    val triangles: Int = mesh.polygons.size
    val vertices: Int = mesh.vertexData.positions.size
    private val faces: VertexBuffer = mesh.toVertexBuffer()
    private val edges: VertexBuffer = mesh.triangulate().let { t ->
        val p = t.vertexData.positions
        vertexBuffer(vertexFormat { position(3) }, t.polygons.size * 6).also { buffer ->
            buffer.put {
                for (polygon in t.polygons) {
                    val (a, b, c) = polygon.positions.map { p[it] }
                    val lift = (b - a).cross(c - a).let { if (it.length > 1e-20) it.normalized * 0.002 else Vector3.ZERO }
                    for ((u, v) in listOf(a to b, b to c, c to a)) { write(u + lift); write(v + lift) }
                }
            }
        }
    }

    /** the mesh at [at], in [color], with its edges when [edged], cut away beyond [cut] along z */
    fun draw(drawer: Drawer, at: Vector3 = Vector3.ZERO, edged: Boolean = false, color: ColorRGBa = ColorRGBa.fromHex("#e8dcc8"), cut: Double = 1e9) = drawer.isolated {
        translate(at)
        implicitLit.parameter("color", color)
        implicitLit.parameter("cut", cut)
        shadeStyle = implicitLit
        vertexBuffer(faces, DrawPrimitive.TRIANGLES)
        if (edged) {
            shadeStyle = null
            fill = ColorRGBa.BLACK.opacify(0.6)
            drawStyle.depthTestPass = DepthTestPass.LESS_OR_EQUAL
            vertexBuffer(edges, DrawPrimitive.LINES)
        }
    }

    fun destroy() {
        faces.destroy()
        edges.destroy()
    }
}

/** [lines] of text at the top left of the window */
fun Drawer.caption(font: FontImageMap, lines: List<String>) = isolated {
    defaults()
    fontMap = font
    fill = ColorRGBa.WHITE
    for ((i, line) in lines.withIndex()) text(line, 16.0, 28.0 + 20.0 * i)
}

/** how far the mouse is across the window, from 0 at the left to 1 at the right, in [steps] steps */
fun Program.mouseAmount(steps: Int = 40) = ((mouse.position.x / width).coerceIn(0.0, 1.0) * steps).roundToInt() / steps.toDouble()

/** what [make] makes anew for each step of the mouse across the window, see [mouseAmount]; [done] is given what was made before */
class MouseMade<T>(private val steps: Int = 40, private val done: (T) -> Unit = {}, private val make: (amount: Double) -> T) {
    private var last: Double? = null
    private var made: T? = null

    /** what is made for where the mouse of [program] is now */
    fun at(program: Program): T {
        val amount = program.mouseAmount(steps)
        if (amount != last) {
            last = amount
            made?.let(done)
            made = make(amount)
        }
        return made!!
    }
}
