# orx-obj-loader

Reads and writes Wavefront OBJ files, the plain-text 3D mesh format that many 3D programs
can import and export.

## Loading

The quickest way to get a model on screen is to load it straight into a vertex buffer:

```kotlin
val mesh = loadOBJasVertexBuffer("data/models/suzanne.obj")

extend {
    drawer.vertexBuffer(mesh, DrawPrimitive.TRIANGLES)
}
```

The argument can be a file path or a URL. Faces with more than three corners are split into
triangles, even when they are concave or not flat.

The size of loaded models vary. A 3D camera can help explore the model from various angles and distances.
[DemoObjLoader01](#demoobjloader01) sets up a perspective projection and depth testing by hand, and
[DemoWireframe01](#demowireframe01) uses `Orbital` from [orx-camera](../orx-camera/).

The buffer has `position`, `normal`, `texCoord0` and `color` attributes, so a shade style can read
them as `va_normal`, `va_texCoord0` and `va_color`. Colors come from `v` lines that list RGB or
RGBA values after the position, a common extension to OBJ. Whatever the file leaves out gets a
default. Faces without normals get a flat normal, texture coordinates are zero and colors are white.
DemoObjLoader01 uses `va_normal` for simple lighting.

### Mesh data

To work with a model on the CPU before drawing it, or to get at its groups, load it as
a `CompoundMeshData`, a type defined in [orx-mesh](../orx-mesh/):

```kotlin
val compound = loadOBJMeshData(File("data/models/suzanne.obj"))
```

Every group (a `g` line) in the file becomes a named mesh in `compound.compounds`. Faces that come
before the first group go into one called `no-name`. A mesh only holds its faces, which point into
one `VertexData` with the positions, normals, texture coordinates and colors of the whole file.
`toMeshData()` puts the faces of all groups together in a single mesh. Each face keeps the number of
its group, in the order the names first appear, as its `group`, so the groups stay apart.
From there orx-mesh can triangulate, weld or measure the mesh, and `wireframe()` gives you its
edges, as in DemoWireframe01. `compound.toVertexBuffer()` returns the same buffer
`loadOBJasVertexBuffer` would have.

There are a few other loaders:

 - `loadOBJ(fileOrUrl)` returns a map from group name to triangles. These are `IPolygon`s, which
   hold the values of their own corners rather than indices.
 - `loadOBJEx(url)` loads mesh data from a URL.
 - `readObjMeshData(lines)` parses OBJ text you already have.

Loading from a file or URL only works on the JVM. On other platforms, fetch the text yourself and
pass its lines to `readObjMeshData`, `loadOBJ` or `loadOBJasVertexBuffer`.

## Saving

There's a writer for mesh data (`CompoundMeshData`) and one for vertex buffers.

`toObj()` turns mesh data into OBJ text, which you can then write to a file.
[DemoObjCompoundRW01](#demoobjcompoundrw01) shows the start of it on screen.

```kotlin
File("data/models/exported.obj").writeText(compound.toObj())
```

Positions, normals, texture coordinates and groups are written as they are. Each mesh of a `CompoundMeshData`
gets a `g` line, and a single mesh a `g` line for each group of its polygons. Two things are not
standard OBJ. Vertex colors are appended to the `v` lines as four numbers (RGBA), and tangents and
bitangents, if the mesh has them, are appended to the `vn` lines. Pass
`allowNonStandardBehavior = false` to leave out the tangents. The colors are written either way.
The reader here understands both, but other programs may ignore them or refuse the file.

`saveOBJ(path)` writes a vertex buffer to a file, here a sphere made with
[orx-mesh-generators](../orx-mesh-generators/):

```kotlin
val sphere = buildTriangleMesh {
    sphere(32, 32, 1.0)
}
sphere.saveOBJ("data/models/sphere.obj")
```

It reads the buffer back from the GPU and writes its `position`, `normal` and `texCoord0` values,
each distinct value once. Every three vertices become a face, so the buffer should hold a plain
list of triangles, the kind you draw with `DrawPrimitive.TRIANGLES`.
[DemoObjSaver02](#demoobjsaver02) saves a whole grid of spheres this way.

### Things to keep in mind

* Materials aren't supported. The reader skips `mtllib` and `usemtl` lines, so textures have to be
  loaded and applied separately. Objects (`o`) and smoothing groups (`s`) are skipped too.
* Faces must use positive indices. Negative ones, which count back from the last vertex, aren't
  supported.

<!-- __demos__ -->
## Demos
### DemoObjCompoundRW01

This program loads an OBJ mesh as a CompoundMeshData and demonstrates
how to convert it to a OBJ String representation, then
draws the beginning of this String on the program window.

![DemoObjCompoundRW01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-obj-loader/images/DemoObjCompoundRW01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoObjCompoundRW01.kt)

### DemoObjLoader01

Demonstrates how to load a `.obj` file as a `VertexBuffer`.

The `loadOBJasVertexBuffer()` function expects the path to the `.obj` file as an argument.


![DemoObjLoader01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-obj-loader/images/DemoObjLoader01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoObjLoader01.kt)

### DemoObjSaver01

Demonstrates how to save a `VertexBuffer` as an `.obj` file using the
`VertexBuffer.saveOBJ()` method.

The program loads an existing OBJ file, then saves it with a new file name.

![DemoObjSaver01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-obj-loader/images/DemoObjSaver01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoObjSaver01.kt)

### DemoObjSaver02

Demonstrates saving a `VertexBuffer` generated via code as an OBJ file.

This file can be loaded in a 3D modelling / rendering program.


![DemoObjSaver02Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-obj-loader/images/DemoObjSaver02Kt.webp)

[source code](src/jvmDemo/kotlin/DemoObjSaver02.kt)

### DemoWireframe01

Demonstrates two approaches for loading an OBJ file: as a `VertexBuffer` and as `CompoundMeshData`.

A `CompoundMeshData` object contains vertices, texture coordinates, colors, normals, tangents, and bitangents,
alongside their associated face indices, grouped into meshes.

In this demo `CompoundMeshData.wireframe()` is called to generate a wireframe representation of the loaded mesh.

When rendering the wireframe, a shade style is used to displace the lines slightly towards the camera, to ensure
the lines do not end up occluded by the mesh rendered as triangles.

Finally, the `sub` method is called on the `Path3D` instances to draw only parts of the wireframe, creating
an animated effect.

![DemoWireframe01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-obj-loader/images/DemoWireframe01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoWireframe01.kt)
