package org.openrndr.extra.mesh.halfedge

/*
 * What the JVM has and the other platforms of Kotlin have not, for what is written with a [HalfEdgeMesh]
 */

/** [a] modulo [b], never less than nothing for a [b] more than nothing, as Math.floorMod has it */
internal fun floorMod(a: Int, b: Int): Int = ((a % b) + b) % b

/**
 * a queue of items, the least first by [comparator], in a binary heap, as java.util.PriorityQueue has them: added
 * to with `+=`, the least looked at by [peek] and taken by [poll], null when it is empty
 */
internal class PriorityQueue<T>(private val comparator: Comparator<in T>) {
    private val items = ArrayList<T>()

    val size get() = items.size
    fun isEmpty() = items.isEmpty()
    fun isNotEmpty() = items.isNotEmpty()

    operator fun plusAssign(item: T) { add(item) }

    fun add(item: T) {
        items += item
        var i = items.size - 1
        while (i > 0) {
            val parent = (i - 1) / 2
            if (comparator.compare(items[parent], items[i]) <= 0) break
            items[i] = items[parent].also { items[parent] = items[i] }
            i = parent
        }
    }

    fun peek(): T? = items.firstOrNull()

    fun poll(): T? {
        if (items.isEmpty()) return null
        val least = items[0]
        val last = items.removeAt(items.size - 1)
        if (items.isNotEmpty()) {
            items[0] = last
            var i = 0
            while (true) {
                var child = 2 * i + 1
                if (child >= items.size) break
                if (child + 1 < items.size && comparator.compare(items[child + 1], items[child]) < 0) child++
                if (comparator.compare(items[child], items[i]) >= 0) break
                items[i] = items[child].also { items[child] = items[i] }
                i = child
            }
        }
        return least
    }
}
