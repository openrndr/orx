package org.openrndr.extra.kdtree

import org.openrndr.math.Vector2
import org.openrndr.math.Vector3
import org.openrndr.math.Vector4
import kotlin.jvm.JvmName

/**
 * Constructs a KD-Tree of indexed 2D vectors, typically obtained with `points.withIndex()`.
 *
 * Queries on the resulting tree return [IndexedValue]s, which carry both the position
 * and the index of each point in the original collection.
 */
@JvmName("kdTreeIndexedVector2")
fun Iterable<IndexedValue<Vector2>>.kdTree(): KDTreeNode<IndexedValue<Vector2>> =
    buildKDTree(toMutableList(), 2) { v, d -> vector2Mapper(v.value, d) }

/**
 * Constructs a KD-Tree of indexed 3D vectors, typically obtained with `points.withIndex()`.
 *
 * Queries on the resulting tree return [IndexedValue]s, which carry both the position
 * and the index of each point in the original collection.
 */
@JvmName("kdTreeIndexedVector3")
fun Iterable<IndexedValue<Vector3>>.kdTree(): KDTreeNode<IndexedValue<Vector3>> =
    buildKDTree(toMutableList(), 3) { v, d -> vector3Mapper(v.value, d) }

/**
 * Constructs a KD-Tree of indexed 4D vectors, typically obtained with `points.withIndex()`.
 *
 * Queries on the resulting tree return [IndexedValue]s, which carry both the position
 * and the index of each point in the original collection.
 */
@JvmName("kdTreeIndexedVector4")
fun Iterable<IndexedValue<Vector4>>.kdTree(): KDTreeNode<IndexedValue<Vector4>> =
    buildKDTree(toMutableList(), 4) { v, d -> vector4Mapper(v.value, d) }

/**
 * Finds the item nearest to an un-indexed [query] point.
 *
 * @return the nearest item together with its index, or null if the tree is empty.
 */
fun <T> KDTreeNode<IndexedValue<T>>.findNearest(query: T): IndexedValue<T>? =
    findNearest(IndexedValue(-1, query), includeQuery = true)

/**
 * Finds the [k] items nearest to an un-indexed [query] point.
 *
 * @return up to [k] items together with their indices, ordered by proximity.
 */
fun <T> KDTreeNode<IndexedValue<T>>.findKNearest(query: T, k: Int): List<IndexedValue<T>> =
    findKNearest(IndexedValue(-1, query), k, includeQuery = true)

/**
 * Finds all items within [radius] of an un-indexed [query] point.
 *
 * @return the items together with their indices.
 */
fun <T> KDTreeNode<IndexedValue<T>>.findAllInRadius(query: T, radius: Double): List<IndexedValue<T>> =
    findAllInRadius(IndexedValue(-1, query), radius, includeQuery = true)
