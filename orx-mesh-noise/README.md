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

## Tutorial

Five demos that build on each other, on points on the surface of a mesh. Each explains itself in its comment at the
top.

1. [Points on a mesh](src/jvmDemo/kotlin/DemoMeshNoiseTutorial01.kt): `uniform()` and `hash()`, spread by area.
2. [What a point has of the mesh](src/jvmDemo/kotlin/DemoMeshNoiseTutorial02.kt): `uniformPoints()`, `Point` and `pose()`.
3. [Weighted points](src/jvmDemo/kotlin/DemoMeshNoiseTutorial03.kt): `nonuniform()` with a `WeightFunction`, by normals and by positions.
4. [Blue noise](src/jvmDemo/kotlin/DemoMeshNoiseTutorial04.kt): `blueNoise()` against `uniform()`, and `progressive`.
5. [Blue noise by a density](src/jvmDemo/kotlin/DemoMeshNoiseTutorial05.kt): `blueNoise()` with a `density` against `nonuniform()`, and `blueNoiseSamples()`.

<!-- __demos__ -->
## Demos
### DemoBlueNoiseStipple01

Stippling an image with blue noise by sample elimination: at the top left the image, then the same in black dots
twice, many where it is dark and few where it is light, none crowding another, made in two ways; each a square of
it about the cheetah, as large as it is. At the bottom right the whole image, smaller, the square drawn on it.

At the top right, by the order of [tiledBlueNoise], in which every first part of its positions is spread as blue
noise too. Laid over the image in tiles, the one of rank `i` of `n` is kept where the density the image asks for is
more than `i / n` of the most: where it asks for half, the first half of the positions are kept.

At the bottom left, by [org.openrndr.shape.Rectangle.blueNoise] with that density: the positions are thrown as many as it
says and kept apart by as much as there are of them there, so that they are spread evenly also where it changes, as
along the spots.

The density is that of dots which cover as much of the paper as the image is dark: dark by the luminance of its
light, linear, which is what the eye averages over the dots, the light and the dark of the image, but for a few,
stretched to the paper and to dots that just touch. Dots of blue noise hardly overlap, so that n of radius r in a
pixel cover n π r² of it. The darkness is first sharpened, so that the spots keep their edges, and then blurred by a
pixel or so, about as far as dots are apart where it is darkest, so that a single pixel does not decide where a dot
goes; and it is read between the pixels.

Matched so, the grass is nearly as dark as the spots of the cheetah, as it is in the light of the image. A contrast
curve, the darkness to a [contrast] power, lightens what is half dark more than what is darkest, so that the spots
stand out from the grass; at 1 the dots match the image.

![DemoBlueNoiseStipple01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-mesh-noise/images/DemoBlueNoiseStipple01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoBlueNoiseStipple01.kt)

### DemoMeshNoiseTutorial01

Mesh noise tutorial 1: points on a mesh.

[uniform] throws points at random over the surface of a mesh, spread by area: a triangle twice as large gets twice
as many, however finely the mesh is cut, so that they are as dense on the large flat faces of the head as on the
small ones of the ears and eyes. Polygons of four sides are cut in two triangles first. At the top the points come
from a [Random] of seed 0, so that they are the same on every run; how many there are goes with the mouse.

At the bottom [hash] makes them from hash functions instead: the same count, seed and `x` always give the same
points, without a [Random] to keep. Here `x` is the second, so that the points are thrown anew each second.

Both give all the points of a triangle together, one triangle after the other; shuffle them before taking the first
few. Drag to orbit, scroll to zoom.

![DemoMeshNoiseTutorial01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-mesh-noise/images/DemoMeshNoiseTutorial01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoMeshNoiseTutorial01.kt)

### DemoMeshNoiseTutorial02

Mesh noise tutorial 2: what a point has of the mesh.

[uniformPoints] gives a [Point] for each place, with what the mesh has at its corners mixed as much as the place is
of each: its texture coordinate, color, normal, tangent and bitangent, or null for what the mesh has not. Mixed,
those vectors are not of length 1.

With a normal, a tangent and a bitangent, [Point.pose] gives the transform that stands a thing on the surface, its z
axis along the normal. The model has normals in its file; [estimateNormals] makes them anew, smooth, and
[estimateTangents] makes tangents and bitangents from the texture coordinates. Each spike here is a cylinder posed so,
colored by the texture coordinate of its point, red across and green up the picture laid over the head; the mouse
makes them longer.

Drag to orbit, scroll to zoom.

![DemoMeshNoiseTutorial02Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-mesh-noise/images/DemoMeshNoiseTutorial02Kt.webp)

[source code](src/jvmDemo/kotlin/DemoMeshNoiseTutorial02.kt)

### DemoMeshNoiseTutorial03

Mesh noise tutorial 3: weighted points.

[nonuniform] takes a [WeightFunction], which gives a weight to each corner of each triangle from the vertex data of
the mesh, the triangle and which of its corners it is. A triangle gets points by its area times the sum of the
weights of its corners, and in a triangle they are pulled to its heavier corners.

At the top the weight is how much a corner faces a light, by its normal, from the right of the window round to the
left as the mouse goes across: the points gather on the lit side, as dots of paint would. The weights are kept above
0, as a corner of weight 0 gets no points at all. At the bottom it is by where a corner is, its height: the points
lie in bands across the head; the bands are as sharp as the triangles are small, for the weights are only had at the
corners and mixed between them.

Drag to orbit, scroll to zoom.

![DemoMeshNoiseTutorial03Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-mesh-noise/images/DemoMeshNoiseTutorial03Kt.webp)

[source code](src/jvmDemo/kotlin/DemoMeshNoiseTutorial03.kt)

### DemoMeshNoiseTutorial04

Mesh noise tutorial 4: blue noise.

Points thrown at random clump in places and leave gaps in others, at the top. [blueNoise] spreads them evenly, at
the bottom, none much nearer to another than the rest are, as a Poisson disk sample set is: it throws five times as
many at random and takes away the one most crowded by its neighbours, again and again, until as many are left as
are wanted. That is the weighted sample elimination of Cem Yuksel, 2015. Neighbours are found in space, not along
the surface, so that points near each other across the gap between the ears and the head keep each other off.

With `progressive = true` the points are in an order in which every first part of them is spread out as well, so
that the first n can be taken for any n: here as many as the mouse is to the right. The random ones are shuffled
first, as they come one triangle after another. The caption gives, for both, how near on average the nearest
neighbour of a point is and how near the two nearest are.

Drag to orbit, scroll to zoom.

![DemoMeshNoiseTutorial04Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-mesh-noise/images/DemoMeshNoiseTutorial04Kt.webp)

[source code](src/jvmDemo/kotlin/DemoMeshNoiseTutorial04.kt)

### DemoMeshNoiseTutorial05

Mesh noise tutorial 5: blue noise by a density.

[blueNoise] takes a `density` as well: how dense the points are at a place on the surface, relatively. Where it is
twice as high there are twice as many, nearer to each other by the square root of two, so that they are spread
evenly also where it changes. Here it is high in a spot that goes across the face with the mouse and low elsewhere.

At the top, for comparison, the same by [nonuniform], the density as the weight of each corner: as many points in
the spot, but clumped as random points are. At the bottom by [blueNoiseSamples], which gives for each point the
triangle it is on, where on it, its position and its normal, by which they are colored here; [blueNoisePoints]
gives all the mesh has at the point instead, as uniformPoints does.

The points are kept apart by at most four times as far as on average, so that where the density is less than a
sixteenth of that they are as many as it says, but less evenly spread. Drag to orbit, scroll to zoom.

![DemoMeshNoiseTutorial05Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-mesh-noise/images/DemoMeshNoiseTutorial05Kt.webp)

[source code](src/jvmDemo/kotlin/DemoMeshNoiseTutorial05.kt)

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
