package org.openrndr.extra.meshgenerators

import org.openrndr.draw.VertexBuffer

/**
 * Creates a cylinder along the z-axis
 *
 * @param sides the number of sides of the cylinder
 * @param segments the number of segments along the z-axis
 * @param radius the radius of the cylinder
 * @param length the length of the cylinder
 * @param flipNormals generates inside-out geometry if true
 * @param center center the cylinder on the z-plane
 * @return A vertex buffer containing the triangles to render the 3D shape
 */
fun cylinderMesh(
    sides: Int = 16,
    segments: Int = 16,
    radius: Double = 1.0,
    length: Double,
    flipNormals: Boolean = false,
    center: Boolean = false,
): VertexBuffer {
    val vertexCount = 6 * sides * segments
    val vb = meshVertexBuffer(vertexCount)
    vb.put {
        generateCylinder(sides, segments, radius, length, flipNormals, center, bufferWriter(this))
    }
    return vb
}

/**
 * Generate a cylinder along the z-axis
 * @param sides the number of sides of the cylinder
 * @param segments the number of segments along the z-axis
 * @param radius the radius of the cylinder
 * @param length the length of the cylinder
 * @param flipNormals generates inside-out geometry if true
 * @param center centers the cylinder on the z-plane if true
 * @param writer the vertex writer function
 */
fun generateCylinder(
    sides: Int,
    segments: Int,
    radius: Double,
    length: Double,
    flipNormals: Boolean = false,
    center: Boolean = false,
    writer: VertexWriter
) = generateTaperedCylinder(sides, segments, radius, radius, length, flipNormals, center, writer)

/**
 * Generate a tapered cylinder along the z-axis
 * @param sides the number of sides of the tapered cylinder
 * @param segments the number of segments along the z-axis
 * @param radiusStart the start radius of the tapered cylinder
 * @param radiusEnd the end radius of the tapered cylinder
 * @param length the length of the tapered cylinder
 * @param flipNormals generates inside-out geometry if true
 * @param center centers the cylinder on the z-plane if true
 * @param writer the vertex writer function
 */
fun generateTaperedCylinder(
    sides: Int,
    segments: Int,
    radiusStart: Double,
    radiusEnd: Double,
    length: Double,
    flipNormals: Boolean = false,
    center: Boolean = false,
    writer: VertexWriter
) {
    writer.writePolygons(buildIndexedMesh { taperedCylinder(sides, segments, radiusStart, radiusEnd, length, flipNormals, center) })
}