package org.openrndr.extra.meshgenerators

import org.openrndr.draw.VertexBuffer
import kotlin.math.max

/**
 * Returns a sphere mesh
 *
 * @param sides The number of steps around its axis.
 * @param segments The number of steps from pole to pole.
 * @param radius The radius of the sphere.
 * @param flipNormals Create an inside-out shape if true.
 */
fun sphereMesh(
    sides: Int = 16,
    segments: Int = 16,
    radius: Double = 1.0,
    flipNormals: Boolean = false
): VertexBuffer {
    val vertexCount = 2 * sides * 3 + max(0, (segments - 2)) * sides * 6
    val vb = meshVertexBuffer(vertexCount)
    vb.put {
        generateSphere(sides, segments, radius, flipNormals, bufferWriter(this))
    }
    return vb
}

/**
 * Generate sphere centered at the origin.
 *
 * @param sides The number of steps around its axis.
 * @param segments The number of steps from pole to pole.
 * @param radius The radius of the sphere.
 * @param flipNormals Create an inside-out shape if true.
 * @param writer The vertex writer function
 */
fun generateSphere(
    sides: Int,
    segments: Int,
    radius: Double = 1.0,
    flipNormals: Boolean = false,
    writer: VertexWriter
) {
    writer.writePolygons(buildIndexedMesh { sphere(sides, segments, radius, flipNormals) })
}

/**
 * Generate hemisphere centered at the origin.
 *
 * @param sides The number of steps around its axis.
 * @param segments The number of steps from the pole to the equator.
 * @param radius The radius of the sphere.
 * @param flipNormals Create an inside-out shape if true.
 * @param writer The vertex writer function
 */
fun generateHemisphere(
    sides: Int,
    segments: Int,
    radius: Double = 1.0,
    flipNormals: Boolean = false,
    writer: VertexWriter
) {
    writer.writePolygons(buildIndexedMesh { hemisphere(sides, segments, radius, flipNormals) })
}
