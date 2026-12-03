package org.openrndr.extra.meshgenerators

import org.openrndr.collections.pop
import org.openrndr.collections.push
import org.openrndr.color.ColorRGBa
import org.openrndr.extra.mesh.IndexedPolygon
import org.openrndr.extra.mesh.MeshData
import org.openrndr.extra.mesh.VertexData
import org.openrndr.math.Matrix44
import org.openrndr.math.Vector2
import org.openrndr.math.Vector3
import org.openrndr.math.transforms.buildTransform
import org.openrndr.math.transforms.normalMatrix

/**
 * Builds [MeshData] from vertices and the polygons between them: a generator adds each vertex once with [vertex],
 * which returns its index, and then the triangles, quads or other polygons that share it with [polygon]. Unlike
 * [TriangleMeshBuilder], which writes every triangle on its own, the mesh keeps the topology the generator knows:
 * shared vertices, quads where the surface has them.
 *
 * Every vertex has its position, normal and texture coordinate, and its color when one is set; tangents and
 * bitangents are kept when every vertex has them. All attributes of a vertex share its index.
 *
 * Like [TriangleMeshBuilder] it has a [transform], applied to the vertices as they are added, and a [color].
 */
class IndexedMeshBuilder {
    /** the color of the vertices added next, or null for none */
    var color: ColorRGBa? = null

    /** the transform of the vertices added next */
    var transform = Matrix44.IDENTITY
        set(value) {
            field = value
            normalTransform = normalMatrix(value)
            mirrored = value.determinant < 0.0
        }

    /** the transform of the normals added next, the inverse transpose of [transform] */
    var normalTransform: Matrix44 = Matrix44.IDENTITY
        private set

    private var mirrored = false

    private val transformStack = ArrayDeque<Matrix44>()

    fun translate(x: Double, y: Double, z: Double) {
        transform *= buildTransform { translate(x, y, z) }
    }

    fun translate(translation: Vector3) {
        transform *= buildTransform { translate(translation) }
    }

    fun rotate(axis: Vector3, degrees: Double) {
        transform *= buildTransform { rotate(axis, degrees) }
    }

    fun scale(x: Double, y: Double, z: Double) {
        transform *= buildTransform { scale(x, y, z) }
    }

    fun pushTransform() {
        transformStack.push(transform)
    }

    fun popTransform() {
        transform = transformStack.pop()
    }

    /** runs [function] and restores the transform and the color afterwards */
    fun isolated(function: IndexedMeshBuilder.() -> Unit) {
        val color = color
        pushTransform()
        function()
        popTransform()
        this.color = color
    }

    private val positions = mutableListOf<Vector3>()
    private val normals = mutableListOf<Vector3>()
    private val textureCoords = mutableListOf<Vector2>()
    private val colors = mutableListOf<ColorRGBa?>()
    private val tangents = mutableListOf<Vector3?>()
    private val bitangents = mutableListOf<Vector3?>()
    private val polygons = mutableListOf<IndexedPolygon>()

    /** the number of vertices added */
    val vertexCount: Int get() = positions.size

    /**
     * Adds a vertex, transformed by [transform], with the current [color].
     *
     * @return its index, for [polygon]
     */
    fun vertex(
        position: Vector3,
        normal: Vector3,
        textureCoord: Vector2,
        tangent: Vector3? = null,
        bitangent: Vector3? = null
    ): Int {
        positions += (transform * position.xyz1).xyz
        normals += (normalTransform * normal.xyz0).xyz.normalized
        textureCoords += textureCoord
        colors += color
        tangents += tangent?.let { (transform * it.xyz0).xyz.normalized }
        bitangents += bitangent?.let { (transform * it.xyz0).xyz.normalized }
        return positions.size - 1
    }

    /**
     * Adds a polygon of the vertices of [indices], counterclockwise seen from the side it faces. Under a [transform]
     * that mirrors, its order is reversed, so it keeps facing the way its normals do.
     */
    fun polygon(indices: List<Int>) {
        require(indices.size >= 3) { "a polygon has at least three vertices" }
        // reversed from the same first vertex, so a quad is split along the same diagonal
        val p = if (mirrored) listOf(indices[0]) + indices.drop(1).reversed() else indices
        polygons += IndexedPolygon(p, p, p, p, p, p)
    }

    /** see [polygon] */
    fun polygon(vararg indices: Int) = polygon(indices.toList())

    /**
     * Adds a polygon of the vertices of [indices] with [holes], each a loop of vertices inside it, see
     * [org.openrndr.extra.mesh.IIndexedPolygon.holes]
     */
    fun polygon(indices: List<Int>, holes: List<List<Int>>) {
        require(indices.size >= 3) { "a polygon has at least three vertices" }
        fun loop(l: List<Int>) = if (mirrored) listOf(l[0]) + l.drop(1).reversed() else l
        val p = loop(indices)
        polygons += IndexedPolygon(p, p, p, p, p, p, holes.map { h -> loop(h).let { IndexedPolygon(it, it, it, it, it, it) } })
    }

    /** the mesh of the vertices and polygons added */
    fun toMeshData(): MeshData {
        val withColors = colors.any { it != null }
        val withTangents = tangents.isNotEmpty() && tangents.all { it != null }
        val withBitangents = bitangents.isNotEmpty() && bitangents.all { it != null }
        val vertexData = VertexData(
            positions = positions.toList(),
            textureCoords = textureCoords.toList(),
            colors = if (withColors) colors.map { it ?: ColorRGBa.WHITE } else emptyList(),
            normals = normals.toList(),
            tangents = if (withTangents) tangents.map { it!! } else emptyList(),
            bitangents = if (withBitangents) bitangents.map { it!! } else emptyList()
        )
        fun IndexedPolygon.attributes(): IndexedPolygon = copy(
            colors = if (withColors) positions else emptyList(),
            tangents = if (withTangents) positions else emptyList(),
            bitangents = if (withBitangents) positions else emptyList(),
            holes = holes.map { it.attributes() }
        )
        return MeshData(vertexData, polygons.map { it.attributes() })
    }
}

/**
 * Builds [MeshData] with an [IndexedMeshBuilder]: generators such as [sphere], [box] and [cylinder] that keep their
 * shared vertices and quads.
 *
 * @param builder a user function that adds meshes
 */
fun buildIndexedMesh(builder: IndexedMeshBuilder.() -> Unit): MeshData = IndexedMeshBuilder().apply(builder).toMeshData()
