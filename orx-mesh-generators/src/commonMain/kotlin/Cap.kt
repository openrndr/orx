package org.openrndr.extra.meshgenerators

import org.openrndr.draw.VertexBuffer
import org.openrndr.math.Vector2

/**
 * A shape created by rotating an envelope around a vertical axis.
 *
 * @param sides the angular resolution of the cap
 * @param radius the radius of the cap
 * @param envelope a list of points defining the profile of the cap. The default envelope is a horizontal line which produces a flat round disk. By providing a more complex envelope one can create curved shapes like a bowl.
 * @return A vertex buffer containing the triangles to render the 3D shape
 */
fun capMesh(
    sides: Int,
    radius: Double,
    envelope: List<Vector2> = listOf(
        Vector2(0.0, 0.0),
        Vector2(1.0, 0.0)
    )
): VertexBuffer {
    return meshVertexBuffer(buildIndexedMesh { cap(sides, radius, envelope) })
}

/**
 * Generate a shape by rotating an envelope around a vertical axis.
 *
 * @param sides the angular resolution of the cap
 * @param radius the radius of the cap
 * @param envelope a list of points defining the profile of the cap. The default envelope is a horizontal line which produces a flat round disk. By providing a more complex envelope one can create curved shapes like a bowl.
 * @param writer the vertex writer function
 */
fun generateCap(
    sides: Int,
    radius: Double,
    envelope: List<Vector2> = listOf(
        Vector2(0.0, 0.0),
        Vector2(1.0, 0.0)
    ),
    writer: VertexWriter
) {
    writer.writePolygons(buildIndexedMesh { cap(sides, radius, envelope) })
}

/**
 * A shape created by rotating an envelope around a vertical axis.
 *
 * @param sides the angular resolution of the cap
 * @param length the length of the shape. A multiplier for the y component of the envelope
 * @param envelope a list of points defining the profile of the shape. The default envelope is a vertical line which produces a hollow cylinder.
 * @return A vertex buffer containing the triangles to render the 3D shape
 */
fun revolveMesh(
    sides: Int,
    length: Double,
    envelope: List<Vector2> = listOf(
        Vector2(1.0, 0.0),
        Vector2(1.0, 1.0)
    )
): VertexBuffer {
    return meshVertexBuffer(buildIndexedMesh { revolve(sides, length, envelope) })
}

/**
 * Generate a shape by rotating an envelope around a vertical axis.
 *
 * @param sides the angular resolution of the cap
 * @param length the length of the shape. A multiplier for the y component of the envelope
 * @param envelope a list of points defining the profile of the shape. The default envelope is a vertical line which produces a hollow cylinder.
 * @param writer the vertex writer function
 */
fun generateRevolve(
    sides: Int,
    length: Double,
    envelope: List<Vector2> = listOf(
        Vector2(1.0, 0.0),
        Vector2(1.0, 1.0)
    ),
    writer: VertexWriter
) {
    writer.writePolygons(buildIndexedMesh { revolve(sides, length, envelope) })
}