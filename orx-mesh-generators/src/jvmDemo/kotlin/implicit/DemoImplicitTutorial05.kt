package implicit

import org.openrndr.application
import org.openrndr.draw.loadFont
import org.openrndr.extra.camera.Orbital
import org.openrndr.extra.mesh.distance.DistanceGrid
import org.openrndr.extra.mesh.distance.distanceGrid
import org.openrndr.extra.mesh.distance.parallelLayers
import org.openrndr.extra.mesh.distance.signedDistanceGrid
import org.openrndr.extra.mesh.transform
import org.openrndr.extra.meshgenerators.implicit.Sdf
import org.openrndr.extra.meshgenerators.implicit.implicitMesh
import org.openrndr.extra.meshgenerators.implicit.parallelSlices
import org.openrndr.extra.meshgenerators.implicit.sdfDualContouring
import org.openrndr.extra.objloader.loadOBJMeshData
import org.openrndr.math.Vector3
import org.openrndr.math.transforms.buildTransform
import java.io.File

/**
 * Implicit surface tutorial 5: distances on a grid.
 *
 * Sometimes there is no field to ask, only distances at the points of a grid: from a scan, or from a mesh. A
 * [DistanceGrid] holds them, and its `at` reads them anywhere, mixed from the eight points about the place, so that it
 * is a field again. At the top, [signedDistanceGrid] gives the distances to a mesh, a model from a file, made smaller,
 * within a band about it; as a field it joins any other: here [Sdf.union] with a halo through the top of the head, rounded more as
 * the mouse goes right, meshed by [implicitMesh] in the cells of the grid. Beyond the grid, and beyond its
 * band, `at` gives no more than the band: the halo is kept within it. That is how meshes are joined, cut and
 * rounded by fields, and how a mesh with holes and crossing parts is made one closed surface.
 *
 * Below, a box turned off the grid, its distances by [distanceGrid] on a coarse grid. On the left [implicitMesh] with
 * `sharp = true` of the grid read by `at`: between the points the distances are mixed, not those of the box, so the
 * planes it fits are off and the edges come out ragged. On the right [sdfDualContouring], which takes each distance
 * for a sphere the surface should touch and moves the vertices until it best does: sharp edges and corners from the
 * distances alone. It needs true distances; it is slower, so ask a field when there is one.
 *
 * Drag to orbit, scroll to zoom.
 */
fun main() = application {
    configure {
        width = 720
        height = 720
    }
    program {
        val font = loadFont("demo-data/fonts/IBMPlexMono-Regular.ttf", 14.0)
        val model = loadOBJMeshData(File("demo-data/obj-models/suzanne/Suzanne.obj")).toMeshData()
            .transform(buildTransform { scale(0.45) })
        val head = signedDistanceGrid(model, 0.012, 0.1, forEachLayer = parallelLayers)
        val joined = MouseMade(10, { it.destroy() }) { amount ->
            val k = 0.01 + 0.12 * amount
            DrawnMesh(implicitMesh(head.min, head.max, head.cell, forEachSlice = parallelSlices) { p ->
                Sdf.union(head.at(p), Sdf.torus(p - Vector3(0.0, 0.4, 0.0), 0.3, 0.04), k)
            })
        }

        val back = buildTransform { rotate(Vector3(1.0, 2.0, 0.5).normalized, 27.0) }.inversed
        val box = { p: Vector3 -> Sdf.box((back * p.xyz1).xyz, Vector3(0.3, 0.3, 0.3)) }
        val coarse = distanceGrid(Vector3(-0.5, -0.5, -0.5), Vector3(0.5, 0.5, 0.5), 0.06, field = box)
        val boxes = listOf(
            implicitMesh(coarse.min, coarse.max, coarse.cell, sharp = true) { coarse.at(it) },
            sdfDualContouring(coarse, outer = 40)
        ).map { DrawnMesh(it) }

        extend(Orbital()) {
            eye = Vector3(0.0, 0.3, 3.4)
            lookAt = Vector3(0.0, 0.1, 0.0)
            fov = 40.0
        }
        extend {
            drawer.clear(IMPLICIT_BACKGROUND)
            joined.at(this@program).draw(drawer, Vector3(0.0, 0.6, 0.0))
            for ((i, mesh) in boxes.withIndex()) mesh.draw(drawer, Vector3(-0.55 + 1.1 * i, -0.55, 0.0), edged = true)
            drawer.caption(font, listOf(
                "a model's distances on a grid of ${head.nx} x ${head.ny} x ${head.nz}, joined with a halo, k = ${"%.3f".format(0.01 + 0.12 * mouseAmount(10))}",
                "a box on a grid of 0.06: implicitMesh, sharp, of the grid, and sdfDualContouring"
            ))
        }
    }
}
