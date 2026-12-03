package org.openrndr.extra.meshgenerators

import org.openrndr.draw.*
import org.openrndr.math.Vector2
import org.openrndr.math.Vector3
import org.openrndr.shape.Shape
import org.openrndr.shape.triangulate

/**
 * Vertex writer function interface
 */
typealias VertexWriter = (position: Vector3, normal: Vector3, texCoord: Vector2) -> Unit

/** a corner of a polygon handed over whole, see [PolygonSink] */
internal class Corner(val position: Vector3, val normal: Vector3, val texCoord: Vector2)

/** takes polygons whole, see [PolygonWriters] */
internal interface PolygonSink {
    /** a convex polygon: its positions counterclockwise seen from where its normals point */
    fun polygon(positions: List<Vector3>, normals: List<Vector3>, texCoords: List<Vector2>)

    /**
     * [faces], each a list of loops of corners, its outline counterclockwise seen from where its normals point first,
     * then its holes; [write] writes their triangles to the writer
     */
    fun faces(faces: List<List<List<Corner>>>, write: () -> Unit)
}

/**
 * The [VertexWriter]s that take polygons whole, by identity, while a [TriangleMeshBuilder] hands one to a generator;
 * a writer not among them, like [bufferWriter], gets triangles. Kotlin/JS does not let a class implement a function
 * type, so a writer cannot say this of itself. The list is replaced rather than changed, so that it can be read while
 * another thread replaces it; a registration lost that way only costs the polygons, which are written as triangles.
 */
internal object PolygonWriters {
    private var active: List<Pair<VertexWriter, PolygonSink>> = emptyList()

    fun <T> with(writer: VertexWriter, sink: PolygonSink, block: () -> T): T {
        active = active + (writer to sink)
        try {
            return block()
        } finally {
            active = active.filter { it.first !== writer }
        }
    }

    fun of(writer: VertexWriter): PolygonSink? = active.firstOrNull { it.first === writer }?.second
}

/**
 * Writes faces with holes: [triangles] writes their triangles, and a writer that takes polygons whole is told the
 * [faces] they make up, see [PolygonSink.faces]; [faces] is only asked for then.
 */
internal fun VertexWriter.writeFaces(faces: () -> List<List<List<Corner>>>, triangles: () -> Unit) {
    val sink = PolygonWriters.of(this)
    if (sink != null) sink.faces(faces(), triangles) else triangles()
}

/**
 * The faces of closed [loops] in a plane: groups of the indices of the loops, an outline first, then the loops
 * directly inside it, its holes; a loop inside an odd number of others is a hole.
 */
internal fun loopFaces(loops: List<List<Vector2>>): List<List<Int>> {
    fun inside(p: Vector2, polygon: List<Vector2>): Boolean {
        var result = false
        var j = polygon.size - 1
        for (i in polygon.indices) {
            val a = polygon[i]
            val b = polygon[j]
            if ((a.y > p.y) != (b.y > p.y) && p.x < (b.x - a.x) * (p.y - a.y) / (b.y - a.y) + a.x) result = !result
            j = i
        }
        return result
    }
    val containing = loops.indices.map { i ->
        loops.indices.filter { j -> j != i && loops[i].isNotEmpty() && inside(loops[i][0], loops[j]) }
    }
    val outlines = loops.indices.filter { containing[it].size % 2 == 0 }
    return outlines.map { o ->
        listOf(o) + loops.indices.filter { h -> containing[h].size == containing[o].size + 1 && o in containing[h] }
    }
}

/** the loop counterclockwise seen from where [facing] points, reversed from its first corner if it is not */
internal fun List<Corner>.facing(facing: Vector3): List<Corner> {
    val n = indices.fold(Vector3.ZERO) { n, i ->
        val p = this[i].position
        val q = this[(i + 1) % size].position
        n + Vector3((p.y - q.y) * (p.z + q.z), (p.z - q.z) * (p.x + q.x), (p.x - q.x) * (p.y + q.y))
    }
    return if (n.dot(facing) < 0.0) listOf(first()) + drop(1).reversed() else this
}

/**
 * Writes the convex polygon of [positions], counterclockwise seen from where its [normals] point: whole to a writer
 * that takes polygons, else as a fan of triangles from its first vertex.
 */
internal fun VertexWriter.writePolygon(positions: List<Vector3>, normals: List<Vector3>, texCoords: List<Vector2>) {
    val sink = PolygonWriters.of(this)
    if (sink != null) {
        sink.polygon(positions, normals, texCoords)
    } else {
        for (k in 1 until positions.size - 1) {
            this(positions[0], normals[0], texCoords[0])
            this(positions[k], normals[k], texCoords[k])
            this(positions[k + 1], normals[k + 1], texCoords[k + 1])
        }
    }
}

/** writes the polygons of [mesh] to this writer, see [writePolygon] */
internal fun VertexWriter.writePolygons(mesh: org.openrndr.extra.mesh.IMeshData) {
    val d = mesh.vertexData
    for (polygon in mesh.polygons) {
        writePolygon(
            polygon.positions.map { d.positions[it] },
            polygon.normals.map { d.normals[it] },
            polygon.textureCoords.map { d.textureCoords[it] }
        )
    }
}

/**
 * create a [VertexWriter] that writes into a `java.nio.ByteBuffer` through [BufferWriter]
 */
fun bufferWriter(bw: BufferWriter): VertexWriter {
    return { p, n, t ->
        bw.write(p)
        bw.write(n)
        bw.write(t)
    }
}

/**
 * Creates a [VertexBuffer] that is suited for holding meshes.
 * Each vertex contains:
 * - `position` (vec3)
 * - `normal` (vec3)
 * - `textureCoordinate` (vec2)
 */
fun meshVertexBuffer(size: Int): VertexBuffer {
    return vertexBuffer(vertexFormat(BufferAlignment.STD430) {
        position(3)
        normal(3)
        textureCoordinate(2)
    }, size)
}

/**
 * Creates a [VertexBuffer] that is suited for holding meshes.
 * Each vertex contains:
 * - `position` (vec3)
 * - `normal` (vec3)
 * - `textureCoordinate` (vec2)
 * - `color` (vec4)
 */
fun meshVertexBufferWithColor(size: Int): VertexBuffer {
    return vertexBuffer(vertexFormat(BufferAlignment.STD430) {
        position(3)
        normal(3)
        textureCoordinate(2)
        color(4)
    }, size)
}


@Deprecated("binary compatibility only")
fun extrudeShape(
    shape: Shape,
    front: Double,
    back: Double,
    distanceTolerance: Double = 0.5,
    writer: VertexWriter
) {
    extrudeShape(
        shape,
        front,
        back,
        distanceTolerance = distanceTolerance,
        flipNormals = false,
        writer = writer
    )
}


/**
 * Extrudes a [Shape] from its triangulations
 *
 * @param baseTriangles triangle vertices for the caps
 * @param contours contour vertices for the sides
 * @param front the `z` position of the front
 * @param back the `z` position of the back
 * @param frontScale scale factor for the front cap
 * @param backScale scale factor for the back cap
 * @param frontCap add a front cap if true
 * @param backCap add a back cap if true
 * @param sides add the sides if true
 * @param flipNormals generates inside-out geometry if true
 * @param writer the vertex writer function
 */

fun extrudeShape(
    baseTriangles: List<Vector2>,
    contours: List<List<Vector2>>,
    front: Double,
    back: Double,
    frontScale: Double = 1.0,
    backScale: Double = 1.0,
    frontCap: Boolean = true,
    backCap: Boolean = true,
    sides: Boolean = true,
    flipNormals: Boolean = false,
    writer: VertexWriter
) {

    val depth = back - front
    val flip = if (flipNormals) 1.0 else -1.0

    run {
        val normal = Vector3(0.0, 0.0, depth).normalized * flip
        val negativeNormal = normal * -1.0

        // the faces of a cap, with their holes, for a writer that takes them whole: the loops of the contours, without
        // the point that closes them again
        val loops = contours.map { if (it.size > 1 && it.first().squaredDistanceTo(it.last()) < 1E-18) it.dropLast(1) else it }
            .filter { it.size >= 3 }
        fun faces(z: Double, scale: Double, facing: Vector3) = loopFaces(loops).map { face ->
            face.mapIndexed { k, l ->
                val loop = loops[l].map { Corner((it * scale).vector3(z = z), facing, Vector2.ZERO) }
                if (k == 0) loop.facing(facing) else loop
            }
        }

        if (frontCap) {
            writer.writeFaces({ faces(front, frontScale, normal) }) {
                baseTriangles.reversed().forEach {
                    writer(
                        (it * frontScale).vector3(z = front),
                        normal,
                        Vector2.ZERO
                    )
                }
            }
        }
        if (backCap) {
            writer.writeFaces({ faces(back, backScale, negativeNormal) }) {
                baseTriangles.forEach {
                    writer(
                        (it * backScale).vector3(z = back),
                        negativeNormal,
                        Vector2.ZERO
                    )
                }
            }
        }
    }

    if (sides) {
        contours.forEach {
            val points = it

            val normals = (points.indices).map { index ->
                val a = (index + 1).mod(points.size)
                val b = (index - 1).mod(points.size)
                (points[a] - points[b]).safeNormalized * -flip
            }
            val forward = Vector3(0.0, 0.0, depth)
            val base = Vector3(0.0, 0.0, front)

            var offset = 0.0
            (points zip normals).zipWithNext().forEach { (left, right) ->

                val width = right.first.distanceTo(left.first)

                val frontRight = (right.first * frontScale).xy0 + base
                val frontLeft = (left.first * frontScale).xy0 + base


                val backRight = (right.first * backScale).xy0 + base + forward
                val backLeft = (left.first * backScale).xy0 + base + forward

                val height = frontRight.distanceTo(backRight)


                // seen from outside, u to the right along the contour and v up from the front to the back
                val backRightUV = Vector2(offset + width, height)
                val backLeftUV = Vector2(offset, height)

                val frontLeftUV = Vector2(offset, 0.0)
                val frontRightUV = Vector2(offset + width, 0.0)


                val lnormal =
                    (frontLeft - backLeft).normalized.cross(left.second.xy0)
                val rnormal =
                    (frontRight - backRight).normalized.cross(right.second.xy0)

                writer.writePolygon(
                    listOf(frontLeft, frontRight, backRight, backLeft),
                    listOf(lnormal, rnormal, rnormal, lnormal),
                    listOf(frontLeftUV, frontRightUV, backRightUV, backLeftUV)
                )

                offset += width
            }
        }
    }
}


/**
 * Extrudes a [shape] by triangulating it and creating side- and cap geometry.
 * @param front the `z` position of the front
 * @param back the `z` position of the back
 * @param frontScale scale factor for the front cap
 * @param backScale scale factor for the back cap
 * @param frontCap add a front cap if true
 * @param backCap add a back cap if true
 * @param sides add the sides if true
 * @param distanceTolerance
 * @param flipNormals generates inside-out geometry if true
 * @param writer the vertex writer function
 */
fun extrudeShape(
    shape: Shape,
    front: Double,
    back: Double,
    frontScale: Double = 1.0,
    backScale: Double = 1.0,
    frontCap: Boolean = true,
    backCap: Boolean = true,
    sides: Boolean = true,
    distanceTolerance: Double = 0.5,
    flipNormals: Boolean = false,
    writer: VertexWriter
) {
    val baseTriangles = triangulate(shape, distanceTolerance)
    val points = shape.contours.map { it.adaptivePositions(distanceTolerance) }

    extrudeShape(
        baseTriangles = baseTriangles,
        contours = points,
        front = front,
        back = back,
        frontScale = frontScale,
        backScale = backScale,
        frontCap = frontCap,
        backCap = backCap,
        sides = sides,
        flipNormals = flipNormals,
        writer = writer
    )
}

/**
 * Extrudes all [shapes]. Uses [writer] to write the resulting
 * 3D meshes. The arguments are passed unmodified to [extrudeShape].
 */
fun extrudeShapes(
    shapes: List<Shape>,
    front: Double,
    back: Double,
    frontScale: Double = 1.0,
    backScale: Double = 1.0,
    frontCap: Boolean = true,
    backCap: Boolean = true,
    sides: Boolean = true,
    distanceTolerance: Double = 0.5,
    flipNormals: Boolean = false,
    writer: VertexWriter
) {
    shapes.forEach {
        extrudeShape(
            shape = it,
            front = front,
            back = back,
            frontScale = frontScale,
            backScale = backScale,
            frontCap = frontCap,
            backCap = backCap,
            sides = sides,
            distanceTolerance = distanceTolerance,
            flipNormals = flipNormals,
            writer = writer
        )
    }
}

/**
 * Return a normalized [Vector2], or [Vector2.ZERO] if the vector is too small
 */
private val Vector2.safeNormalized: Vector2
    get() {
        return if (length > 0.0001) {
            normalized
        } else {
            Vector2.ZERO
        }
    }

/** the polygons of [mesh] as triangles in a [meshVertexBuffer] of just their size */
internal fun meshVertexBuffer(mesh: org.openrndr.extra.mesh.IMeshData): VertexBuffer {
    val vb = meshVertexBuffer(mesh.polygons.sumOf { it.positions.size - 2 } * 3)
    vb.put {
        bufferWriter(this).writePolygons(mesh)
    }
    return vb
}
