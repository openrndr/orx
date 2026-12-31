# orx-bvh

A 2D [Bounding Volume Hierarchy](https://en.wikipedia.org/wiki/Bounding_volume_hierarchy) (BVH):
a binary tree of axis-aligned bounding rectangles, used to speed up spatial queries over
collections of objects that have a size, such as circles, shapes or sprites.

Each leaf of the tree holds one object; each inner node holds a rectangle enclosing all the
objects below it. A query can skip a whole branch as soon as its rectangle is out of reach,
so only a small part of the collection is ever tested.

`BVHNode2D` answers three kinds of questions:

 - which objects contain a point
 - which objects overlap a rectangle
 - which pairs of objects overlap, within one collection or between two collections

## Usage

```kotlin
val circles: List<Circle> = drawer.bounds.scatter(20.0).map { Circle(it, 10.0) }

// fromObjects is a suspend function, call it from a coroutine
val bvh = runBlocking {
    BVHNode2D.fromObjects(circles) { Rectangle.fromCenter(it.center, it.radius * 2.0, it.radius * 2.0) }
}

// find the circles whose bounds overlap the query rectangle
val indices = bvh.queryRectangle(Rectangle(100.0, 100.0, 200.0, 200.0))
val hits = indices.map { circles[it] }
```

The tree does not store the objects themselves: it is built from a list and a function that
maps each object to its bounding rectangle, and every query returns indices into that list.

## API

 - `BVHNode2D.fromObjects(objects) { bounds }` builds the tree. It is a `suspend` function:
   for collections of more than 1000 objects the subtrees are built concurrently. Run it in
   a multithreaded dispatcher, such as `Dispatchers.IO`, to benefit from it.
 - `queryPoint(point)` returns the indices of the objects whose bounds contain `point`.
 - `queryRectangle(rectangle)` returns the indices of the objects whose bounds intersect `rectangle`.
 - `findIntersectingPairs(root)` returns the pairs of indices of objects whose bounds overlap
   within one tree.
 - `findIntersectingPairs(a, b)` returns the pairs of indices of objects whose bounds overlap
   between two trees; the first index of each pair refers to `a`, the second to `b`.
 - `refit(objects) { bounds }` recomputes the bounds of every node after the objects moved,
   keeping the structure of the tree.

`queryPoint` and `queryRectangle` accept an optional `result` list to reuse between calls.

### Bounding rectangles, not exact shapes

All tests are done on the bounding rectangles, so the results are candidates: two circles can
have overlapping bounds without touching. Follow up with an exact test where it matters, for
example comparing the distance between circle centers with the sum of their radii, as
[DemoIntersections01](src/jvmDemo/kotlin/DemoIntersections01.kt) does.

### Moving objects: refit or rebuild

`refit` is cheaper than building a new tree, but it keeps the grouping of objects decided
when the tree was built. That is fine when objects move little between frames. When they
move a lot the rectangles of the inner nodes grow and overlap, queries visit more of the
tree, and rebuilding with `fromObjects` becomes the better choice.

## 3D and meshes

- `BVHNode3D` is a tree of 3D boxes: point and box queries, intersecting pairs, ray casting (first hit or all hits,
  front to back) and nearest objects, with the test of an object given by the caller.
- `MeshBVH`, made with `IMeshData.bvh()`, is a tree of the triangles of an orx-mesh mesh: ray casting with barycentric
  coordinates and interpolated normals, closest points, and inside tests of closed meshes.

## Related

[orx-quadtree](https://github.com/openrndr/orx/tree/master/orx-quadtree),
[orx-kdtree](https://github.com/openrndr/orx/tree/master/orx-kdtree) and
[orx-hash-grid](https://github.com/openrndr/orx/tree/master/orx-hash-grid) index points,
and are the better fit for nearest-neighbour and radius queries. orx-bvh indexes objects
with an extent, and is best at finding which of them overlap.

<!-- __demos__ -->
## Demos
### DemoBipartiteIntersections01

Demonstrates how to quickly find intersecting or overlapping circles between two collections of circles using
BVH (Bounding Volume Hierarchy) data structures.

![DemoBipartiteIntersections01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-bvh/images/DemoBipartiteIntersections01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoBipartiteIntersections01.kt)

### DemoIntersections01

Demonstrates how to quickly find overlapping circles in a collection of scattered circles using BVH.

The circles are placed with a scatter radius of 5.0, but the circle radii are actually 6.0, so some
overlap will likely happen.

The BVH data structure is created out of the rectangular bounding boxes of the circles.

The `findIntersectingPairs()` is used to find all intersections between those bounding boxes.
Next, the program creates a list of circles that actually intersect, not just their bounding boxes.

The original circles are then rendered white, and the intersecting ones in red.

![DemoIntersections01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-bvh/images/DemoIntersections01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoIntersections01.kt)

### DemoMeshRaycast01

Picks a mesh with the mouse: a ray from the camera through the mouse is cast on a [org.openrndr.extra.bvh.MeshBVH]
of the mesh, and the hit point is drawn with the normal of the mesh there.

Drag to orbit the camera.

![DemoMeshRaycast01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-bvh/images/DemoMeshRaycast01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoMeshRaycast01.kt)

### DemoRectangleQuery01

Interactive demonstration of how to quickly find the scattered circles that are touching or contained by a rectangle
placed at the mouse position, using BVH.

The `bvh.queryRectangle(q)` method is used to get the indices of all the circles that are intersecting the query
rectangle.

![DemoRectangleQuery01Kt](https://raw.githubusercontent.com/openrndr/orx/media/orx-bvh/images/DemoRectangleQuery01Kt.webp)

[source code](src/jvmDemo/kotlin/DemoRectangleQuery01.kt)
