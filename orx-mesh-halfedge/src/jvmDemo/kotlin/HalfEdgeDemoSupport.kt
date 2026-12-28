import org.openrndr.Program
import org.openrndr.color.ColorRGBa
import org.openrndr.draw.DepthTestPass
import org.openrndr.draw.DrawPrimitive
import org.openrndr.draw.Drawer
import org.openrndr.draw.FontImageMap
import org.openrndr.draw.LineWidthMode
import org.openrndr.draw.VertexBuffer
import org.openrndr.draw.isolated
import org.openrndr.draw.shadeStyle
import org.openrndr.draw.vertexBuffer
import org.openrndr.draw.vertexFormat
import org.openrndr.extra.mesh.halfedge.Elements
import org.openrndr.extra.mesh.halfedge.HalfEdgeMesh
import org.openrndr.extra.mesh.halfedge.faceContours
import org.openrndr.extra.mesh.halfedge.flipEdge
import org.openrndr.extra.mesh.halfedge.ofFlat
import org.openrndr.extra.mesh.halfedge.poke
import org.openrndr.extra.mesh.halfedge.rimContours
import org.openrndr.extra.mesh.halfedge.toMeshData
import org.openrndr.extra.mesh.toVertexBuffer
import org.openrndr.math.Vector2
import org.openrndr.math.Vector3
import kotlin.math.roundToInt
import kotlin.math.sqrt

/*
 * What the half-edge demos share: a mesh drawn as faces of a color each with its edges in black, the shapes they start
 * from, and how far the mouse is across the window; and for the flat ones the same in two dimensions
 */

/** the grey the sketches of HE_Mesh are drawn before */
val HALF_EDGE_GREY = ColorRGBa(120 / 255.0, 120 / 255.0, 120 / 255.0)

/** the pink and the yellow the tutorial marks faces with, next to red and white */
val HALF_EDGE_PINK = ColorRGBa(250 / 255.0, 120 / 255.0, 120 / 255.0)
val HALF_EDGE_YELLOW = ColorRGBa(1.0, 0.85, 0.3)

/** the faces of a mesh lit by two lights, a white one and a weaker one from the other side, each in its "tint" and in the colors of its vertices */
private val lit = shadeStyle {
    fragmentTransform = """
        vec3 n = normalize(va_normal) * (gl_FrontFacing ? 1.0 : -1.0);
        float light = 0.25 + 0.75 * max(dot(n, normalize(vec3(-1.0, 1.0, 1.0))), 0.0) + 0.3 * max(dot(n, normalize(vec3(1.0, -1.0, -1.0))), 0.0);
        x_fill.rgb = va_tint * va_color.rgb * light;
    """.trimIndent()
}

/** a mesh to draw, its faces as triangles and its edges as lines; to be closed */
class EdgedMesh(val faces: VertexBuffer, val edges: VertexBuffer?) {
    fun draw(drawer: Drawer, edgesShown: Boolean = true) = drawer.isolated {
        shadeStyle = lit
        vertexBuffer(faces, DrawPrimitive.TRIANGLES)
        if (edgesShown && edges != null) {
            shadeStyle = null
            fill = ColorRGBa.BLACK
            drawStyle.depthTestPass = DepthTestPass.LESS_OR_EQUAL
            vertexBuffer(edges, DrawPrimitive.LINES)
        }
    }

    fun close() {
        faces.destroy()
        edges?.destroy()
    }
}

/**
 * this to draw: each face in the color [tint] gives it, by a layer for faces "tint", the normals of its faces creased at
 * [crease] degrees, and with [edged] its edges, lifted off the faces a little along the normals of their vertices
 */
fun HalfEdgeMesh.edged(crease: Double = 30.0, edged: Boolean = true, tint: (Int) -> ColorRGBa = { ColorRGBa.WHITE }): EdgedMesh {
    val layer = layer("tint", Elements.FACES, 3)
    for (f in faceList) tint(f).let { c -> layer[f, 0] = c.r; layer[f, 1] = c.g; layer[f, 2] = c.b }
    val faces = toMeshData(crease = crease).toVertexBuffer()
    val edges = if (!edged) null else edgeList.let { list ->
        vertexBuffer(vertexFormat { position(3) }, 2 * list.size).also { buffer ->
            buffer.put {
                for (h in list) for (v in listOf(origin[h], target(h))) write(position(v) + vertexNormal(v).normalized * 0.0015)
            }
        }
    }
    return EdgedMesh(faces, edges)
}

/** how far the mouse is from the left of the window to the right, 0 to 1, in [steps] steps, so that what follows it is not made anew for every point it moves */
fun Program.mouseAmount(steps: Int = 40) = ((mouse.position.x / width).coerceIn(0.0, 1.0) * steps).roundToInt() / steps.toDouble()

/** meshes to draw that [make] makes anew for each step of the mouse across the window, see [mouseAmount]; those made before are closed */
class MouseMeshes(private val steps: Int = 40, private val make: (amount: Double) -> List<EdgedMesh>) {
    private var last: Double? = null
    private var made = emptyList<EdgedMesh>()

    /** the meshes for where the mouse of [program] is now */
    fun at(program: Program): List<EdgedMesh> {
        val amount = program.mouseAmount(steps)
        if (amount != last) {
            last = amount
            close()
            made = make(amount)
        }
        return made
    }

    fun close() = made.forEach { it.close() }
}

/** the edges [edges] of this, as the two ends of each for [Drawer.lineSegments], lifted off the faces by [lift] */
fun HalfEdgeMesh.edgeLines(edges: Collection<Int>, lift: Double = 0.003): List<Vector3> =
    edges.flatMap { h -> listOf(origin[h], target(h)).map { v -> position(v) + vertexNormal(v).normalized * lift } }

/**
 * the half-edge [h] as an arrow in its face, for [Drawer.lineSegments]: along its edge, a little in from it towards the
 * middle of the face and short of its ends, pointing the way it goes round the face
 */
fun HalfEdgeMesh.halfEdgeArrow(h: Int): List<Vector3> {
    val f = face[h]
    val middle = faceMiddle(f)
    val up = faceNormal(f).normalized * 0.004
    val a = position(origin[h]).let { it + (middle - it) * 0.2 }
    val b = position(target(h)).let { it + (middle - it) * 0.2 }
    val from = a + (b - a) * 0.15 + up
    val to = a + (b - a) * 0.85 + up
    val back = (from - to) * 0.2
    val side = faceNormal(f).normalized.cross(b - a) * 0.1
    return listOf(from, to, to, to + back + side, to, to + back - side)
}

/** [segments], every two points one, drawn [weight] pixels wide in [color] whatever their distance */
fun Drawer.screenLines(segments: List<Vector3>, color: ColorRGBa = ColorRGBa.BLACK, weight: Double = 3.0) = isolated {
    drawStyle.lineWidthMode = LineWidthMode.SCREEN
    stroke = color
    strokeWeight = weight
    lineSegments(segments)
}

/** [lines] of text at the top left of the window, over what is drawn in 3D */
fun Drawer.caption(font: FontImageMap, lines: List<String>) = isolated {
    defaults()
    fontMap = font
    fill = ColorRGBa.WHITE
    for ((i, line) in lines.withIndex()) text(line, 16.0, 28.0 + 20.0 * i)
}

/** a copy of this, moved [by] */
fun HalfEdgeMesh.movedBy(by: Vector3): HalfEdgeMesh = copy().also { m -> for (v in m.vertexList) m.position(v, m.position(v) + by) }

/** the icosahedron, its twelve vertices the corners of three golden rectangles across each other, a little under two from the middle */
fun icosahedron(): HalfEdgeMesh {
    val g = (1.0 + sqrt(5.0)) / 2.0
    val corners = listOf(
        Vector3(-1.0, g, 0.0), Vector3(1.0, g, 0.0), Vector3(-1.0, -g, 0.0), Vector3(1.0, -g, 0.0), Vector3(0.0, -1.0, g), Vector3(0.0, 1.0, g),
        Vector3(0.0, -1.0, -g), Vector3(0.0, 1.0, -g), Vector3(g, 0.0, -1.0), Vector3(g, 0.0, 1.0), Vector3(-g, 0.0, -1.0), Vector3(-g, 0.0, 1.0)
    )
    val triangles = listOf(
        intArrayOf(0, 11, 5), intArrayOf(0, 5, 1), intArrayOf(0, 1, 7), intArrayOf(0, 7, 10), intArrayOf(0, 10, 11), intArrayOf(1, 5, 9), intArrayOf(5, 11, 4),
        intArrayOf(11, 10, 2), intArrayOf(10, 7, 6), intArrayOf(7, 1, 8), intArrayOf(3, 9, 4), intArrayOf(3, 4, 2), intArrayOf(3, 2, 6), intArrayOf(3, 6, 8),
        intArrayOf(3, 8, 9), intArrayOf(4, 9, 5), intArrayOf(2, 4, 11), intArrayOf(6, 2, 10), intArrayOf(8, 6, 7), intArrayOf(9, 8, 1)
    ).map { t -> if ((corners[t[1]] - corners[t[0]]).cross(corners[t[2]] - corners[t[0]]).dot(corners[t[0]]) > 0.0) t else t.reversedArray() }
    return HalfEdgeMesh.of(corners, triangles)
}

/**
 * a geodesic sphere of [radius], the icosahedron with each of its triangles made twelve, 240 in all: each triangle
 * made four across the middles of its edges, and then every triangle made three about its middle and every edge there
 * was before that flipped, the vertices put on the sphere after each
 */
fun geodesicSphere(radius: Double): HalfEdgeMesh {
    val mesh = icosahedron()
    fun onSphere() { for (v in mesh.vertexList) mesh.position(v, mesh.position(v).normalized * radius) }
    // four of each: a vertex on every edge, and each corner cut off
    val old = mesh.vertices
    val faces = mesh.faceList
    for (h in mesh.edgeList) mesh.splitEdge(h)
    for (f in faces) for (h in mesh.faceEdges(f).filter { mesh.origin[it] >= old }) mesh.splitFace(h, mesh.next[mesh.next[h]])
    onSphere()
    // three of each, and the edges between them turned
    val edges = mesh.edgeList
    for (f in mesh.faceList) mesh.poke(f)
    for (h in edges) mesh.flipEdge(h)
    onSphere()
    return mesh
}

/** a cube of [size] with [n] by [n] square faces a side, joined along its edges */
fun gridCube(size: Double, n: Int): HalfEdgeMesh {
    val index = HashMap<List<Int>, Int>()
    val positions = ArrayList<Vector3>()
    val quads = ArrayList<IntArray>()
    // each side by the way it faces and the two ways across it, the first turned to the second about the way it faces
    val sides = listOf(
        Vector3.UNIT_Z to (Vector3.UNIT_X to Vector3.UNIT_Y), -Vector3.UNIT_Z to (-Vector3.UNIT_X to Vector3.UNIT_Y), Vector3.UNIT_X to (-Vector3.UNIT_Z to Vector3.UNIT_Y),
        -Vector3.UNIT_X to (Vector3.UNIT_Z to Vector3.UNIT_Y), Vector3.UNIT_Y to (Vector3.UNIT_X to -Vector3.UNIT_Z), -Vector3.UNIT_Y to (Vector3.UNIT_X to Vector3.UNIT_Z)
    )
    for ((out, across) in sides) {
        // a vertex by where it is on the lattice of the cube, twice n across
        fun vertex(i: Int, j: Int): Int {
            val at = out * n.toDouble() + across.first * (2.0 * i - n) + across.second * (2.0 * j - n)
            return index.getOrPut(listOf(at.x.toInt(), at.y.toInt(), at.z.toInt())) { positions.size.also { positions += at * (size / (2.0 * n)) } }
        }
        for (j in 0 until n) for (i in 0 until n) quads += intArrayOf(vertex(i, j), vertex(i + 1, j), vertex(i + 1, j + 1), vertex(i, j + 1))
    }
    return HalfEdgeMesh.of(positions, quads)
}

/** what [make] makes anew for each step of the mouse across the window, see [mouseAmount] */
class MouseMade<T>(private val steps: Int = 40, private val make: (amount: Double) -> T) {
    private var last: Double? = null
    /** what was made last */
    var made: T? = null
        private set

    /** what is made for where the mouse of [program] is now; [done] is given what was made before */
    fun at(program: Program, done: (T) -> Unit = {}): T {
        val amount = program.mouseAmount(steps)
        if (amount != last) {
            last = amount
            made?.let(done)
            made = make(amount)
        }
        return made!!
    }
}

/** a flat square of [size] about the origin, of [n] by [n] square faces */
fun flatGrid(size: Double, n: Int): HalfEdgeMesh {
    val points = (0..n).flatMap { j -> (0..n).map { i -> Vector2(i * size / n - size / 2, j * size / n - size / 2) } }
    val quads = (0 until n).flatMap { j -> (0 until n).map { i -> j * (n + 1) + i }.map { k -> intArrayOf(k, k + 1, k + n + 2, k + n + 1) } }
    return HalfEdgeMesh.ofFlat(points, quads)
}

/** the faces of a flat mesh, each filled in its [tint], their edges in black, [weight] wide, and its rims twice as wide */
fun Drawer.flatMesh(mesh: HalfEdgeMesh, weight: Double = 1.0, tint: (Int) -> ColorRGBa = { ColorRGBa.WHITE }) = isolated {
    stroke = ColorRGBa.BLACK
    strokeWeight = weight
    for ((color, faces) in mesh.faceList.groupBy(tint)) {
        fill = color
        contours(mesh.faceContours(faces))
    }
    fill = null
    strokeWeight = 2.0 * weight
    contours(mesh.rimContours())
}

/** [lines] of text at [at], in white */
fun Drawer.label(font: FontImageMap, at: Vector2, lines: List<String>) = isolated {
    fontMap = font
    fill = ColorRGBa.WHITE
    stroke = null
    for ((i, line) in lines.withIndex()) text(line, at.x, at.y + 18.0 * i)
}
