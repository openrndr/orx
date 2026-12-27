# orx-mesh-halfedge

A half-edge mesh that knows what is next to what, for modelling: `HalfEdgeMesh`, in flat arrays of numbers, with
the twin of each half-edge the number next to it, half-edges round the rims of open surfaces, and faces with holes
as one loop over bridges.

- Made of polygons with `HalfEdgeMesh.of()` and `ofLoops()`, of a mesh of orx-mesh with `toHalfEdgeMesh()`,
  welded at the same place or within a distance and turned to go round one way, and made one again with
  `toMeshData()`: faces with holes as polygons with holes, normals smooth or creased.
- Euler operators: `splitVertex()` and `collapseEdge()`, `splitFace()` and `joinFaces()`, and `splitEdge()`,
  `flipEdge()`, `mergeVertices()` and `mergeByDistance()`.
- Going round: `loop()`, `outgoing()`, `faceLoops()`, `edgeLoop()`, `edgeRing()`, `faceLoop()` and selections that
  grow, shrink and fall apart into islands.
- Triangles and quads: `triangulate()`, `beautify()`, `quadrangulate()`.
- Questions: `area()`, `volume()`, `isClosed()`, `rims()`, `islands()`, `genus()`, `raycast()`, `nearest()`,
  curvature, and the shortest ways along edges with `distances()` and `path()`.
- Mending: `orientedPolygons()`, `flip()`, `faceOut()`, `removeDegenerate()`.

The result of constructive solid geometry in orx-mesh is made a closed half-edge mesh by
`solid.toClosedMeshData().toHalfEdgeMesh()`.
