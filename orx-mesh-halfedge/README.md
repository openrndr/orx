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
<!-- __demos__ -->
## Demos
### DemoHalfEdgeFlatTutorial01

Flat half-edge tutorial 1: making a flat mesh.

A flat mesh is a [HalfEdgeMesh] like any other, its vertices in the plane of x and y, its faces going round so that
their area is above 0. All that the 3D tutorial does with a mesh works on it as well; what is here is what only makes
sense in two dimensions. It can be made in three ways.

At the top left [HalfEdgeMesh.ofFlat] takes points and the polygons between them, by hand: a house of four squares
and two triangles. At the top right [HalfEdgeMesh.ofPoints] takes only points, and joins them in triangles as far as
their hull, by the triangulation of Delaunay.

Below, [HalfEdgeMesh.ofShape] fills a shape with its holes with triangles, its curves cut in straight pieces. On its
own, at the bottom left, that makes as few triangles as it can, long and thin. Given a `size`, at the bottom right,
it makes them all much alike, their edges about that long, smaller as the mouse goes to the right.

To draw one, [faceContours] gives each face as a contour, and [rimShape] the whole as a shape.

![DemoHalfEdgeFlatTutorial01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-mesh-halfedge/images/DemoHalfEdgeFlatTutorial01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoHalfEdgeFlatTutorial01.kt)

### DemoHalfEdgeFlatTutorial02

Flat half-edge tutorial 2: what is where.

In a flat mesh the question is often which face is at a place. A [FlatIndex], made by [flatIndex], answers it fast:
it cuts the faces into triangles and keeps them in the cells of a grid. Its [FlatIndex.placeOf] gives a [FlatPlace]:
the face the place is in, red, and three corners of that face with how much the place is of each, yellow, the
larger the more. These weights add up to 1, so anything the corners have, where they are, their texture
coordinates, their colors, is had at the place by them.

Getting around is as in 3D: the faces across the edges of the face, pink, are those of the twins of its half-edges.
The half-edges of the [rims] have no face; there are two rims here, the outline and that of the hole. The triangles
are made of Delaunay with [beautify], as even as the points allow.

Move the mouse over the mesh.

![DemoHalfEdgeFlatTutorial02Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-mesh-halfedge/images/DemoHalfEdgeFlatTutorial02Kt.webp)

[source code](src/jvmDemo/kotlin/DemoHalfEdgeFlatTutorial02.kt)

### DemoHalfEdgeFlatTutorial03

Flat half-edge tutorial 3: cutting and combining.

At the top, from left to right: [cut] takes a mesh of squares apart along a line through it, the edges it makes in
red, turning with the mouse; [clip] cuts it along the outline of a shape, a circle as large as the mouse is to the
right, and takes away the faces outside; [overlay] cuts it along every edge of another mesh, a disc of triangles,
so that each face is wholly in the disc, pink, or wholly out of it.

Below, the same squares and disc as solids, the disc going from left to right with the mouse: [flatUnion] makes
them one, the squares cut along the edges of the disc where it lies over them and what of the disc is outside them,
of group 1, pink; [flatSubtract] takes the disc out of the squares; and [flatIntersect] keeps what of the squares
is under the disc. Along where the two meet, their faces share vertices,
so what comes out hangs together as a mesh.

![DemoHalfEdgeFlatTutorial03Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-mesh-halfedge/images/DemoHalfEdgeFlatTutorial03Kt.webp)

[source code](src/jvmDemo/kotlin/DemoHalfEdgeFlatTutorial03.kt)

### DemoHalfEdgeFlatTutorial04

Flat half-edge tutorial 4: cells and bars.

A mesh of triangles, at the top left, made of Delaunay by [beautify]. Its dual, [flatDual], has a cell for each of
its vertices: at the top right round the middles of the triangles about it, and at the bottom left, with
`circumcentres`, round the middles of the circles through their corners, which makes them the cells of Voronoi,
each what is nearer its vertex than any other. Both fill the shape to its rim.

At the bottom right [flatWireframe] makes bars of the edges, as wide as the mouse is to the right: a flat mesh of a
quad along each edge and a face where bars meet, the joints, of group 1, pink. For bars that are to be bent
afterwards, [flatStruts] makes each one apart, and [flatJoints] a polygon about each vertex.

![DemoHalfEdgeFlatTutorial04Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-mesh-halfedge/images/DemoHalfEdgeFlatTutorial04Kt.webp)

[source code](src/jvmDemo/kotlin/DemoHalfEdgeFlatTutorial04.kt)

### DemoHalfEdgeFlatTutorial05

Flat half-edge tutorial 5: bending.

A flat mesh made by [HalfEdgeMesh.ofFlat] or [HalfEdgeMesh.ofShape] has texture coordinates from 0 to 1 across it,
so that a picture laid over it stays on it as it is bent. [toFlatTriangles] gives it to the drawer as triangles, with
those coordinates and the colors of its vertices; here a shade style draws a checkerboard by them.

On the left [warpByCage] bends a grid by a cage about it, black: each vertex is so much of each corner of the cage,
by mean value coordinates, and goes to where it is as much of the corners as they are moved. The mouse moves the
corners in and out in turns.

On the right [deformRigid] bends a bar of triangles as stiffly as it can: the vertices at its left end are held
where they are, those at its right end turned up or down with the mouse, and all others go where every triangle is
turned but as little stretched as can be. Neither turns a face over; [flippedFaces] would give those that were.

![DemoHalfEdgeFlatTutorial05Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-mesh-halfedge/images/DemoHalfEdgeFlatTutorial05Kt.webp)

[source code](src/jvmDemo/kotlin/DemoHalfEdgeFlatTutorial05.kt)

### DemoHalfEdgeTutorial01

Half-edge tutorial 1: making a mesh.

A [HalfEdgeMesh] is made of positions and polygons. Each polygon is the list of its corners, by number, going round
counter-clockwise as seen from outside. On the left is a cube made by hand with [HalfEdgeMesh.of]: eight corners and
six squares. Two squares that use the same two corners are joined along that edge, so the cube is closed: every
edge has a face on both sides.

On the right is a sphere from orx-mesh-generators, turned into a half-edge mesh with [toHalfEdgeMesh]. A generated
mesh keeps separate vertices at one place for its normals and texture coordinates. toHalfEdgeMesh welds them so
that the faces are joined, here those within a millionth of each other, as the corners at the poles only nearly meet.

A half-edge mesh has no normals, because they follow from its shape. [toMeshData] makes them: smooth, as on the
sphere, or sharp where two faces meet at more than a crease angle, as on the cube. It returns a mesh of orx-mesh to
make a vertex buffer of. The counts at the top show that vertices minus edges plus faces is 2 for both, as for any
closed surface without holes through it.

Drag to orbit, scroll to zoom.

![DemoHalfEdgeTutorial01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-mesh-halfedge/images/DemoHalfEdgeTutorial01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoHalfEdgeTutorial01.kt)

### DemoHalfEdgeTutorial02

Half-edge tutorial 2: getting around.

Every edge of a [HalfEdgeMesh] is two half-edges, one going each way. A half-edge is a number, and its twin, the
other half of its edge, is the number next to it: [HalfEdgeMesh.twin]. For each half-edge the mesh keeps the vertex
it leaves, `origin`, the face on its left, `face`, and the half-edge after it round that face, `next`. With these
you can get from any vertex, edge or face to everything next to it.

Move the mouse over the mesh. The face under it is red. Its half-edges are the black arrows, found by following
`next` round the face, [HalfEdgeMesh.faceEdges]. The twin of each arrow, white, lies in the face across that edge,
pink, and goes the other way. The faces round the corner nearest the mouse are yellow: the faces of the half-edges
that leave that vertex, [HalfEdgeMesh.outgoing]. The face under the mouse is found with an [index] of the mesh, which
casts the line from the camera through the mouse.

Drag to orbit, scroll to zoom.

![DemoHalfEdgeTutorial02Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-mesh-halfedge/images/DemoHalfEdgeTutorial02Kt.webp)

[source code](src/jvmDemo/kotlin/DemoHalfEdgeTutorial02.kt)

### DemoHalfEdgeTutorial03

Half-edge tutorial 3: Euler operators.

A mesh is changed by a few small operations that always leave a sound mesh behind, the Euler operators.
[HalfEdgeMesh.splitEdge] puts a new vertex on an edge. [HalfEdgeMesh.splitFace] cuts a face in two with a new edge
between two of its corners. [HalfEdgeMesh.splitVertex] makes a vertex two, with an edge between them.
[HalfEdgeMesh.collapseEdge] and [HalfEdgeMesh.joinFaces] undo these. Everything else, extruding, bevelling,
subdividing, is built from them.

Three cubes. The middle one gets a roof with a ridge: two of the edges of its top split, the top split in two
between the new vertices, and those two moved up. The right one gets a pointed roof with [poke], which is a
splitVertex into the top and a splitFace from the new vertex to every other corner; then the new vertex is moved up.
The counts at the top show that each operation changes vertices, edges and faces so that V - E + F stays 2.

Move the mouse to the right to raise the roofs. Drag to orbit, scroll to zoom.

![DemoHalfEdgeTutorial03Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-mesh-halfedge/images/DemoHalfEdgeTutorial03Kt.webp)

[source code](src/jvmDemo/kotlin/DemoHalfEdgeTutorial03.kt)

### DemoHalfEdgeTutorial04

Half-edge tutorial 4: selections and loops.

Most modelling works on part of a mesh. A [Selection] is a set of vertex, edge or face numbers that knows its mesh,
so it can grow, shrink, find its outline, or give the vertices of its faces. Pass it to anything that takes numbers.

On the left, [selectFaces] picks the faces that face up, red, and [Selection.grown] adds the faces next to them,
once for each step the mouse is to the right, pink. Its [Selection.outline] is drawn in black.

On a mesh of quads the half-edges also lead along rows. On the right, the [edgeLoop] of an edge, black, goes on
straight through every vertex with four edges, here all round the ball. The [edgeRing] of an edge goes sideways
across quads, and [faceLoop] gives the quads it crosses: a band, pink and yellow. The mouse moves the pink band up.
Loops and rings go on until they come round, or stop at a vertex with other than four edges, such as the corners of
the cube the ball was made of.

Drag to orbit, scroll to zoom.

![DemoHalfEdgeTutorial04Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-mesh-halfedge/images/DemoHalfEdgeTutorial04Kt.webp)

[source code](src/jvmDemo/kotlin/DemoHalfEdgeTutorial04.kt)

### DemoHalfEdgeTutorial05

Half-edge tutorial 5: extrude and inset.

[extrude] moves faces out and builds walls between them and the faces they were joined to. Which faces are moved
together matters. On the left each face of the top is extruded on its own, each by a height of its own: a wall
goes round every one of them. In the middle the same faces are extruded together, as one region: they stay joined,
and the walls go round the outside only.

[inset] makes a face smaller within itself, with a ring of quads between it and where its edges were. On the right
every face of the cube is inset, the rings yellow, and then extruded inwards, by a distance under nothing, which
leaves a pocket in each. The moved faces are red and the walls pink.

Move the mouse to the right to extrude further. Drag to orbit, scroll to zoom.

![DemoHalfEdgeTutorial05Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-mesh-halfedge/images/DemoHalfEdgeTutorial05Kt.webp)

[source code](src/jvmDemo/kotlin/DemoHalfEdgeTutorial05.kt)

### DemoHalfEdgeTutorial06

Half-edge tutorial 6: loop cuts, slides and bevels.

[loopCut] cuts across every quad of an edge ring, adding a new edge loop. On the left a box gets two loops round it,
drawn in black, and [slide] moves the upper one along the edges that go off it, down towards the other loop or up
towards the top, as the mouse moves from left to right. Loops like these give later steps, as subdivision, more to
hold on to.

[bevelEdges] replaces edges by faces of their own, and the vertices where they meet by faces too. In the middle all
edges of a box are bevelled, as wide as the mouse is to the right. On the right only its four upright edges are,
each in four segments, which rounds them; the faces of the bevel are pink, those at the vertices red.

Drag to orbit, scroll to zoom.

![DemoHalfEdgeTutorial06Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-mesh-halfedge/images/DemoHalfEdgeTutorial06Kt.webp)

[source code](src/jvmDemo/kotlin/DemoHalfEdgeTutorial06.kt)

### DemoHalfEdgeTutorial07

Half-edge tutorial 7: subdivision and creases.

A few faces can stand for a smooth surface. On the left is such a cage: a box with its top inset and extruded up,
and one side extruded out. [subdivide] makes every face of n sides n quads and moves the vertices to where the
surface of Catmull and Clark has them; three times over, it gives the smooth shape in the middle, the cage drawn
over it in black.

Edges can be kept sharp. On the right the edges round the bottom are creases, sharp each time, and the edges round
the top are as sharp as the mouse is to the right: sharpness 0 is smooth, 1 is a crease for one subdivision, 3 for
three, and anything between is between. `subdivide(sharpness)` gives the sharpness of the edges it made, to hand to
the next subdivision.

Drag to orbit, scroll to zoom.

![DemoHalfEdgeTutorial07Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-mesh-halfedge/images/DemoHalfEdgeTutorial07Kt.webp)

[source code](src/jvmDemo/kotlin/DemoHalfEdgeTutorial07.kt)

### DemoHalfEdgeTutorial08

Half-edge tutorial 8: deforming.

A deformer moves vertices and changes nothing else: the faces and what is next to what stay as they were. It needs
vertices to move, so each of these columns is a box of ten by ten squares a side, stretched up.

From left to right, as far as the mouse is to the right: [twist] turns the column about its axis, more the higher
up; [bend] lays it round an arc; [taper] makes it narrower towards the top; and [displace] moves every vertex along
its normal by an amount of its own, here rings by the height, after which [smooth] rounds off what that leaves, keeping
the edges of the box sharp.

Drag to orbit, scroll to zoom.

![DemoHalfEdgeTutorial08Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-mesh-halfedge/images/DemoHalfEdgeTutorial08Kt.webp)

[source code](src/jvmDemo/kotlin/DemoHalfEdgeTutorial08.kt)

### DemoHalfEdgeTutorial09

Half-edge tutorial 9: surfaces from curves.

Some shapes are easier to describe by curves than to model face by face.

On the left, [HalfEdgeMesh.spun] turns a line, the side of a vase from its foot to its mouth, about an axis, as on
a lathe. That makes an open surface without any thickness; [solidified] gives it a wall, with faces along its rims
where the thickness shows, red. The mouse turns it from a quarter of the way round to all the way round.

In the middle, [HalfEdgeMesh.sweep] takes a profile, a star, along a path, the smooth curve that [curveThrough] lays
through a few points, and twists it as far as the mouse is to the right.

On the right, [HalfEdgeMesh.loft] lays a skin through sections, rings of as many points each, one above the other;
with `caps` each end is closed by a face, red.

Drag to orbit, scroll to zoom.

![DemoHalfEdgeTutorial09Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-mesh-halfedge/images/DemoHalfEdgeTutorial09Kt.webp)

[source code](src/jvmDemo/kotlin/DemoHalfEdgeTutorial09.kt)

### DemoHalfEdgeTutorial10

Half-edge tutorial 10: booleans and slices.

Closed meshes can be combined as solids. A cube, white, and a ball, pink, each with its faces in a group of its own,
so that what comes of them can still tell them apart. At the top left [union] makes them one, at the top right
[subtract] takes the ball out of the cube, and at the bottom left [intersect] keeps what is in both: the sides of
the cube, cut round by the ball. The mouse moves the ball through the cube from left to right. Faces that the cutting
cut into pieces are made whole again, less what was cut away.

At the bottom right what is in both is cut by a slanted plane with [slice]: what is behind the plane is taken away,
and with `cap` the hole this leaves is closed, red.

What comes out is a [HalfEdgeMesh] again, to go on modelling with, to draw with toMeshData, or to save as the text of
an obj file with [toObj].

Drag to orbit, scroll to zoom.

![DemoHalfEdgeTutorial10Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-mesh-halfedge/images/DemoHalfEdgeTutorial10Kt.webp)

[source code](src/jvmDemo/kotlin/DemoHalfEdgeTutorial10.kt)
