package org.openrndr.extra.meshgenerators

import org.openrndr.draw.VertexBuffer

// Based on
// https://github.com/mrdoob/three.js/blob/master/src/geometries/DodecahedronGeometry.js

/**
 * A dodecahedron mesh
 *
 * @param radius the radius of the dodecahedron
 * @return A vertex buffer containing the triangles to render the 3D shape
 */
fun dodecahedronMesh(
    radius: Double = 1.0
): VertexBuffer {
    val vb = meshVertexBuffer(12 * 3 * 3)
    vb.put {
        generateDodecahedron(radius, bufferWriter(this))
    }
    return vb
}

/**
 * Generate dodecahedron mesh
 *
 * @param radius the radius of the dodecahedron
 * @param writer the vertex writer function
 */
fun generateDodecahedron(
    radius: Double = 1.0,
    writer: VertexWriter
) {
    writer.writePolygons(buildIndexedMesh { dodecahedron(radius) })
}
