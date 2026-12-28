package org.openrndr.extra.mesh.distance

import java.util.stream.IntStream

/** runs the layers of [signedDistanceGrid] in parallel on all cores */
val parallelLayers: (count: Int, layer: (k: Int) -> Unit) -> Unit = { count, layer ->
    IntStream.range(0, count).parallel().forEach { layer(it) }
}
