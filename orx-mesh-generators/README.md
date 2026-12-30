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

### tangents/DemoTangents01

Tangent and bitangent vectors are used in shader programs for tangent space normal mapping / lighting
and certain forms of displacement mapping.

This demo shows:
- how to create a triangulated `MeshData`.
- how to estimate the tangents of this MeshData.
- How to use the tangent and bitangent attributes in GLSL code.

![tangents-DemoTangents01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-mesh-generators/images/tangents-DemoTangents01Kt.webp)

[source code](src/jvmDemo/kotlin/tangents/DemoTangents01.kt)
