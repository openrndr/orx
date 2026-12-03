package org.openrndr.extra.meshgenerators.implicit

import java.util.stream.IntStream

/** runs the slices of [implicitMesh] in parallel on all cores, for a field that can be called from several threads */
val parallelSlices: (count: Int, slice: (k: Int) -> Unit) -> Unit = { count, slice ->
    IntStream.range(0, count).parallel().forEach { slice(it) }
}
