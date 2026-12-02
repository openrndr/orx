import org.openrndr.extra.onnx.ExecutionProvider
import org.openrndr.extra.onnx.FloatTensor
import org.openrndr.extra.onnx.IntTensor
import org.openrndr.extra.onnx.LongTensor
import org.openrndr.extra.onnx.OnnxModel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TestOnnxModel {
    @Test
    fun `a model adds one to its inputs, on the CPU and with CoreML, as a neural network and as an ML Program`() {
        val providers = listOf(ExecutionProvider.CPU) +
            if (System.getProperty("os.name").startsWith("Mac")) listOf(ExecutionProvider.CORE_ML, ExecutionProvider.CORE_ML_PROGRAM, ExecutionProvider.CORE_ML_PROGRAM_GPU) else emptyList()
        for (provider in providers) {
            OnnxModel("test-data/add_one.onnx", provider).use { model ->
                assertEquals(listOf("input"), model.inputNames)
                assertEquals(listOf("output"), model.outputShapes.keys.toList())
                val input = FloatArray(10) { it.toFloat() }
                val output = model.run(FloatTensor(input, longArrayOf(10))).getValue("output")
                assertTrue(output.toFloatArray().contentEquals(FloatArray(10) { it + 1f }), "$provider")
                assertEquals(listOf(10L), output.shape.toList())
            }
        }
    }

    @Test
    fun `a model of integers and floats takes and gives them as they are`() {
        // sum = x + a as floats, twice = a + a as 64 bit integers, narrow = a as 32 bit integers
        OnnxModel("test-data/mixed_types.onnx").use { model ->
            val outputs = model.evaluate(mapOf(
                "a" to LongTensor(longArrayOf(1, 2, 3_000_000_000), longArrayOf(3)),
                "x" to FloatTensor(floatArrayOf(0.5f, 0.5f, 0.5f), longArrayOf(3))
            ))
            assertTrue((outputs.getValue("sum") as FloatTensor).toFloatArray().contentEquals(floatArrayOf(1.5f, 2.5f, 3e9f + 0.5f)))
            assertTrue((outputs.getValue("twice") as LongTensor).values.contentEquals(longArrayOf(2, 4, 6_000_000_000)))
            val narrow = outputs.getValue("narrow") as IntTensor
            assertEquals(listOf(1, 2), narrow.values.take(2))
            assertEquals(listOf(3L), narrow.shape.toList())
        }
    }
}
