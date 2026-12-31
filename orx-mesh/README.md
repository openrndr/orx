# orx-mesh

Data structures and utilities for representing, manipulating, 
and transforming 3D polygon meshes.

A vertex buffer is what the GPU draws, but it is awkward to work with: it holds only
triangles, and knows nothing about which vertices are shared between faces. `orx-mesh`
describes a mesh on the CPU instead, with faces of any number of sides and shared vertex
attributes, and converts it to a vertex buffer when it is time to draw.

Other modules build on these types:
[orx-obj-loader](https://github.com/openrndr/orx/tree/master/orx-obj-loader) reads and writes them,
[orx-mesh-generators](https://github.com/openrndr/orx/tree/master/orx-mesh-generators)
estimates normals and tangents and projects decals on them, and
[orx-mesh-noise](https://github.com/openrndr/orx/tree/master/orx-mesh-noise) scatters points
on their surface.

## Data structures

 - `VertexData` holds the attributes of a mesh as separate lists: `positions`,
   `textureCoords`, `colors`, `normals`, `tangents` and `bitangents`. Only `positions` is
   required, the others can be empty.
 - `IndexedPolygon` is a face. For each attribute it has a list of indices into the lists of
   a `VertexData`, one per corner. A corner can combine any position with any normal, so a
   cube needs only 8 positions and 6 normals.
 - `MeshData` is a mesh: a `VertexData` and the list of `IndexedPolygon` that refer to it.
 - `CompoundMeshData` is a set of named meshes that share one `VertexData`, such as the
   groups of an OBJ file.
 - `Polygon` is a face that does not use indices: it holds the attribute values of its own
   corners. It is simpler to work with, but shared vertices are duplicated.
 - `Point` is a single position with its optional attributes.

Each structure comes in three forms: a read-only interface (`IMeshData`), an immutable class
(`MeshData`) and a mutable one (`MutableMeshData`). Functions accept the interface, and
`toMeshData()`, `toMutableMeshData()` and similar convert between the other two.

## Usage

Loading a mesh, cleaning it up and drawing it:

```kotlin
val compound = loadOBJMeshData(File("data/model.obj")) // from orx-obj-loader
val mesh = compound.toMeshData()                       // merge the groups into one mesh

println("${mesh.polygons.size} polygons, triangles only: ${mesh.isTriangular()}")
println(mesh.bounds)

val vertexBuffer = mesh.toVertexBuffer()               // triangulates when needed

extend(Orbital())
extend {
    drawer.vertexBuffer(vertexBuffer, DrawPrimitive.TRIANGLES)
}
```

Building a mesh by hand, here a single quad:

```kotlin
val vertexData = VertexData(
    positions = listOf(
        Vector3(-1.0, -1.0, 0.0), Vector3(1.0, -1.0, 0.0),
        Vector3(1.0, 1.0, 0.0), Vector3(-1.0, 1.0, 0.0)
    )
)
val quad = IndexedPolygon(
    positions = listOf(0, 1, 2, 3),
    textureCoords = emptyList(), colors = emptyList(), normals = emptyList(),
    tangents = emptyList(), bitangents = emptyList()
)
val mesh = MeshData(vertexData, listOf(quad))
```

## Operations

On a mesh (`IMeshData`):

 - `triangulate()` returns a mesh in which every polygon is a triangle. Flat convex polygons
   are split into a fan; other polygons are tessellated.
 - `toVertexBuffer()` triangulates the mesh and writes it to a vertex buffer with position,
   normal, texture coordinate and color attributes, plus tangent and bitangent when the mesh
   has them. A mesh without normals gets the normal of each face.
 - `toPolygons()` returns the faces as a list of `Polygon`. `List<IPolygon>.toMeshData()`
   goes the other way.
 - `join(other)` combines two meshes into one.
 - `weld(positionFractBits)` merges vertices that are (almost) at the same position, so
   neighboring faces share them. The argument is the number of fractional bits kept when
   comparing: a higher number means vertices must be closer to be merged. The other
   attributes can be welded too by passing their own number of bits.
 - `wireframe()` returns the outline of every polygon as a list of positions, ready to be
   turned into `Path3D` for drawing.
 - `bounds` is the bounding `Box` of the mesh.
 - `isTriangular()` tells whether all polygons are triangles.

`CompoundMeshData` has `triangulate()`, `toVertexBuffer()`, `toPolygons()` (a map of polygons
by name), `wireframe()` and `toMeshData()`, which merges all compounds into one mesh.

On a face (`IIndexedPolygon`), given the `VertexData` it refers to:

 - `normal(vertexData)` is the normal of the face.
 - `isPlanar(vertexData)` and `isConvex(vertexData)` test its shape.
 - `position(vertexData, barycentric)` and `point(vertexData, barycentric)` interpolate
   inside a triangle. `point` interpolates all attributes and returns a `Point`.
 - `toPolygon(vertexData)` looks up the indices and returns a `Polygon`.

Others:

 - `Polygon.transform(matrix)` returns the polygon with its positions transformed. Normals,
   tangents and bitangents are left as they are.
 - `Point.pose()` returns a matrix that moves an object to the point and aligns it with its
   tangent, bitangent and normal. Useful for placing things on a surface.
 - `vertexData[i]` returns the `Point` at index `i`, and `MutableVertexData.add(point)`
   appends one.
 - `VertexBuffer.toPolygons()` (JVM only) reads a vertex buffer created by `toVertexBuffer()`
   or by `orx-obj-loader` back into polygons.

## Flat meshes, CSG and distance grids

- `MeshData` and `VertexData`: polygons that index positions, texture coordinates, colors,
  normals, tangents and bitangents each on their own.
  A polygon can have holes, loops of indices inside it; `triangulate()` triangulates around them.
  Named vertex attributes of the caller's go in `VertexData.attributes`, indexed by `IndexedPolygon.attributes`;
  a polygon has a `group` and named `polygonAttributes`. Triangulation, `join()`, `weld()`, `transform()` and
  `toPolygons()` keep them, and `toVertexBuffer()` writes those of one to four numbers as attributes of their names.
- `FlatMeshData`: triangles as flat float arrays with one shared index per vertex, the layout of
  GPU buffers, solvers and glTF, converted both ways with `toFlatMeshData()` and `toMeshData()`, named attributes,
  polygon attributes and groups included; `toIndexedVertexBuffer()` writes the named attributes as `toVertexBuffer()` does.
- `transform()`, `join()`, `weld()`, `triangulate()`, `withPlanarTextureCoords()`, `mapTextureCoords()` and
  `scaleTextureCoords()`.
- `csg`: constructive solid geometry after csg.js: `solidOf(mesh)`, then `+`, `-` and
  `intersect`, and `toMeshData()`, or `toClosedMeshData()` for a closed mesh in doubles: corners welded, put onto
  their planes and into the edges they lie on, slivers dropped.
- `distance`: signed distance grids of meshes or of distance functions, `signedDistanceGrid()`,
  `distanceGrid()` and `triangleDistance()`.

## Demos

`orx-mesh` has no demos of its own. To see it in use, look at
[DemoWireframe01](https://github.com/openrndr/orx/blob/master/orx-obj-loader/src/jvmDemo/kotlin/DemoWireframe01.kt)
and [DemoObjCompoundRW01](https://github.com/openrndr/orx/blob/master/orx-obj-loader/src/jvmDemo/kotlin/DemoObjCompoundRW01.kt)
in `orx-obj-loader`, the decal and tangent demos in `orx-mesh-generators`, and the demos of
`orx-mesh-noise`.
<!-- __demos__ -->
## Demos
### DemoCsg01

Constructive solid geometry with [org.openrndr.extra.mesh.csg.Solid]: a box and a ball intersected, less three
cylinders along the axes. The meshes are made with orx-mesh-generators' [buildMeshData] and the result is drawn
with its normals as colors.

Drag to orbit the camera.

![DemoCsg01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-mesh/images/DemoCsg01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoCsg01.kt)
