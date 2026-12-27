# orx-mesh-noise

Generate random samples on the surface of a mesh: uniformly distributed with `uniform()`, or
evenly spread blue noise with `blueNoise()`, by weighted sample elimination (Yuksel 2015).
`Rectangle.blueNoise()` does the same in a rectangle, and `tiledBlueNoise()` makes tileable 2D blue noise.
On a mesh and in a rectangle a `density` function makes them denser where it is higher, kept apart by as
much as there are of them there, as for stippling an image.

The points are spread by surface area: a triangle twice as large receives twice as many points,
however the mesh is tessellated. Use them to scatter objects over a model, such as hair, grass,
spikes or particles, or to place them where a weight function says, for example on the
lit side of a model.

The meshes are `IMeshData` from [orx-mesh](../orx-mesh/), loaded from an OBJ file with
[orx-obj-loader](../orx-obj-loader/) or generated with [orx-mesh-generators](../orx-mesh-generators/).
Polygons with more than three sides are triangulated first.

## Usage

### Uniform points

`uniform` returns positions on the surface:

```kotlin
val mesh = loadOBJMeshData(File("data/model.obj")).toMeshData()
val points: List<Vector3> = mesh.uniform(1000, Random(0))

extend {
    for (point in points) {
        drawer.isolated {
            drawer.translate(point)
            drawer.vertexBuffer(sphere, DrawPrimitive.TRIANGLES)
        }
    }
}
```

Pass a seeded `Random` to get the same points on every run.

`uniformPoints` returns `Point`s instead, which carry the attributes of the mesh interpolated at
each position: `textureCoord`, `color`, `normal`, `tangent` and `bitangent`. An attribute is `null`
when the mesh does not have it, and the interpolated vectors are not normalized.

With normals, tangents and bitangents, `Point.pose()` gives a transform that places an object on the
surface, its z-axis along the normal. The mesh needs those attributes first, which
`estimateNormals` and `estimateTangents` from orx-mesh-generators can add:

```kotlin
val mesh = loadOBJMeshData(File("data/model.obj")).toMeshData()
    .triangulate()
    .estimateNormals()
    .estimateTangents()

val poses = mesh.uniformPoints(10000, Random(0)).map { it.pose() }

extend {
    for (pose in poses) {
        drawer.isolated {
            drawer.model = pose
            drawer.vertexBuffer(cylinder, DrawPrimitive.TRIANGLES)
        }
    }
}
```

`hash(count, seed, x)` generates positions from hash functions instead of a `Random`. The same
arguments always give the same points. Changing `count` or `x` gives a new set of points rather
than adding to or moving the previous ones.

### Weighted points

`nonuniform` and `nonuniformPoints` take a `WeightFunction` that returns a weight for each corner of
each triangle. A triangle receives points in proportion to its area times the sum of its corner
weights, and inside a triangle the points are pulled towards its heavier corners.

This places most points on the side of a model that faces a direction:

```kotlin
val mesh = loadOBJMeshData(File("data/model.obj")).toMeshData().estimateNormals()
val light = Vector3(1.0, 1.0, 1.0).normalized

val points = mesh.nonuniform(10000, Random(0)) { vertexData, polygon, vertexIndex ->
    val normal = vertexData.normals[polygon.normals[vertexIndex]]
    normal.dot(light).coerceIn(0.1, 1.0).pow(2.0)
}
```

Weights must not be negative. Keep them above 0 as well: inside a triangle, a corner with weight 0
gets no points, so with weights 1, 0 and 0 all of the triangle's points land on the first corner.
When all weights are 0 the result is empty. `identityWeightFunction` gives every corner a weight
of 1, the same as `uniform`.

### Low-discrepancy sequences

Random points clump and leave gaps. `nonuniformHammersley` and `nonuniformRSeq` place points inside
their triangles with the Hammersley or R2 low-discrepancy sequence, from orx-noise, which spreads
them more evenly. Which triangle a point lands on is still decided by `random`, so the difference is
largest on meshes with few, large triangles.

```kotlin
val points = mesh.nonuniformRSeq(1000, shuffle = false, weightFunction = identityWeightFunction)
```

With `shuffle = false`, each triangle receives a consecutive run of the sequence. Runs of the R2
sequence are well spread; runs of the Hammersley sequence are not, so keep the default
`shuffle = true` for `nonuniformHammersley`.

### Custom sampling

All the functions above call `nonuniformEx`, which takes the values to sample with directly:

```kotlin
fun <T> IMeshData.nonuniformEx(
    randomValuesUnsorted: List<Double>,   // one per point, in [0, 1): picks the triangle
    randomPoints: List<Vector2>,          // one per point, in [0, 1)²: picks the place in the triangle
    weightFunction: WeightFunction,
    sampleFunction: (IIndexedPolygon, IVertexData, Barycentric) -> T
): List<T>
```

`sampleFunction` turns a triangle and barycentric coordinates into a result. `positionSampleFunction`
returns the position and `pointSampleFunction` the `Point`; a custom one can return anything, such
as the triangle itself or an attribute only:

```kotlin
// points from the Hammersley sequence, with their attributes
val count = 1000
val points = mesh.nonuniformEx(
    List(count) { Random.nextDouble() },
    List(count) { hammersley2D(it, count) }.shuffled(),
    identityWeightFunction,
    pointSampleFunction
)
```

`uniformBarycentric(u, v)` turns two values in [0, 1) into barycentric coordinates spread evenly
over a triangle, `hashBarycentric(seed, x)` does the same from a hash, and `weightBarycentric`
applies corner weights to barycentric coordinates.

### Things to keep in mind

* The results come grouped by triangle, in the order of the mesh's polygons, not in random
  order. Shuffle them before taking the first `n` or revealing them one by one.
* Each call triangulates the mesh and measures every triangle. Generate the points once rather
  than every frame, unless the mesh or the weights change.

<!-- __demos__ -->
## Demos
### DemoMeshNoise01

This demo creates a 3D visualization program using the OPENRNDR framework.
It demonstrates loading an OBJ model, generating uniform points on the surface
of the mesh, and rendering these points as small spheres using a custom shader.

The following key processes are performed:
- Loading mesh data from an OBJ file.
- Generating a list of uniformly distributed points on the mesh surface.
- Rendering the generated points with small spheres.
- Using an "Orbital" extension for interactive camera control.
- Applying a shader effect to visualize surface normals.

The application runs with a window size of 720x720 pixels and positions the camera
in front of the scene using the "Orbital" extension.

![DemoMeshNoise01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-mesh-noise/images/DemoMeshNoise01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoMeshNoise01.kt)

### DemoMeshNoise02

Demonstrate uniform point on mesh generation using hash functions

![DemoMeshNoise02Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-mesh-noise/images/DemoMeshNoise02Kt.webp)

[source code](src/jvmDemo/kotlin/DemoMeshNoise02.kt)

### DemoMeshNoise03

This demo loads a 3D model from an OBJ file, processes the mesh data to estimate normals and tangents, and generates
a set of uniformly distributed pose points. These pose points determine the transformations applied to individual
objects rendered in the viewport.

It extends the rendering with an orbital camera for navigation and shaders for custom visual
effects. Cylinders represent transformed objects, with their scale animations based on time-dependent
trigonometric functions.

![DemoMeshNoise03Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-mesh-noise/images/DemoMeshNoise03Kt.webp)

[source code](src/jvmDemo/kotlin/DemoMeshNoise03.kt)

### DemoNonUniformMeshNoise01

The program demonstrates the loading of a 3D model, estimating its normals,
sampling points based on non-uniform distribution, and rendering points as spheres.

Key functionalities include:
- Loading a 3D model from an OBJ file.
- Estimating per-vertex normals for the mesh.
- Generating and rendering a sphere mesh for sampled points.
- Using a lighting direction vector to bias the point sampling distribution.
- Extending the program with an orbital camera for interactive navigation.
- Applying shading to simulate lighting effects based on vertex normals.

The rendering of spheres is performed by iterating over the sampled points and isolating each in the transformation matrix.
This setup allows customization for complex rendering pipelines.

![DemoNonUniformMeshNoise01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-mesh-noise/images/DemoNonUniformMeshNoise01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoNonUniformMeshNoise01.kt)
