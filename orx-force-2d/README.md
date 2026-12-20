# orx-force-2d

2D extended position-based dynamics (XPBD) for simulating physical forces.

It's mainly for soft bodies that squash against walls and against each other, but it also handles
particles and graph layouts.

A simulation holds bodies, and a body holds nodes. Nodes are points with position, velocity and
mass. Links connect pairs of nodes, and a closed ring of links is the outline of a soft body.

Two kinds of things act on the nodes. Forces, like gravity or repulsion, change their velocities.
Constraints such as "keep each link at its length" or "keep the area inside the outline" skip the
velocities and move the nodes themselves. Each constraint has a compliance. At 0 it's rigid, and
it gets softer as the value grows. The method comes from
[XPBD: Position-Based Simulation of Compliant Constrained Dynamics](https://matthias-research.github.io/pages/publications/XPBD.pdf)
by Macklin, Müller and Chentanez.

## Usage

```kotlin
val sim = ForceSimulation()

val blob = contourToBody(Circle(drawer.bounds.center, 150.0).contour) {
    gravity { gravity = Vector2(0.0, 500.0) }
    linkLengthConstraint { compliance = 1E-3 }
    bodyAreaConstraint { compliance = 1E-2 }
    rectangularBoundsConstraint { bounds = drawer.bounds.offsetEdges(-10.0) }
}
sim.bodies.add(blob)

extend {
    runBlocking { sim.simulate(1.0 / 60.0, substeps = 10) }

    val outline = blob.boundaryNodes.map { blob.nodes[it].position }
    drawer.contour(ShapeContour.fromPoints(outline, closed = true))
}
```

This drops a circle that squashes against the bottom of the window without losing its area. There
is no shape object to draw, only nodes, so you build the outline from their positions every frame.

`simulate(dt, substeps)` moves the simulation `dt` seconds forward, split into `substeps` smaller
steps. It's a `suspend` function, which is why the example wraps it in `runBlocking`. You don't need
that inside the `program` block, which already runs as a coroutine. That's a good place to let the
simulation settle before the first frame:

```kotlin
repeat(60) { sim.simulate(1.0 / 60.0) }
```

### Bodies

There are three ways to make a body.

`contourToBody(contour, density, linkNeighbors)` is the one for soft bodies. It puts a node every
`density` units along the contour, so a higher `density` means fewer nodes, and links each node to
the next `linkNeighbors` nodes along the outline. With 1, only direct neighbors are linked and the
outline folds freely. Higher values add links across the shape, which stop it from bending.
[DemoBendyStar01](#demobendystar01) is the simplest example.

`pointsToBody(points, radius)` gives you particles, loose nodes of the given radius with no links.

For anything else, such as a graph, pass your own nodes and links to the `Body` constructor:

```kotlin
val nodes = points.map { Node(it, it, Vector2.ZERO, radius = 4.0) }
val links = edges.map { (a, b) -> Link(a, b) }

val body = Body(nodes, links = links).apply {
    linkLengthConstraint { compliance = 1E-1 }
    nodeRepulseForce {
        searchRadius = 100.0
        strength = 10.0
    }
}
val sim = ForceSimulation(mutableListOf(body))
```

[DemoGraphLayout01](#demographlayout01) lays out a graph this way. As the example shows, you add
forces and constraints by calling functions like `gravity` or `linkLengthConstraint` on the body,
either with `apply` or in the block you pass to `contourToBody` and `pointsToBody`.

Once you have a body, these are the fields you read and draw from:

 - `nodes`: `Node`s with a `position`, `velocity`, `radius` and `inverseMass`
 - `links`: pairs of node indices
 - `boundaryNodes` and `boundaryLinks`: the indices of the nodes and links along the outline, in order
 - `triangles`: triples of node indices, if the body is filled with a mesh

A body's mass is `1 / inverseBodyMass`, shared equally by its nodes, so each node gets an
`inverseMass` of `nodes.size * inverseBodyMass`. Bodies with triangles weight their nodes by
triangle area instead. Mass matters in two places. Lighter nodes give way more in collisions, and
repulsion pushes them further.

For fixed obstacles, create the body with `static = true`. A static body ignores its velocity and
doesn't give way when other bodies run into it.

### Forces

Forces run at the start of every substep and change the velocities of the nodes.

 - `gravity { gravity = Vector2(0.0, 500.0) }` accelerates all nodes the same, whatever their mass.
   To change it while the simulation runs, as [DemoBlob02](#demoblob02) does with the mouse,
   create a `GravityForce` yourself, add it with `gravity(force)` and change its `gravity` property
   later. Several bodies can share one instance.
 - `nodeRepulseForce { searchRadius = 20.0; strength = 10.0 }` pushes apart nodes of the same body
   whose centers are closer than `searchRadius`. `nodeRepulseForceBVH` does the same, but finds the
   pairs with a bounding volume hierarchy from [orx-bvh](../orx-bvh/), rebuilt once per `simulate`
   call.
 - `manyNodeForce { strength = { -3.0 } }` lets every node attract or repel every other node within
   360 units, falling off with the square of the distance. Positive `strength` attracts and negative
   repels. It's a function of the node, so each node can have its own. Distant nodes are grouped in
   a quadtree, as in Barnes–Hut, and a larger `theta` groups more of them, trading accuracy for
   speed. Be careful when changing the number of substeps. Unlike the other forces it isn't scaled
   by the time step, so more substeps make it stronger. [DemoGraphLayout02](#demographlayout02)
   uses it.
 - `boundaryNodeRelaxForce { strength = 1.0 }` smooths the outline by pulling each outline node
   towards the midpoint of its two neighbors.

Forces between bodies are added to the simulation rather than to a body:

 - `sim.nodeRepulseInterbodyForce { searchRadius = 20.0; strength = 100.0 }` pushes nodes of
   different bodies apart when the gap between them, radii excluded, is less than `searchRadius`.
   It only looks at bodies whose bounding rectangles overlap. There's a
   `nodeRepulseInterbodyForceBVH` version too. [DemoBlob03](#demoblob03) uses the plain one and
   [DemoDifferentialBlob01](#demodifferentialblob01) the BVH versions of both repulsion forces.

### Constraints

Constraints move the nodes directly. All of them have a `compliance`, 0 (rigid) by default, and
most have an `iterations` count, 1 by default.

A soft body nearly always needs these two:

 - `linkLengthConstraint` holds every link at the length it had when the constraint was added.
   Those lengths are in `restLengths`, one per link, and you can change them.
 - `bodyAreaConstraint` holds the area inside the outline at `restArea`, which starts out as the
   area when the constraint was added. Change `restArea` to inflate or deflate the body, as
   [DemoBlob01](#demoblob01) does. The area counts as positive for clockwise outlines.

The others:

 - `triangleAreaConstraint` keeps the area of each triangle.
 - `rectangularBoundsConstraint { bounds = drawer.bounds }` keeps the nodes inside a rectangle,
   radius included.
 - `nodeCollisionConstraint` stops the nodes of a body from overlapping, treating them as circles
   of their `radius`. Nodes from `contourToBody` have a radius of 0, so give them one first, as in
   [DemoBendyStar02](#demobendystar02).
 - `nodeCircleConstraint { circle = { Circle(360.0, 360.0, 300.0) } }` pulls each node onto the
   outline of a circle. `circle` is a function of the node, so each node can have its own circle.
 - `nodeContourConstraint { contour = c }` pulls the nodes within `searchRadius` of a contour onto
   their nearest point on it.

These last two also take a `strength` that scales their corrections.

Order matters. Constraints are solved one after the other in the order you added them, so in each
substep the last one wins. Add `rectangularBoundsConstraint` last, and no other constraint can
move nodes out of bounds after it.

### Collisions between bodies

For bodies to collide, add both of these to the simulation:

```kotlin
sim.naiveBroadPhaseCollisionDetector()
sim.sapCollisionConstraint()
```

The first is the broad phase. It compares every body with every other and keeps the pairs whose
bounding rectangles overlap. For each of those pairs, the second pushes the outline nodes of
whichever body comes first in `sim.bodies` out of the other body's outline. That outline gives way
as well, depending on the masses of the nodes involved.

A few things to watch for:

 - Particles from `pointsToBody` have no outline, so all of their nodes are tested. That only
   works if they come before the bodies they should hit in `sim.bodies`, which is how
   [DemoBlobAndParticles01](#demoblobandparticles01) is set up. The other way around, nothing is
   tested.
 - The outline being hit must be clockwise. OPENRNDR's circles and rectangles already are, and for
   other contours there's `contour.clockwise`.
 - Node radii are ignored, so nodes stop with their center on the outline.
 - Only nodes near the outline are tested. Bodies that start out overlapping stay that way, and
   very fast nodes can pass straight through. More substeps help with the latter.

### Time step, substeps and compliance

Pass a fixed `dt` like `1.0 / 60.0`, not the time the last frame took. If the frame rate drops, the
simulation slows down with it rather than taking bigger steps, which are less stable.

More substeps make the simulation more accurate and stable, and the cost grows with their number.
With too few, rigid constraints start to stretch. To give a single constraint more passes without
paying for extra substeps everywhere, raise its `iterations`, which repeats just that constraint
within each substep.

There's no single good compliance value. It depends on the constraint and on how many nodes the
body has. The demos use values between 1E-5 and 1.0, so start from a demo that looks close to what
you want and change values by factors of ten.

`sim.alpha` (1.0 by default) scales how far nodes move in each substep, so values below 1 damp the
motion. Because it's applied every substep, the effect adds up fast. With 10 substeps at 60 frames
per second, even 0.99 brings nodes nearly to a stop within a second.

### Custom forces and constraints

To write your own force, implement `Force`. Here's a simple drag:

```kotlin
class DragForce(var drag: Double = 0.5) : Force {
    override suspend fun initializeFrame(body: Body) {}

    override suspend fun apply(body: Body, dt: Double) {
        for (node in body.nodes) {
            node.velocity *= 1.0 - drag * dt
        }
    }
}

body.forces.add(DragForce())
```

`initializeFrame` runs once per `simulate` call and `apply` once per substep. A `Constraint` moves
positions in `solve(body, dt)` instead, and the simulation works out the velocities from how far the
nodes moved. For anything that works on pairs of bodies, implement `InterbodyForce`,
`BroadPhaseCollisionDetector` or `CollisionConstraint`.

`simulate` updates the bodies in parallel on `sim.context`, which is `Dispatchers.Default` unless
you change it the way [DemoBendyStar03](#demobendystar03) does. If several bodies share a force or
constraint, it gets called from several threads at once.

### Things to keep in mind

* `rectangularBoundsConstraint` has a `bounce` property, but it doesn't do anything yet. Nodes just
  stop at the edges.
* Whatever `inverseMass` you give a `Node` is overwritten when the `Body` is created, so set it
  afterwards. A node with an inverse mass of 0 isn't moved by constraints or repulsion, although
  `GravityForce` still moves it. If you change `inverseBodyMass`, call `initializeWeights()` to
  update the nodes.

<!-- __demos__ -->
## Demos
### DemoBendyStar01

Demonstrates how to set up an interactive physics-driven scene with a 5-point star that is affected by gravity
and collides with a rectangular boundary. Instead of always pointing down, gravity points from the center
of the window towards the mouse position.

The simulation is instantiated via [ForceSimulation] (see the
[api docs](https://orx.openrndr.org/orx-force-2d/org.openrndr.extra.force2d/-force-simulation/index.html)).
We need to add bodies to the simulation. A way to create a body is by using [contourToBody]
[api docs](https://orx.openrndr.org/orx-force-2d/org.openrndr.extra.force2d/contour-to-body.html).

Note how when creating the body we enable `gravity` and three
constraints: link-length, body-area and rectangular-bounds.

`simulate()` is a suspending function, therefore we need to use `runBlocking`.
It takes two arguments: the time delta in seconds, and the number of
`substeps` to control the simulation precision.

The simulation engine does not actually work with contours or segments,
but with nodes instead. That's why for rendering we read the positions out
of the nodes and construct [LineSegment]s out of them.

![DemoBendyStar01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-force-2d/images/DemoBendyStar01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoBendyStar01.kt)

### DemoBendyStar02

A simulation similar to DemoBendyStar01.kt but with some
changed parameters and one additional constraint:
node-collision.

All four constraints have a `compliance` of 0.0
(the default value), which makes them rigid.

The nodes created by `contourToBody` have a radius of 0,
so every node is given a radius of 4.0 inside the
`nodeCollisionConstraint` block.

In this case the regular star has 24 points,
`linkNeighbors` is reduced to 5 and the `iterations`
of the link-length constraint increased to 3, resulting
in a very different behavior.

![DemoBendyStar02Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-force-2d/images/DemoBendyStar02Kt.webp)

[source code](src/jvmDemo/kotlin/DemoBendyStar02.kt)

### DemoBendyStar03

This version of the BendyStar demo
uses a 10-point star and replaces
`nodeCollisionConstraint` with `nodeRepulseForce`.

It also shows how to choose the coroutine context
the simulation runs on, here `Dispatchers.IO`.

![DemoBendyStar03Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-force-2d/images/DemoBendyStar03Kt.webp)

[source code](src/jvmDemo/kotlin/DemoBendyStar03.kt)

### DemoBendyStar04

A demo similar to DemoBendyStar03, but adding 4 bodies instead
of 1, and an interbody repulse force.

The node-repulse force of two of the bodies is given a strength of 10.0,
while the other two keep a strength of 0.0.
The low compliance values in the link-length and body-area constraints
indicate that those constraints must be strictly enforced.

Commented-out code can be enabled to visualize the nodes
and the body bounds.

![DemoBendyStar04Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-force-2d/images/DemoBendyStar04Kt.webp)

[source code](src/jvmDemo/kotlin/DemoBendyStar04.kt)

### DemoBlob01

A demonstration with two soft body blobs.

The horizontal mouse position is used to divide the space in two adjacent
rectangles, each controlling the dimensions of a
[rectangularBoundsConstraint](https://orx.openrndr.org/orx-force-2d/org.openrndr.extra.force2d/-rectangular-bounds-constraint/index.html).

Each blob lives inside those constraint rectangles.

A [bodyAreaConstraint](https://orx.openrndr.org/orx-force-2d/org.openrndr.extra.force2d/-body-area-constraint/index.html)
"inflates" / "deflates" the blob to the specified `restArea`. In this example,
the vertical mouse position controls how much of the available constraint rectangle area
is used: 100% at the bottom and 0% at the top.

![DemoBlob01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-force-2d/images/DemoBlob01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoBlob01.kt)

### DemoBlob02

This soft body demo simulates the behavior
of 9 blobs, initially placed as circles on a
3x3 grid.

It uses the same forces and constraints as DemoBlob01:
gravity, rectangular-bounds, link-length and body-area
constraints.

[naiveBroadPhaseCollisionDetector](https://orx.openrndr.org/orx-force-2d/org.openrndr.extra.force2d/naive-broad-phase-collision-detector.html) and
[sapCollisionConstraint](https://orx.openrndr.org/orx-force-2d/org.openrndr.extra.force2d/sap-collision-constraint.html)
are required for the blobs to collide with each other.

The mouse position is used to control the direction of `gravity`.

If the points are initialized at random locations instead
of on a grid, blobs can end up inside other blobs.
Try uncommenting the `scatter` variant, or placing
a number of blobs all centered on the screen
and see how the simulation evolves.

![DemoBlob02Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-force-2d/images/DemoBlob02Kt.webp)

[source code](src/jvmDemo/kotlin/DemoBlob02.kt)

### DemoBlob03

A soft body simulation that begins with four stars placed
in a 2x2 grid and evolves into hard to predict outcomes
based on the parameters and their relation.

On top of a Gravity force, this one features a
[NodeRepulseForce](https://orx.openrndr.org/orx-force-2d/org.openrndr.extra.force2d/-node-repulse-force/index.html)
and a
[NodeRepulseInterbodyForce](https://orx.openrndr.org/orx-force-2d/org.openrndr.extra.force2d/node-repulse-interbody-force.html).

![DemoBlob03Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-force-2d/images/DemoBlob03Kt.webp)

[source code](src/jvmDemo/kotlin/DemoBlob03.kt)

### DemoBlobAndParticles01

Demonstration of how to include two types of bodies in the same simulation:
a blob and circular particles. It could be seen as a combination of
DemoBlob02 and DemoParticles01.

The particles are added to the simulation before the blob: for each pair of bodies,
only the nodes of the first are tested against the outline of the second,
and the particles have no outline.

Both bodies have the same rectangular-bounds constraint to make them collide
with the window borders and are affected by the same mouse-controlled gravity.

A helper function to draw the outline of a blob is provided.

![DemoBlobAndParticles01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-force-2d/images/DemoBlobAndParticles01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoBlobAndParticles01.kt)

### DemoCircleConstraint01

This demo creates a particle simulation.

It starts by creating a collection of `Vector2`s using the
`Rectangle.scatter` method, then converts them into
a body of particles by calling [pointsToBody].

The particles are affected by
[gravity](https://orx.openrndr.org/orx-force-2d/org.openrndr.extra.force2d/-gravity-force/index.html),
a [nodeCollisionConstraint](https://orx.openrndr.org/orx-force-2d/org.openrndr.extra.force2d/-node-collision-constraint/index.html)
that makes them bump into each other,
and a [nodeCircleConstraint](https://orx.openrndr.org/orx-force-2d/org.openrndr.extra.force2d/-node-circle-constraint/index.html)
which pulls them onto the outline of a circle.

Try increasing the `compliance` value of the node-circle constraint to relax it,
giving some priority to gravity. If, on the other hand, you lower that value,
the particles are strictly placed on the outline of the circle.

![DemoCircleConstraint01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-force-2d/images/DemoCircleConstraint01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoCircleConstraint01.kt)

### DemoContourConstraint01

Demonstration of the [NodeContourConstraint](https://orx.openrndr.org/orx-force-2d/org.openrndr.extra.force2d/-node-contour-constraint/index.html).

A random hobby-contour is created and used for this particle simulation.
The gravity is not interactive but rotates clockwise over time.
The particles then "fall" onto part of the contour depending on the direction of gravity.

Try lowering the compliance of the `nodeContourConstraint` to make the particles follow the contour more strictly,
or increase the value for more looseness.

![DemoContourConstraint01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-force-2d/images/DemoContourConstraint01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoContourConstraint01.kt)

### DemoDifferentialBlob01

Demonstrates the use of repulsive forces optimized via bounding volume hierarchy
[BVH](https://orx.openrndr.org/orx-force-2d/org.openrndr.extra.force2d/-node-repulse-force-b-v-h/index.html).
The simulation begins with 4 regular stars placed on a 2x2 grid. The contours of the
shapes are quickly transformed by the repulsive forces, ensuring the vertices keep
a distance from each other.

The `searchRadius` for each shape's force is modulated over time using the cosine of time,
but out of sync, so when one radius increases, the other goes down, producing a mesmerizing
animation of the four shapes competing for space.

The shapes are rendered with `MULTIPLY` blend mode and unique hues
that together produce unique colors on the overlapping parts.

![DemoDifferentialBlob01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-force-2d/images/DemoDifferentialBlob01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoDifferentialBlob01.kt)

### DemoGraphLayout01

Demonstrates a custom simulation by manually creating nodes, links between those nodes,
and then a body containing them. The nodes are initially scattered around the drawer
bounds, and links are created for each node to the two nearest ones.

The simulation enforces a link-length constraint, a rectangular-bounds constraint for
the borders of the window, and a node-repulse force.

After a few seconds, the simulation falls into a semi-stable state, but this
is not a given and very much depends on the simulation values.

Note how instead of adding bodies one by one to the `ForceSimulation` they are passed
all at once to the constructor.

![DemoGraphLayout01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-force-2d/images/DemoGraphLayout01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoGraphLayout01.kt)

### DemoGraphLayout02

A variation of DemoGraphLayout01 that uses [ManyNodeForce] instead of
[NodeRepulseForce].

The simulation uses a high number of nodes connected to the
two nearest nodes, then tries to find a simple resting state.

`ManyNodeForce` uses a quadtree to deal with high node counts.

![DemoGraphLayout02Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-force-2d/images/DemoGraphLayout02Kt.webp)

[source code](src/jvmDemo/kotlin/DemoGraphLayout02.kt)

### DemoParticles01

A "hello world" of particle simulation. The particles are scattered on the drawer bounds
when the simulation starts.

Mouse-controllable gravity is the only active force, and two constraints are present: a
`rectangularBoundsConstraint` to keep the particles inside the program window and colliding
with its borders, and a `nodeCollisionConstraint` to make them collide with each other.

![DemoParticles01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-force-2d/images/DemoParticles01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoParticles01.kt)
