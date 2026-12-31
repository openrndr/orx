# orx-mesh-generators

3D-mesh generating functions and DSL.

## Simple meshes

```kotlin
// To create simple meshes
val sphere = sphereMesh(32, 32, 4.0)
val box = boxMesh(2.0, 4.0, 2.0)
val cylinder = cylinderMesh(radius = 0.5, length = 1.0, center = true)
val dodecahedron = dodecahedronMesh(0.5)
val plane = planeMesh(Vector3.ZERO, Vector3.UNIT_X, Vector3.UNIT_Y)
val disk = capMesh(sides = 15, radius = 0.5)
val tube = revolveMesh(sides = 15, length = 1.0)

// To draw the generated meshes
drawer.vertexBuffer(dodecahedron, DrawPrimitive.TRIANGLES)
```

## Complex triangular mesh generation

`orx-mesh-generators` comes with `buildTriangleMesh`, which
implements a [DSL](https://en.wikipedia.org/wiki/Domain-specific_language) 
to construct 3D shapes.

To create shapes we can call methods like `box()`, `sphere()`,
`cylinder()`, `dodecahedron()`, `plane()`, `revolve()`,
`taperedCylinder()`, `hemisphere()` and `cap()`.

```kotlin
// Create a rotated box
val mesh = buildTriangleMesh {
    rotate(Vector3.UNIT_Z, 45.0)
    box()
}
```

We can also use methods like `translate()` and `rotate()` to create
more complex compositions. The `color` property sets the color of
the next mesh.

```kotlin
// Create a ring of boxes of various colors
val mesh = buildTriangleMesh {
    repeat(12) {
        // Take a small step
        translate(2.0, 0.0, 0.0)
        // Turn 30 degrees
        rotate(Vector3.UNIT_Y, 30.0)
        // Set a color
        color = rgb(it / 11.0, 1.0, 1.0 - it / 11.0)
        // Add a colored box
        box(1.0, 1.0, 1.0)
    }
}
```

`isolated { ... }` can be used to encapsulate transformations and
avoid them accumulating to unpredictable values.

```kotlin
val mesh = buildTriangleMesh {
    repeat(10) { x ->
        repeat(10) { y ->
            isolated {
                translate(x * 1.0, y * 1.0, 0.0)
                sphere(8, 8, 0.1)
            }
        }
    }
}
```

Other available methods are:

- `grid()`: creates a tri-dimensional grid of meshes.
- `extrudeShape()`: gives depth to 2D `Shape`.
- `twist()`: post-processing effect to twist a mesh around an axis. 
- `extrudeContourSteps()`: uses Parallel Transport Frames to extrude a contour along a 3D path. 

## Meshes as MeshData

`buildMeshData` takes the same DSL as `buildTriangleMesh` but returns orx-mesh's `MeshData`
instead of a `VertexBuffer`: the quads and other polygons of the generators stay polygons
(spheres, boxes, cylinders, caps, extrusions; the dodecahedron has pentagons) and equal positions,
normals and texture coordinates are shared. The result can be transformed, joined, welded, cut with
CSG, sampled with orx-mesh-noise or given normals and tangents with `estimateNormals()` and
`estimateTangents()`.

```kotlin
val mesh = buildMeshData {
    box(2.0, 2.0, 2.0)
}.estimateTangents()
val vertexBuffer = mesh.toVertexBuffer()
```

Texture coordinates follow OpenRNDR's images, (0, 0) at the bottom left of an image: seen from
where a face points, u grows to the right and v up. The sides of a box are upright with +y up, its
top has -z up and its bottom +z; a plane has u along `right` and v against `forward`; a sphere and a
cylinder have u around their axis and v along it.

`buildIndexedMesh` builds `MeshData` with explicit topology: `vertex()` returns the index of a vertex
and `polygon()` adds a triangle, quad or other polygon of such indices. The primitives `sphere()`,
`hemisphere()`, `box()`, `plane()`, `cylinder()`, `taperedCylinder()`, `cap()`, `revolve()` and
`dodecahedron()` are built this way, and the other functions of this module write them.

On the JVM, `toIndexedVertexBuffer()` of orx-mesh writes every shared vertex once with an index buffer
for the triangles, drawn with `drawer.indexedVertexBuffer()`.

## Implicit surfaces

The `implicit` package turns a signed distance function into a `MeshData`:

- `implicitMesh()` meshes a field by surface nets; with `sharp = true` its vertices are fitted to
  the planes of the field so edges and corners stay sharp.
- `sdfDualContouring()` meshes a `DistanceGrid` of orx-mesh by dual contouring.
- `Sdf` has distance functions of common shapes and their smooth unions, differences and intersections.
- `creasedNormals()` splits normals at edges sharper than an angle.

```kotlin
val mesh = implicitMesh(Vector3(-2.0, -2.0, -2.0), Vector3(2.0, 2.0, 2.0), 0.05) { p ->
    Sdf.union(Sdf.sphere(p, 1.0), Sdf.torus(p, 1.2, 0.3), 0.2)
}
```

### Implicit surface tutorial

Five demos that build on each other, on implicit surfaces and the meshes made of them. Each explains itself in its
comment at the top.

1. [A field and its surface](src/jvmDemo/kotlin/implicit/DemoImplicitTutorial01.kt): signed distances, `implicitMesh()` by surface nets, and `parallelSlices`.
2. [Shapes and how to join them](src/jvmDemo/kotlin/implicit/DemoImplicitTutorial02.kt): the shapes of `Sdf`, and `union()`, `subtract()` and `intersect()`, smooth.
3. [Changing the space](src/jvmDemo/kotlin/implicit/DemoImplicitTutorial03.kt): turning, twisting, repeating and displacing, and fields that are no longer distances.
4. [Cells, edges and corners](src/jvmDemo/kotlin/implicit/DemoImplicitTutorial04.kt): the size of the cells, `sharp = true` and creased normals.
5. [Distances on a grid](src/jvmDemo/kotlin/implicit/DemoImplicitTutorial05.kt): `signedDistanceGrid()` of a mesh joined with a field, `distanceGrid()` and `sdfDualContouring()`.

The [demo folder](src/jvmDemo/kotlin) contains examples using these methods.

Check out the [source code](src/commonMain/kotlin) to learn about function arguments.

<!-- __demos__ -->
## Demos
- **decal**
  - DemoDecal [01](#decaldemodecal01), [02](#decaldemodecal02)
- [DemoAll](#demoall)
- [DemoBox](#demobox)
- DemoComplex [01](#democomplex01), [02](#democomplex02), [03](#democomplex03), [04](#democomplex04), [05](#democomplex05), [06](#democomplex06)
- DemoExtrude [01](#demoextrude01), [02](#demoextrude02), [03](#demoextrude03), [04](#demoextrude04), [05](#demoextrude05), [06](#demoextrude06)
- [DemoExtrudeHoles01](#demoextrudeholes01)
- [DemoIndexedMesh01](#demoindexedmesh01)
- **implicit**
  - DemoImplicitTutorial [01](#implicitdemoimplicittutorial01), [02](#implicitdemoimplicittutorial02), [03](#implicitdemoimplicittutorial03), [04](#implicitdemoimplicittutorial04), [05](#implicitdemoimplicittutorial05)
- **tangents**
  - [DemoTangents01](#tangentsdemotangents01)

### decal/DemoDecal01

Demonstrate decal generator as an object slicer


![decal-DemoDecal01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-mesh-generators/images/decal-DemoDecal01Kt.webp)

[source code](src/jvmDemo/kotlin/decal/DemoDecal01.kt)

### decal/DemoDecal02

Demonstrate decal generation and rendering


![decal-DemoDecal02Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-mesh-generators/images/decal-DemoDecal02Kt.webp)

[source code](src/jvmDemo/kotlin/decal/DemoDecal02.kt)

### DemoAll

Demonstrates how to create various types of 3D meshes:
box, sphere, dodecahedron, cylinder, plane, cap and resolve.

Two textures are used: one generative with gradients, and the second
one is an image loaded from disk. The horizontal mouse position is used
to select which of the two textures to use.

The meshes are positioned in space using a 2D mesh, and displayed
rotating on the X and Y axes at different speeds.

![DemoAllKt](https://raw.githubusercontent.com/openrndr/orx/media/orx-mesh-generators/images/DemoAllKt.webp)

[source code](src/jvmDemo/kotlin/DemoAll.kt)

### DemoBox

Demonstrates how to create a 3D mesh box by specifying its width, height and depth.

The `box` is a `VertexBuffer` and contains texture coordinates which can be
used to apply a texture to its faces.

After creating the box, the program creates a texture with a gradient.
In it, the red component increases along the x-axis and the green component
along the y-axis.

The scene is rendered with an interactive `Orbital` 3D camera.

A shade style is used to apply the texture to the box.


![DemoBoxKt](https://raw.githubusercontent.com/openrndr/orx/media/orx-mesh-generators/images/DemoBoxKt.webp)

[source code](src/jvmDemo/kotlin/DemoBox.kt)

### DemoComplex01

Demonstrates how to use `buildTriangleMesh` to construct composite 3D meshes.

A DSL allows specifying the color and transformations of each mesh, in this case,
of a sphere and a box.

An interactive 3D Orbital camera is defined, specifying the location of its `eye` and
`lookAt` properties.

A minimal shade style is used to simulate a uni-directional light pointing along the view Z axis.

![DemoComplex01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-mesh-generators/images/DemoComplex01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoComplex01.kt)

### DemoComplex02

Demonstrates the creation of a 3D mesh composed of two hemispheres, a cylinder and 12 legs.

![DemoComplex02Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-mesh-generators/images/DemoComplex02Kt.webp)

[source code](src/jvmDemo/kotlin/DemoComplex02.kt)

### DemoComplex03

Demonstrates the creation of a 3D mesh composed of two hemispheres, a cylinder and 12 legs.
Additionally, the body of the shape features 5 ridges on the sides
of the cylinder.

The code reveals DSL keywords under `buildTriangleMesh`
affecting transformation matrices, for instance `isolated`, `translate` and `rotate`,
and mesh generating keywords like
`hemisphere`, `taperedCylinder` and `cylinder`.

![DemoComplex03Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-mesh-generators/images/DemoComplex03Kt.webp)

[source code](src/jvmDemo/kotlin/DemoComplex03.kt)

### DemoComplex04

Demonstrates the use of `buildTriangleMesh` to create
a composite 3D mesh and introduces a new mesh generating keyword:
`cap`.

![DemoComplex04Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-mesh-generators/images/DemoComplex04Kt.webp)

[source code](src/jvmDemo/kotlin/DemoComplex04.kt)

### DemoComplex05

Demonstrates how to create a 3D grid of extruded shapes
(short cylinders), then applies three 3D twists to the
composition to deform it.


![DemoComplex05Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-mesh-generators/images/DemoComplex05Kt.webp)

[source code](src/jvmDemo/kotlin/DemoComplex05.kt)

### DemoComplex06

Generates a grid of grids of 3D boxes using `buildTriangleMesh` and
renders them using an interactive orbital camera.

The cubes ar colorized using a shade style that sets colors based
on vertex positions in space, converting XYZ coordinates into RGB colors.


![DemoComplex06Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-mesh-generators/images/DemoComplex06Kt.webp)

[source code](src/jvmDemo/kotlin/DemoComplex06.kt)

### DemoExtrude01

Demonstrates how to create curved tubes by extruding
a circular contour along a 3D catmullRom-path
using [buildTriangleMesh] and [extrudeContourSteps].

The result is a [org.openrndr.draw.VertexBuffer] which can be rendered with
`drawer.vertexBuffer()`.
An [Orbital] camera makes the scene interactive. A minimal `shadeStyle` is used
to simulate a directional light.

![DemoExtrude01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-mesh-generators/images/DemoExtrude01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoExtrude01.kt)

### DemoExtrude02

Demonstrates how to create hollow tubes with thickness by extruding
a circular [Shape] built out of two concentric circular contours.
Note that the inner contour is reversed.

The result is a [org.openrndr.draw.VertexBuffer] which can be rendered with
`drawer.vertexBuffer()`.
An [Orbital] camera makes the scene interactive. A minimal `shadeStyle` is used
to simulate a directional light.

![DemoExtrude02Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-mesh-generators/images/DemoExtrude02Kt.webp)

[source code](src/jvmDemo/kotlin/DemoExtrude02.kt)

### DemoExtrude03

Demonstration creating two intersecting spirals
using [buildTriangleMesh] and [extrudeContourAdaptive].
This approach generates as many vertices as needed
based on the provided tolerance.

The result is a [org.openrndr.draw.VertexBuffer] which can be rendered with
`drawer.vertexBuffer()`.

The [Orbital] camera slowly rotates on its own while
still being interactive.
A minimal `shadeStyle` is used to simulate a directional light.

![DemoExtrude03Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-mesh-generators/images/DemoExtrude03Kt.webp)

[source code](src/jvmDemo/kotlin/DemoExtrude03.kt)

### DemoExtrude04

A series of 3D Bézier tubes grown on an animated,
morphing, invisible Bézier surface.

As if we were drawing a series of parallel lines
on a piece of paper, then twisting and bending
that paper over time.

Demonstrates how to destroy a [org.openrndr.draw.VertexBuffer]
on every animation frame to avoid filling out the memory.


![DemoExtrude04Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-mesh-generators/images/DemoExtrude04Kt.webp)

[source code](src/jvmDemo/kotlin/DemoExtrude04.kt)

### DemoExtrude05

A series of 3D Bézier tubes grown on an animated,
morphing, invisible Bézier surface.

This variation uses [extrudeContourStepsScaled] to
apply a varying scaling to the cross-sections,
making the ends shrink to a hairline.

Calls `destroy` on the [org.openrndr.draw.VertexBuffer]
on every animation frame to free the used memory.


![DemoExtrude05Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-mesh-generators/images/DemoExtrude05Kt.webp)

[source code](src/jvmDemo/kotlin/DemoExtrude05.kt)

### DemoExtrude06

Demo [extrudeContourStepsMorphed] which allows creating a mesh with an animated, morphing cross-section
based on the t value along a [Path3D]. In other words, a tube in which the cross-section does not need
to be constant, but can be scaled, rotated and displaced along its curved axis.

Loads a texture and applies a repeat-wrapping mode to it.
The texture can be enabled in the GLSL code inside
the shadeStyle.

The mesh is rendered 5 times rotated around axis Z
for a radial-symmetry effect.

![DemoExtrude06Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-mesh-generators/images/DemoExtrude06Kt.webp)

[source code](src/jvmDemo/kotlin/DemoExtrude06.kt)

### DemoExtrudeHoles01

A shape with holes extruded with [buildMeshData]: its caps are faces with holes, one polygon each, its sides quads.
Drawn shaded with the outlines of its faces on top: the caps show their outlines and their holes, not a
triangulation.

Drag to orbit the camera.

![DemoExtrudeHoles01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-mesh-generators/images/DemoExtrudeHoles01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoExtrudeHoles01.kt)

### DemoIndexedMesh01

Meshes of [buildIndexedMesh]: a sphere, a box and a cylinder whose vertices are shared and whose quads are kept,
drawn from an [org.openrndr.extra.mesh.IndexedVertexBuffer] with a checkerboard of their texture coordinates and the
edges of their polygons on top. The box has a texture size, so the checkerboard has the same scale on every face. The edges show quads where [org.openrndr.extra.meshgenerators.buildTriangleMesh]
would have two triangles.

Drag to orbit the camera.

![DemoIndexedMesh01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-mesh-generators/images/DemoIndexedMesh01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoIndexedMesh01.kt)

### implicit/DemoImplicitTutorial01

Implicit surface tutorial 1: a field and its surface.

An implicit surface is given by a field: a function that gives a number for every place in space, below 0 inside,
above 0 outside; the surface is where it is 0. A signed distance field gives how far the place is from the surface,
negative inside. Here: a sphere and a box flowing into each other, and a ring through them.

[implicitMesh] makes a mesh of it within a box, in cells of a size. It asks the field at the corners of every cell,
puts a vertex in each cell the surface passes through, between the corners inside and those outside, and joins the
vertices of the cells around each edge of the grid that the surface crosses. That is surface nets; the normals come
from which way the field rises. [parallelSlices] lets it ask the field on all cores, for a field that can be asked
from several threads at once, as a plain function of the place is.

The mesh is cut open by a plane that goes from front to back with the mouse; on the plane the field itself: blue
inside, orange outside and seen through, a line every tenth, white where it is 0, along the cut of the mesh.

Drag to orbit, scroll to zoom.

![implicit-DemoImplicitTutorial01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-mesh-generators/images/implicit-DemoImplicitTutorial01Kt.webp)

[source code](src/jvmDemo/kotlin/implicit/DemoImplicitTutorial01.kt)

### implicit/DemoImplicitTutorial02

Implicit surface tutorial 2: shapes and how to join them.

[Sdf] has the signed distances of common shapes, each about the origin, of the place it is given. At the top, from
left to right: [Sdf.sphere], [Sdf.roundBox], [Sdf.cylinder], [Sdf.torus], [Sdf.cone] from one point to another,
tapering, and [Sdf.ellipsoid]. To put a shape elsewhere, move the place the other way: `Sdf.sphere(p - c, r)` is a
sphere about `c`.

Fields join by their values: the least of two is their union, the most their intersection, and the most of one and
minus the other the first less the second. Below, a box and a sphere by [Sdf.union], [Sdf.subtract] and
[Sdf.intersect]: those round where the two meet, over a width `k`, so that they flow into each other; from sharp at
the left to `k` = 0.3 as the mouse goes right.

Drag to orbit, scroll to zoom.

![implicit-DemoImplicitTutorial02Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-mesh-generators/images/implicit-DemoImplicitTutorial02Kt.webp)

[source code](src/jvmDemo/kotlin/implicit/DemoImplicitTutorial02.kt)

### implicit/DemoImplicitTutorial03

Implicit surface tutorial 3: changing the space.

A field is a function of the place, so changing the place before it is asked changes the shape. At the top left, a
box turned: the place turned back by the inverse of the transform, as a shape is moved by moving the place the other
way. At the top right, the same box twisted: each place turned about the upright axis by as much as it is high. At
the bottom left, spheres repeated: the place taken modulo the spacing, within a few cells, so that one sphere is
seen in each. At the bottom right, a sphere with its surface moved in and out by simplex noise of the place.
The mouse turns, twists, spreads and roughens them more.

Turning and moving keep a field a distance. Twisting, displacing and stretching do not: the value is no longer how
far the surface is, only which side of it the place is on and, near it, roughly how far. That is all [implicitMesh]
needs, as long as the surface does not fold through a cell between its corners; finer cells for steeper fields.

Drag to orbit, scroll to zoom.

![implicit-DemoImplicitTutorial03Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-mesh-generators/images/implicit-DemoImplicitTutorial03Kt.webp)

[source code](src/jvmDemo/kotlin/implicit/DemoImplicitTutorial03.kt)

### implicit/DemoImplicitTutorial04

Implicit surface tutorial 4: cells, edges and corners.

The size of the cells decides how much of the shape a mesh keeps: a vertex in each cell the surface passes through,
so half the size makes about four times as many. The mouse makes them larger to the right; the edges of the
triangles are drawn.

On the left, surface nets, as before: each vertex at the mean of where the surface crosses the edges of its cell,
which rounds off the edges and corners of the shape, a box with a hole through it and a hollow in its top, turned
off the grid. On the right with `sharp = true`, dual contouring: the field is asked again where the surface crosses
each edge, and which way it faces there, and each vertex put where it best fits the planes through those crossings,
so that it lands on an edge or a corner where there is one, whatever the cells. Its normals are creased, see
[creasedNormals]: faces that meet at more than `crease` degrees, 40 by default, are shaded apart. It asks the field
more often, and takes longer.

With `normals = false` neither makes normals, for when only the shape is wanted, to save or to measure.

Drag to orbit, scroll to zoom.

![implicit-DemoImplicitTutorial04Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-mesh-generators/images/implicit-DemoImplicitTutorial04Kt.webp)

[source code](src/jvmDemo/kotlin/implicit/DemoImplicitTutorial04.kt)

### implicit/DemoImplicitTutorial05

Implicit surface tutorial 5: distances on a grid.

Sometimes there is no field to ask, only distances at the points of a grid: from a scan, or from a mesh. A
[DistanceGrid] holds them, and its `at` reads them anywhere, mixed from the eight points about the place, so that it
is a field again. At the top, [signedDistanceGrid] gives the distances to a mesh, a model from a file, made smaller,
within a band about it; as a field it joins any other: here [Sdf.union] with a halo through the top of the head, rounded more as
the mouse goes right, meshed by [implicitMesh] in the cells of the grid. Beyond the grid, and beyond its
band, `at` gives no more than the band: the halo is kept within it. That is how meshes are joined, cut and
rounded by fields, and how a mesh with holes and crossing parts is made one closed surface.

Below, a box turned off the grid, its distances by [distanceGrid] on a coarse grid. On the left [implicitMesh] with
`sharp = true` of the grid read by `at`: between the points the distances are mixed, not those of the box, so the
planes it fits are off and the edges come out ragged. On the right [sdfDualContouring], which takes each distance
for a sphere the surface should touch and moves the vertices until it best does: sharp edges and corners from the
distances alone. It needs true distances; it is slower, so ask a field when there is one.

Drag to orbit, scroll to zoom.

![implicit-DemoImplicitTutorial05Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-mesh-generators/images/implicit-DemoImplicitTutorial05Kt.webp)

[source code](src/jvmDemo/kotlin/implicit/DemoImplicitTutorial05.kt)

### tangents/DemoTangents01

Tangent and bitangent vectors are used in shader programs for tangent space normal mapping / lighting
and certain forms of displacement mapping.

This demo shows:
- how to create a triangulated `MeshData`.
- how to estimate the tangents of this MeshData.
- How to use the tangent and bitangent attributes in GLSL code.

![tangents-DemoTangents01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-mesh-generators/images/tangents-DemoTangents01Kt.webp)

[source code](src/jvmDemo/kotlin/tangents/DemoTangents01.kt)
