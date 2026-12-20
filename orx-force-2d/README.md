# orx-force-2d

2D extended position-based dynamics (XPBD) for simulating physical forces.

Use it for soft bodies that bend, squash and bump into each other, for particles, or to lay out
graphs. A simulation is made of bodies, and each body of nodes: points with a position, a velocity
and a mass. Nodes can be connected by links, and a closed ring of links forms the outline of a soft body.

Forces, such as gravity or repulsion, change the velocities of the nodes. Constraints, such as
"keep each link at its length" or "keep the area inside the outline", move the nodes directly.
Every constraint has a compliance: 0 makes it rigid, larger values make it softer. The method is
described in [XPBD: Position-Based Simulation of Compliant Constrained Dynamics](https://matthias-research.github.io/pages/publications/XPBD.pdf)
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

The circle falls, squashes against the bottom of the window and keeps its area. The simulation
only knows nodes, so to draw a body, read the positions of its nodes.

`simulate(dt, substeps)` advances the simulation by `dt` seconds in `substeps` small steps. It is a
`suspend` function, hence the `runBlocking`. The `program` block is itself a coroutine, so there the
simulation can be advanced directly, for example to let it settle before the first frame:

```kotlin
repeat(60) { sim.simulate(1.0 / 60.0) }
```

### Bodies

A `Body` holds:

 - `nodes`: `Node`s with a `position`, `velocity`, `radius` and `inverseMass`
 - `links`: pairs of node indices
 - `boundaryNodes` and `boundaryLinks`: the indices of the nodes and links that form the outline, in order
 - `triangles`: triples of node indices, for bodies filled with a mesh

There are three ways to make one:

 - `contourToBody(contour, density, linkNeighbors)` places a node every `density` units along a
   contour, so a larger `density` gives fewer nodes. Each node is linked to the next `linkNeighbors`
   nodes along the outline. With 1, only neighbours are linked and the outline folds freely; higher
   values add links across the shape that keep it from bending.
 - `pointsToBody(points, radius)` makes loose nodes of the given radius, without links: particles.
 - The `Body` constructor takes any nodes and links, for example to lay out a graph:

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

Forces and constraints are added to a body by calling functions such as `gravity` and
`linkLengthConstraint` on it: in the block passed to `contourToBody` or `pointsToBody`, or with `apply`.

The mass of a body, `1 / inverseBodyMass`, is divided equally among its nodes, so each node's
`inverseMass` is `nodes.size * inverseBodyMass`. Light nodes give way more in collisions and are
pushed further by repulsion. Bodies with triangles base the masses on the areas of the triangles
instead. A body created with `static = true` ignores its velocity and does not give way in
collisions with other bodies: use it for fixed obstacles.

### Forces

Forces change the velocities of the nodes at the start of every substep.

 - `gravity { gravity = Vector2(0.0, 500.0) }` accelerates every node equally, whatever its mass.
   To change gravity while the simulation runs, create a `GravityForce`, add it with `gravity(force)`
   and change its `gravity` property. One instance can be shared by several bodies.
 - `nodeRepulseForce { searchRadius = 20.0; strength = 10.0 }` pushes apart the nodes of the body
   that are closer than `searchRadius`. `nodeRepulseForceBVH` does the same, but finds the pairs
   with a bounding volume hierarchy from [orx-bvh](../orx-bvh/), built once per `simulate` call.
 - `manyNodeForce { strength = { -3.0 } }` makes every node attract (positive `strength`) or repel
   (negative) every other node within 360 units, weakening with the square of the distance. A
   quadtree groups distant nodes, as in the Barnes–Hut algorithm. A larger `theta` groups more of
   them, which is faster and less accurate. Unlike the other forces, it is not scaled by the time
   step, so it gets stronger with more substeps.
 - `boundaryNodeRelaxForce { strength = 1.0 }` pulls each node of the outline towards the midpoint
   of its two neighbours, which smooths the outline.

Forces between bodies are added to the simulation instead:

 - `sim.nodeRepulseInterbodyForce { searchRadius = 20.0; strength = 100.0 }` pushes apart nodes of
   different bodies when the gap between them is smaller than `searchRadius`. It only acts on
   bodies whose bounding rectangles overlap. `nodeRepulseInterbodyForceBVH` does the same with
   bounding volume hierarchies.

### Constraints

Constraints move the nodes directly. Each has a `compliance`, 0 (rigid) by default, and most have
an `iterations` count, 1 by default.

 - `linkLengthConstraint` keeps each link at the length it had when the constraint was added.
   `restLengths` holds the lengths, one per link, and can be changed.
 - `bodyAreaConstraint` keeps the area inside the outline at `restArea`, which starts as the area
   when the constraint was added. Changing `restArea` inflates or deflates the body. The area is
   positive for clockwise outlines.
 - `triangleAreaConstraint` keeps the area of each triangle.
 - `rectangularBoundsConstraint { bounds = drawer.bounds }` keeps the nodes, radius included,
   inside a rectangle.
 - `nodeCollisionConstraint` keeps the nodes of the body from overlapping, as circles of their
   `radius`. Nodes made by `contourToBody` have a radius of 0, so give them a radius first.
 - `nodeCircleConstraint { circle = { Circle(360.0, 360.0, 300.0) } }` pulls each node onto the
   outline of a circle, which can be a different circle for each node.
 - `nodeContourConstraint { contour = c }` pulls each node within `searchRadius` of the contour
   onto its nearest point.

The last two also have a `strength`, which scales their corrections.

Constraints are solved one after another, in the order they were added, so the last one has the
final say in each substep. Add `rectangularBoundsConstraint` last so that no other constraint moves
nodes out of the bounds.

### Collisions between bodies

```kotlin
sim.naiveBroadPhaseCollisionDetector()
sim.sapCollisionConstraint()
```

Both are needed. The broad phase finds the pairs of bodies whose bounding rectangles overlap, by
comparing every body with every other. For each pair, the collision constraint pushes the outline
nodes of the body that comes first in `sim.bodies` out of the outline of the other. That outline
gives way too, according to the masses of the nodes involved.

 - A body made by `pointsToBody` has no outline, so all its nodes are tested instead. Add it to
   `bodies` before the bodies it should collide with: the other way around, nothing is tested.
 - The outline being collided with must be clockwise, as OPENRNDR's circles and rectangles are.
   Use `contour.clockwise` to make sure.
 - Node radii are ignored: nodes stop with their center on the outline.
 - Only nodes close to the outline are tested. Bodies that start out overlapping stay that way,
   and very fast nodes can pass through.

### Time step, substeps and compliance

Pass a fixed `dt`, such as `1.0 / 60.0`, rather than the time the frame took. The simulation then
slows down when the frame rate drops, instead of taking larger, less stable steps.

More substeps make the simulation more accurate and stable, at a cost that grows with their
number. With too few, rigid constraints stretch. `iterations` repeats a single constraint within
each substep.

Useful compliance values depend on the constraint and on the number of nodes. The demos use values
from 1E-5 to 1.0: change them by factors of ten.

`sim.alpha` (default 1.0) scales how far nodes move in each substep. Values below 1 damp the motion,
and strongly, because they apply in every substep: at 0.99, with 10 substeps at 60 frames per
second, a node loses over 99% of its speed in one second.

### Custom forces and constraints

A force implements `Force`:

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

`initializeFrame` is called once per `simulate` call and `apply` in every substep. A `Constraint`
moves the positions of the nodes in `solve(body, dt)` instead; the simulation derives the
velocities from how far the nodes moved. `InterbodyForce`, `BroadPhaseCollisionDetector` and
`CollisionConstraint` replace the parts that work on pairs of bodies.

`simulate` updates the bodies in parallel on `sim.context`, `Dispatchers.Default` unless changed.
A force or constraint added to several bodies is therefore called from several threads at once.

### Things to keep in mind

* The `bounce` property of `rectangularBoundsConstraint` has no effect yet: nodes stop at the edges.
* The `inverseMass` given to a `Node` is replaced when the `Body` is created, so set it afterwards.
  A node with an inverse mass of 0 is not moved by constraints or repulsion, but `GravityForce`
  still moves it. After changing `inverseBodyMass`, call `initializeWeights()` to update the nodes.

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
