import org.openrndr.extra.kdtree.intVector2Mapper
import org.openrndr.extra.kdtree.vector2Mapper
import org.openrndr.extra.kdtree.vector3Mapper
import org.openrndr.extra.kdtree.vector4Mapper
import org.openrndr.math.IntVector2
import org.openrndr.math.Vector2
import org.openrndr.math.Vector3
import org.openrndr.math.Vector4
import kotlin.test.Test
import kotlin.test.assertEquals

class TestMappers {
    @Test
    fun `vector2Mapper maps the dimensions to x and y`() {
        val v = Vector2(1.0, 2.0)
        assertEquals(listOf(1.0, 2.0), List(2) { vector2Mapper(v, it) })
    }

    @Test
    fun `intVector2Mapper maps the dimensions to x and y`() {
        val v = IntVector2(1, 2)
        assertEquals(listOf(1.0, 2.0), List(2) { intVector2Mapper(v, it) })
    }

    @Test
    fun `vector3Mapper maps the dimensions to x, y and z`() {
        val v = Vector3(1.0, 2.0, 3.0)
        assertEquals(listOf(1.0, 2.0, 3.0), List(3) { vector3Mapper(v, it) })
    }

    @Test
    fun `vector4Mapper maps the dimensions to x, y, z and w`() {
        val v = Vector4(1.0, 2.0, 3.0, 4.0)
        assertEquals(listOf(1.0, 2.0, 3.0, 4.0), List(4) { vector4Mapper(v, it) })
    }
}
