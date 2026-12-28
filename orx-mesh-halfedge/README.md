# orx-mesh-halfedge

A half-edge mesh that knows what is next to what, for modelling: `HalfEdgeMesh`, in flat arrays of numbers, with
the twin of each half-edge the number next to it, half-edges round the rims of open surfaces, and faces with holes
as one loop over bridges.

- Made of polygons with `HalfEdgeMesh.of()` and `ofLoops()`, of a mesh of orx-mesh with `toHalfEdgeMesh()`,
  welded at the same place or within a distance and turned to go round one way, and made one again with
  `toMeshData()`: faces with holes as polygons with holes, normals smooth or creased, groups as the groups of
  polygons and layers as named attributes, both ways.
- Euler operators: `splitVertex()` and `collapseEdge()`, `splitFace()` and `joinFaces()`, and `splitEdge()`,
  `flipEdge()`, `mergeVertices()` and `mergeByDistance()`.
- Going round: `loop()`, `outgoing()`, `faceLoops()`, `edgeLoop()`, `edgeRing()`, `faceLoop()` and selections that
  grow, shrink and fall apart into islands.
- Triangles and quads: `triangulate()`, `beautify()`, `quadrangulate()`.
- Questions: `area()`, `volume()`, `isClosed()`, `rims()`, `islands()`, `genus()`, `raycast()`, `nearest()`,
  curvature, and the shortest ways along edges with `distances()` and `path()`.
- Mending: `orientedPolygons()`, `flip()`, `faceOut()`, `removeDegenerate()`.
- Modelling: `extrude()`, `inset()`, `poke()`, `bevelEdges()`, `chamferEdges()`, `chamferVertices()`, `bridge()`,
  `bridgeFaces()`, `fillHole()`, `loopCut()`, `slide()`, `spin()`, `dissolveEdges()`, `dissolveFlat()`, `rip()`,
  `weldRims()` and faces cut out of faces with `cutFace()`.
- Subdividing: Catmull-Clark with creases by `subdivide()`, Loop by `subdivideLoop()`, `subdivideSqrt3()` and
  `dooSabin()`; `simplify()` and `remesh()` the other way.
- Cutting: `slice()`, `split()`, `knife()`, `stamp()`, `grooves()`, `plates()`, and `trimmedUnder()` for open
  surfaces. `union()`, `subtract()` and `intersect()` go through the constructive solid geometry of orx-mesh,
  `toSolid()` and `HalfEdgeMesh.ofSolid()`, which keep the groups, texture coordinates, colors and layers.
- Deforming: `smooth()`, `smoothImplicit()`, `relax()`, `offset()`, `displace()`, `twist()`, `bend()`, `taper()`,
  a `Lattice`, `shrinkwrap()` and `deformRigid()`.
- Building: `solidified()`, `mirrored()`, `symmetrized()`, `kaleidoscope()`, `dual()`, `wireframe()`, `struts()`,
  `joints()`, `convexHull()`, `geodesic()`, `HalfEdgeMesh.spun()`, `loft()`, `sweep()`, Coons `patches()` and
  `beveled()` outlines by a `BevelProfile`.
- Texture coordinates: `unwrap()` by seams, `unwrapPlanar()`, `unwrapBox()`, `unwrapSphere()`, `unwrapCylinder()`,
  `relaxTexCoords()`.
- A `SurfaceIndex` of boxes for many questions at once: `index()`, `contains()`, `selfIntersections()`; and the
  text of obj files with `toObj()` and `HalfEdgeMesh.ofObj()`.
- Flat meshes, in the plane of x and y: made of a `Shape` with its holes by `HalfEdgeMesh.ofShape()`, through the
  constrained Delaunay triangulation of orx-triangulation and to a size by `remesh()`, or of points by `ofPoints()`;
  given back as contours with `faceContours()`, `rimShape()` and `edgeSegments()`; a `FlatIndex` for what is where,
  `cut()` along lines, `clip()` to shapes, `overlay()`, `flatUnion()`, `flatSubtract()` and `flatIntersect()`,
  Voronoi cells by `flatDual()`, `warpByCage()` by mean value coordinates, `flatWireframe()`, `flatStruts()` and
  `flatJoints()`, and `toFlatTriangles()` for the drawer.

## Tutorial

Ten demos that build on each other, on using and modelling with half-edge meshes in 3D. Each explains itself in its
comment at the top.

1. [Making a mesh](src/jvmDemo/kotlin/DemoHalfEdgeTutorial01.kt): `HalfEdgeMesh.of()`, `toHalfEdgeMesh()` and `toMeshData()`.
2. [Getting around](src/jvmDemo/kotlin/DemoHalfEdgeTutorial02.kt): half-edges, `twin`, `next`, `faceEdges()` and `outgoing()`, and picking with `index()`.
3. [Euler operators](src/jvmDemo/kotlin/DemoHalfEdgeTutorial03.kt): `splitEdge()`, `splitFace()` and `poke()`.
4. [Selections and loops](src/jvmDemo/kotlin/DemoHalfEdgeTutorial04.kt): `selectFaces()`, `grown()`, `outline()`, `edgeLoop()`, `edgeRing()` and `faceLoop()`.
5. [Extrude and inset](src/jvmDemo/kotlin/DemoHalfEdgeTutorial05.kt): faces on their own and as a region.
6. [Loop cuts, slides and bevels](src/jvmDemo/kotlin/DemoHalfEdgeTutorial06.kt): `loopCut()`, `slide()` and `bevelEdges()`.
7. [Subdivision and creases](src/jvmDemo/kotlin/DemoHalfEdgeTutorial07.kt): `subdivide()` with sharp and semi-sharp edges.
8. [Deforming](src/jvmDemo/kotlin/DemoHalfEdgeTutorial08.kt): `twist()`, `bend()`, `taper()`, `displace()` and `smooth()`.
9. [Surfaces from curves](src/jvmDemo/kotlin/DemoHalfEdgeTutorial09.kt): `spun()`, `solidified()`, `sweep()` and `loft()`.
10. [Booleans and slices](src/jvmDemo/kotlin/DemoHalfEdgeTutorial10.kt): `union()`, `subtract()`, `intersect()` and `slice()`.

## Flat tutorial

Five demos on flat meshes, in the plane of x and y: what only makes sense in two dimensions. All else in the tutorial
above works on them as well.

1. [Making a flat mesh](src/jvmDemo/kotlin/DemoHalfEdgeFlatTutorial01.kt): `HalfEdgeMesh.ofFlat()`, `ofPoints()` and `ofShape()`, with and without a size.
2. [What is where](src/jvmDemo/kotlin/DemoHalfEdgeFlatTutorial02.kt): `flatIndex()`, `placeOf()` and `FlatPlace`, `flatArea()` and `rims()`.
3. [Cutting and combining](src/jvmDemo/kotlin/DemoHalfEdgeFlatTutorial03.kt): `cut()`, `clip()`, `overlay()`, `flatUnion()`, `flatSubtract()` and `flatIntersect()`.
4. [Cells and bars](src/jvmDemo/kotlin/DemoHalfEdgeFlatTutorial04.kt): `flatDual()`, Voronoi cells, and `flatWireframe()`.
5. [Bending](src/jvmDemo/kotlin/DemoHalfEdgeFlatTutorial05.kt): `warpByCage()`, `deformRigid()` and `toFlatTriangles()` with a texture.
