import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt
import org.openrndr.extra.meshgenerators.VertexWriter
import org.openrndr.math.Matrix44
import org.openrndr.math.Spherical
import org.openrndr.math.Vector2
import org.openrndr.math.Vector3
import org.openrndr.math.YPolarity
import org.openrndr.math.mix
import org.openrndr.math.transforms.rotateY
import org.openrndr.math.transforms.rotateZ
import org.openrndr.shape.Rectangle

// The generators as they wrote triangles before the indexed builder, kept as the reference of the tests

fun legacySphere(
    sides: Int,
    segments: Int,
    radius: Double = 1.0,
    flipNormals: Boolean = false,
    writer: VertexWriter
) {
    val invertFactor = if (flipNormals) -1.0 else 1.0
    // flipped, the triangles are wound the other way round too, to face inward with their normals
    val writer = if (flipNormals) legacyReversingTriangles(writer) else writer
    for (t in 0 until segments) {
        for (s in 0 until sides) {
            val st00 = Spherical(s * 180.0 * 2.0 / sides, t * 180.0 / segments, radius)
            val st01 = Spherical(s * 180.0 * 2.0 / sides, (t + 1) * 180.0 / segments, radius)
            val st10 = Spherical((s + 1) * 180.0 * 2.0 / sides, t * 180.0 / segments, radius)
            val st11 = Spherical((s + 1) * 180.0 * 2.0 / sides, (t + 1) * 180.0 / segments, radius)

            val thetaMax = 180.0 * 2.0
            val phiMax = 180.0

            when (t) {
                0 -> {
                    writer(st00.cartesian, st00.cartesian.normalized * invertFactor, Vector2(st00.theta / thetaMax, 1.0 - st00.phi / phiMax))
                    writer(st01.cartesian, st01.cartesian.normalized * invertFactor, Vector2(st01.theta / thetaMax, 1.0 - st01.phi / phiMax))
                    writer(st11.cartesian, st11.cartesian.normalized * invertFactor, Vector2(st11.theta / thetaMax, 1.0 - st11.phi / phiMax))
                }
                segments - 1 -> {
                    writer(st11.cartesian, st11.cartesian.normalized * invertFactor, Vector2(st11.theta / thetaMax, 1.0 - st11.phi / phiMax))
                    writer(st10.cartesian, st10.cartesian.normalized * invertFactor, Vector2(st10.theta / thetaMax, 1.0 - st10.phi / phiMax))
                    writer(st00.cartesian, st00.cartesian.normalized * invertFactor, Vector2(st00.theta / thetaMax, 1.0 - st00.phi / phiMax))
                }
                else -> {
                    writer(st00.cartesian, st00.cartesian.normalized * invertFactor, Vector2(st00.theta / thetaMax, 1.0 - st00.phi / phiMax))
                    writer(st01.cartesian, st01.cartesian.normalized * invertFactor, Vector2(st01.theta / thetaMax, 1.0 - st01.phi / phiMax))
                    writer(st11.cartesian, st11.cartesian.normalized * invertFactor, Vector2(st11.theta / thetaMax, 1.0 - st11.phi / phiMax))

                    writer(st11.cartesian, st11.cartesian.normalized * invertFactor, Vector2(st11.theta / thetaMax, 1.0 - st11.phi / phiMax))
                    writer(st10.cartesian, st10.cartesian.normalized * invertFactor, Vector2(st10.theta / thetaMax, 1.0 - st10.phi / phiMax))
                    writer(st00.cartesian, st00.cartesian.normalized * invertFactor, Vector2(st00.theta / thetaMax, 1.0 - st00.phi / phiMax))
                }
            }
        }
    }
}

fun legacyHemisphere(
    sides: Int,
    segments: Int,
    radius: Double = 1.0,
    flipNormals: Boolean = false,
    writer: VertexWriter
) {
    val invertFactor = if (flipNormals) -1.0 else 1.0
    // flipped, the triangles are wound the other way round too, to face inward with their normals
    val writer = if (flipNormals) legacyReversingTriangles(writer) else writer
    for (t in 0 until segments) {
        for (s in 0 until sides) {
            val st00 = Spherical(s * 180.0 * 2.0 / sides, t * 90.0 / segments, radius)
            val st01 = Spherical(s * 180.0 * 2.0 / sides, (t + 1) * 90.0 / segments, radius)
            val st10 = Spherical((s + 1) * 180.0 * 2.0 / sides, t * 90.0 / segments, radius)
            val st11 = Spherical((s + 1) * 180.0 * 2.0 / sides, (t + 1) * 90.0 / segments, radius)

            val thetaMax = 180.0 * 2.0
            val phiMax = 180.0 * 0.5

            when (t) {
                0 -> {
                    writer(st00.cartesian, st00.cartesian.normalized * invertFactor, Vector2(st00.theta / thetaMax + 0.5, 1.0 - st00.phi / phiMax))
                    writer(st01.cartesian, st01.cartesian.normalized * invertFactor, Vector2(st01.theta / thetaMax + 0.5, 1.0 - st01.phi / phiMax))
                    writer(st11.cartesian, st11.cartesian.normalized * invertFactor, Vector2(st11.theta / thetaMax + 0.5, 1.0 - st11.phi / phiMax))
                }
                else -> {
                    writer(st00.cartesian, st00.cartesian.normalized * invertFactor, Vector2(st00.theta / thetaMax + 0.5, 1.0 - st00.phi / phiMax))
                    writer(st01.cartesian, st01.cartesian.normalized * invertFactor, Vector2(st01.theta / thetaMax + 0.5, 1.0 - st01.phi / phiMax))
                    writer(st11.cartesian, st11.cartesian.normalized * invertFactor, Vector2(st11.theta / thetaMax + 0.5, 1.0 - st11.phi / phiMax))

                    writer(st11.cartesian, st11.cartesian.normalized * invertFactor, Vector2(st11.theta / thetaMax + 0.5, 1.0 - st11.phi / phiMax))
                    writer(st10.cartesian, st10.cartesian.normalized * invertFactor, Vector2(st10.theta / thetaMax + 0.5, 1.0 - st10.phi / phiMax))
                    writer(st00.cartesian, st00.cartesian.normalized * invertFactor, Vector2(st00.theta / thetaMax + 0.5, 1.0 - st00.phi / phiMax))
                }
            }
        }
    }
}

private fun legacyReversingTriangles(writer: VertexWriter): VertexWriter {
    val pending = ArrayList<Triple<Vector3, Vector3, Vector2>>(3)
    return { position, normal, texCoord ->
        pending.add(Triple(position, normal, texCoord))
        if (pending.size == 3) {
            for ((p, n, t) in pending.asReversed()) writer(p, n, t)
            pending.clear()
        }
    }
}

fun legacyTaperedCylinder(
    sides: Int,
    segments: Int,
    radiusStart: Double,
    radiusEnd: Double,
    length: Double,
    flipNormals: Boolean = false,
    center: Boolean = false,
    writer: VertexWriter
) {
    val dphi = (PI * 2) / sides
    val ddeg = (360.0) / sides

    val invertFactor = if (flipNormals) 1.0 else -1.0

    val dr = radiusEnd - radiusStart

    val baseNormal = Vector2(length, dr).normalized.perpendicular().let { Vector3(x = it.y, y = 0.0, z = it.x) }

    val zOffset = if (center) -length / 2.0 else 0.0


    for (segment in 0 until segments) {
        val radius0 = mix(radiusStart, radiusEnd, segment * 1.0 / segments)
        val radius1 = mix(radiusStart, radiusEnd, (segment + 1) * 1.0 / segments)
        val z0 = (length / segments) * segment + zOffset
        val z1 = (length / segments) * (segment + 1) + zOffset


        for (side in 0 until sides) {
            val x00 = cos(side * dphi) * radius0
            val x10 = cos(side * dphi + dphi) * radius0
            val y00 = sin(side * dphi) * radius0
            val y10 = sin(side * dphi + dphi) * radius0

            val x01 = cos(side * dphi) * radius1
            val x11 = cos(side * dphi + dphi) * radius1
            val y01 = sin(side * dphi) * radius1
            val y11 = sin(side * dphi + dphi) * radius1


            val u0 = (segment + 0.0) / segments
            val u1 = (segment + 1.0) / segments
            val v0 = (side + 0.0) / sides
            val v1 = (side + 1.0) / sides


            val n0 = (Matrix44.rotateZ(side * ddeg) * baseNormal.xyz0).xyz.normalized * invertFactor
            val n1 = (Matrix44.rotateZ((side + 1) * ddeg) * baseNormal.xyz0).xyz.normalized * invertFactor


            // counterclockwise seen from where the normals point: outward, or inward when flipped
            if (!flipNormals) {
                writer(Vector3(x00, y00, z0), n0, Vector2(u0, v0))
                writer(Vector3(x10, y10, z0), n1, Vector2(u0, v1))
                writer(Vector3(x11, y11, z1), n1, Vector2(u1, v1))

                writer(Vector3(x11, y11, z1), n1, Vector2(u1, v1))
                writer(Vector3(x01, y01, z1), n0, Vector2(u1, v0))
                writer(Vector3(x00, y00, z0), n0, Vector2(u0, v0))
            } else {
                writer(Vector3(x00, y00, z0), n0, Vector2(u0, v0))
                writer(Vector3(x01, y01, z1), n0, Vector2(u1, v0))
                writer(Vector3(x11, y11, z1), n1, Vector2(u1, v1))

                writer(Vector3(x11, y11, z1), n1, Vector2(u1, v1))
                writer(Vector3(x10, y10, z0), n1, Vector2(u0, v1))
                writer(Vector3(x00, y00, z0), n0, Vector2(u0, v0))
            }
        }
    }
}

fun legacyPlane(
    center: Vector3,
    right: Vector3,
    forward: Vector3,
    up: Vector3 = forward.cross(right).normalized,
    width: Double = 1.0,
    height: Double = 1.0,
    widthSegments: Int = 1,
    heightSegments: Int = 1,
    writer: VertexWriter
) {

    val forwardStep = forward.normalized * (height / heightSegments)
    val rightStep = right.normalized * (width / widthSegments)

    val corner = center -
            forward.normalized * (height * 0.5) -
            right.normalized * (width * 0.5)

    val step = Vector2(1.0 / widthSegments, 1.0 / heightSegments)

    for (v in 0 until heightSegments) {
        for (u in 0 until widthSegments) {

            val uv00 = Vector2(u + 0.0, v + 0.0) * step
            val uv01 = Vector2(u + 0.0, v + 1.0) * step
            val uv10 = Vector2(u + 1.0, v + 0.0) * step
            val uv11 = Vector2(u + 1.0, v + 1.0) * step

            val c00 = corner +
                    forwardStep * v.toDouble() + rightStep * u.toDouble()
            val c01 = corner +
                    forwardStep * (v + 1).toDouble() + rightStep * u.toDouble()
            val c10 = corner +
                    forwardStep * v.toDouble() + rightStep * (u + 1).toDouble()
            val c11 = corner +
                    forwardStep * (v + 1).toDouble() + rightStep * (u + 1).toDouble()

            writer(c11, up, uv00)
            writer(c10, up, uv10)
            writer(c00, up, uv11)

            writer(c00, up, uv11)
            writer(c01, up, uv01)
            writer(c11, up, uv00)
        }
    }
}

fun legacyBox(
    width: Double = 1.0,
    height: Double = 1.0,
    depth: Double = 1.0,
    widthSegments: Int = 1,
    heightSegments: Int = 1,
    depthSegments: Int = 1,
    flipNormals: Boolean = false,
    writer: VertexWriter
) {

    val sign = if (flipNormals) -1.0 else 1.0
    // +x -- ZY
    legacyPlane(
        Vector3(width / 2.0 * sign, 0.0, 0.0),
        Vector3.UNIT_Z, Vector3.UNIT_Y, Vector3.UNIT_X,
        -depth, -height,
        depthSegments, heightSegments, writer
    )

    // -x -- ZY
    legacyPlane(
        Vector3(-width / 2.0 * sign, 0.0, 0.0),
        Vector3.UNIT_Z, Vector3.UNIT_Y, -Vector3.UNIT_X,
        -depth, height,
        depthSegments, heightSegments, writer
    )

    // +y -- XZ
    legacyPlane(
        Vector3(0.0, height / 2.0 * sign, 0.0),
        Vector3.UNIT_X, Vector3.UNIT_Z, Vector3.UNIT_Y,
        width, depth,
        widthSegments, depthSegments, writer
    )

    // -y -- XZ
    legacyPlane(
        Vector3(0.0, -height / 2.0 * sign, 0.0),
        Vector3.UNIT_X, Vector3.UNIT_Z, -Vector3.UNIT_Y,
        width, -depth,
        widthSegments, depthSegments, writer
    )

    // +z -- XY
    legacyPlane(
        Vector3(0.0, 0.0, depth / 2.0 * sign),
        Vector3.UNIT_X, Vector3.UNIT_Y, Vector3.UNIT_Z,
        -width, height,
        widthSegments, heightSegments, writer
    )

    // -z -- XY
    legacyPlane(
        Vector3(0.0, 0.0, -depth / 2.0 * sign),
        Vector3.UNIT_X, Vector3.UNIT_Y, -Vector3.UNIT_Z,
        width, height,
        widthSegments, heightSegments, writer
    )
}

fun legacyCap(
    sides: Int,
    radius: Double,
    envelope: List<Vector2> = listOf(
        Vector2(0.0, 0.0),
        Vector2(1.0, 0.0)
    ),
    writer: VertexWriter
) {
    val maxX = envelope.maxByOrNull { it.x } ?: Vector2(1.0, 0.0)
    val a = maxX.x

    val cleanEnvelope = envelope.map { Vector2((it.x / a) * radius, it.y) }

    val normals2D = envelope.zipWithNext().map {
        val d = it.second - it.first
        d.normalized.perpendicular(YPolarity.CCW_POSITIVE_Y)
    }

    val basePositions = cleanEnvelope.map { Vector3(it.x, it.y, 0.0) }
    val baseNormals = normals2D.map { Vector3(it.x, it.y, 0.0) }

    for (side in 0 until sides) {
        val r0 = Matrix44.rotateY(360.0 / sides * side)
        val r1 = Matrix44.rotateY(360.0 / sides * (side + 1))

        val v0 = basePositions.map { (r0 * it.xyz0).xyz }
        val v1 = basePositions.map { (r1 * it.xyz0).xyz }
        val n0 = baseNormals.map { (r0 * it.xyz0).xyz }
        val n1 = baseNormals.map { (r1 * it.xyz0).xyz }

        for (segment in 0 until basePositions.size - 1) {

            val p00 = v0[segment]
            val p01 = v0[segment + 1]
            val p10 = v1[segment]
            val p11 = v1[segment + 1]

            val nn0 = n0[segment]
            val nn1 = n1[segment]

            writer(p00, nn0, Vector2.ZERO)
            writer(p01, nn0, Vector2.ZERO)
            writer(p11, nn1, Vector2.ZERO)

            writer(p11, nn1, Vector2.ZERO)
            writer(p10, nn1, Vector2.ZERO)
            writer(p00, nn0, Vector2.ZERO)
        }
    }
}

fun legacyRevolve(
    sides: Int,
    length: Double,
    envelope: List<Vector2> = listOf(
        Vector2(1.0, 0.0),
        Vector2(1.0, 1.0)
    ),
    writer: VertexWriter
) {
    val maxY = envelope.maxByOrNull { it.y } ?: Vector2(0.0, 1.0)
    val a = maxY.y

    val cleanEnvelope = envelope.map { Vector2((it.x), (it.y / a - 0.5) * length) }

    val normals2D = envelope.zipWithNext().map {
        val d = it.second - it.first
        d.normalized.perpendicular() * Vector2(1.0, -1.0)
    }

    val basePositions = cleanEnvelope.map { Vector3(it.x, it.y, 0.0) }
    val baseNormals = normals2D.map { Vector3(it.x, it.y, 0.0) }

    for (side in 0 until sides) {
        val r0 = Matrix44.rotateY(360.0 / sides * side)
        val r1 = Matrix44.rotateY(360.0 / sides * (side + 1))

        val v0 = basePositions.map { (r0 * it.xyz0).xyz }
        val v1 = basePositions.map { (r1 * it.xyz0).xyz }
        val n0 = baseNormals.map { (r0 * it.xyz0).xyz }
        val n1 = baseNormals.map { (r1 * it.xyz0).xyz }

        for (segment in 0 until basePositions.size - 1) {

            val p00 = v0[segment]
            val p01 = v0[segment + 1]
            val p10 = v1[segment]
            val p11 = v1[segment + 1]

            val nn0 = n0[segment]
            val nn1 = n1[segment]

            writer(p00, nn0, Vector2.ZERO)
            writer(p10, nn1, Vector2.ZERO)
            writer(p11, nn1, Vector2.ZERO)

            writer(p11, nn1, Vector2.ZERO)
            writer(p01, nn0, Vector2.ZERO)

            writer(p00, nn0, Vector2.ZERO)
        }
    }
}

fun legacyDodecahedron(
    radius: Double = 1.0,
    writer: VertexWriter
) {

    val t = (1.0 + sqrt(5.0)) / 2
    val r = 1 / t

    val vertices = listOf(
            // (±1, ±1, ±1)
            -1.0, -1.0, -1.0, -1.0, -1.0, 1.0,
            -1.0, 1.0, -1.0, -1.0, 1.0, 1.0,
            1.0, -1.0, -1.0, 1.0, -1.0, 1.0,
            1.0, 1.0, -1.0, 1.0, 1.0, 1.0,

            // (0, ±1/φ, ±φ)
            0.0, -r, -t, 0.0, -r, t,
            0.0, r, -t, 0.0, r, t,

            // (±1/φ, ±φ, 0)
            -r, -t, 0.0, -r, t, 0.0,
            r, -t, 0.0, r, t, 0.0,

            // (±φ, 0, ±1/φ)
            -t, 0.0, -r, t, 0.0, -r,
            -t, 0.0, r, t, 0.0, r
    )

    val indices = listOf(
            3, 11, 7, 3, 7, 15, 3, 15, 13,
            7, 19, 17, 7, 17, 6, 7, 6, 15,
            17, 4, 8, 17, 8, 10, 17, 10, 6,
            8, 0, 16, 8, 16, 2, 8, 2, 10,
            0, 12, 1, 0, 1, 18, 0, 18, 16,
            6, 10, 2, 6, 2, 13, 6, 13, 15,
            2, 16, 18, 2, 18, 3, 2, 3, 13,
            18, 1, 9, 18, 9, 11, 18, 11, 3,
            4, 14, 12, 4, 12, 0, 4, 0, 8,
            11, 9, 5, 11, 5, 19, 11, 19, 7,
            19, 5, 14, 19, 14, 4, 19, 4, 17,
            1, 12, 14, 1, 14, 5, 1, 5, 9
    )

    val ii = indices.iterator()
    while (ii.hasNext()) {
        val tri = List(3) {
            val i = ii.next()
            Vector3(vertices[i * 3],
                    vertices[i * 3 + 1],
                    vertices[i * 3 + 2]) * radius
        }
        val up = (tri[1] - tri[0]).cross(tri[2] - tri[0]).normalized

        writer(tri[0], up, tri[0].toUV())
        writer(tri[1], up, tri[1].toUV())
        writer(tri[2], up, tri[2].toUV())
    }
}

private fun Vector3.toUV(): Vector2 {
    val thetaMax = 180.0 * 2.0
    val phiMax = 180.0

    val spherical = Spherical.fromVector(this.normalized)
    return Vector2(spherical.theta / thetaMax + 0.5, 1.0 - spherical.phi / phiMax)
}
