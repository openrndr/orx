import org.openrndr.application
import org.openrndr.draw.DrawPrimitive
import org.openrndr.draw.loadFont
import org.openrndr.draw.shadeStyle
import org.openrndr.extra.camera.Orbital
import org.openrndr.extra.mesh.halfedge.HalfEdgeMesh
import org.openrndr.extra.mesh.halfedge.eulerCharacteristic
import org.openrndr.extra.mesh.halfedge.isClosed
import org.openrndr.extra.mesh.halfedge.toHalfEdgeMesh
import org.openrndr.extra.mesh.halfedge.toMeshData
import org.openrndr.extra.mesh.toVertexBuffer
import org.openrndr.extra.mesh.transform
import org.openrndr.extra.meshgenerators.buildIndexedMesh
import org.openrndr.extra.meshgenerators.sphere
import org.openrndr.math.Vector3
import org.openrndr.math.transforms.buildTransform

/**
 * Half-edge tutorial 1: making a mesh.
 *
 * A [HalfEdgeMesh] is made of positions and polygons. Each polygon is the list of its corners, by number, going round
 * counter-clockwise as seen from outside. On the left is a cube made by hand with [HalfEdgeMesh.of]: eight corners and
 * six squares. Two squares that use the same two corners are joined along that edge, so the cube is closed: every
 * edge has a face on both sides.
 *
 * On the right is a sphere from orx-mesh-generators, turned into a half-edge mesh with [toHalfEdgeMesh]. A generated
 * mesh keeps separate vertices at one place for its normals and texture coordinates. toHalfEdgeMesh welds them so
 * that the faces are joined, here those within a millionth of each other, as the corners at the poles only nearly meet.
 *
 * A half-edge mesh has no normals, because they follow from its shape. [toMeshData] makes them: smooth, as on the
 * sphere, or sharp where two faces meet at more than a crease angle, as on the cube. It returns a mesh of orx-mesh to
 * make a vertex buffer of. The counts at the top show that vertices minus edges plus faces is 2 for both, as for any
 * closed surface without holes through it.
 *
 * Drag to orbit, scroll to zoom.
 */
fun main() = application {
    configure {
        width = 720
        height = 720
    }
    program {
        // the eight corners of a cube: x, y and z of corner i by the bits of i
        val corners = (0 until 8).map { i ->
            Vector3(if (i and 1 == 0) -0.5 else 0.5, if (i and 2 == 0) -0.5 else 0.5, if (i and 4 == 0) -0.5 else 0.5)
        }
        // its six sides, each counter-clockwise seen from outside: front, back, right, left, top and bottom
        val sides = listOf(
            intArrayOf(4, 5, 7, 6), intArrayOf(0, 2, 3, 1), intArrayOf(1, 3, 7, 5),
            intArrayOf(0, 4, 6, 2), intArrayOf(2, 6, 7, 3), intArrayOf(0, 1, 5, 4)
        )
        val cube = HalfEdgeMesh.of(corners, sides)
        val sphere = buildIndexedMesh { sphere(16, 8, 0.6) }.toHalfEdgeMesh(distance = 1e-6)

        val font = loadFont("demo-data/fonts/IBMPlexMono-Regular.ttf", 14.0)
        val counts = listOf("cube" to cube, "sphere" to sphere).map { (name, mesh) ->
            "$name: ${mesh.vertexList.size} vertices, ${mesh.edgeList.size} edges, ${mesh.faceList.size} faces, " +
                    "V - E + F = ${mesh.eulerCharacteristic()}, closed: ${mesh.isClosed()}"
        }

        // to the GPU: the cube with normals sharp where two faces meet at more than 30 degrees, the sphere smooth
        val buffers = listOf(
            cube.toMeshData(crease = 30.0).transform(buildTransform { translate(-0.8, 0.0, 0.0) }),
            sphere.toMeshData().transform(buildTransform { translate(0.8, 0.0, 0.0) })
        ).map { it.toVertexBuffer() }
        val normals = shadeStyle {
            fragmentTransform = "x_fill.rgb = normalize(va_normal) * 0.5 + 0.5;"
        }

        extend(Orbital()) {
            eye = Vector3(1.4, 1.8, 5.0)
            fov = 35.0
            near = 0.02
        }
        extend {
            drawer.clear(HALF_EDGE_GREY)
            drawer.shadeStyle = normals
            for (b in buffers) drawer.vertexBuffer(b, DrawPrimitive.TRIANGLES)
            drawer.shadeStyle = null
            drawer.caption(font, counts)
        }
    }
}
