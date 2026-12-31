# orx-onnx-runtime

Runs models in [ONNX](https://onnx.ai) with [ONNX Runtime](https://onnxruntime.ai), on the CPU or, on macOS, with
CoreML. `OnnxModel` loads a model, gives the shapes of its inputs and outputs by name, and runs it on tensors of
floats.

```kotlin
val model = OnnxModel("model.onnx", ExecutionProvider.CORE_ML)
val outputs = model.run(FloatTensor(floatArrayOf(0f, 1f, 2f), longArrayOf(3)))
val output = outputs.getValue("output").toFloatArray()
```

Models that also take or give integers, indices, seeds or masks, run with `evaluate`, on tensors of floats, 64 bit
integers and 32 bit integers, as the model has them:

```kotlin
val outputs = model.evaluate(mapOf(
    "mode" to LongTensor(longArrayOf(2), longArrayOf(1)),
    "context" to FloatTensor(context, longArrayOf(1, 4, 36))
))
val frames = (outputs.getValue("num_frames") as IntTensor)[0]
```

[orx-mediapipe](../orx-mediapipe) and [orx-onnx-models](../orx-onnx-models) run their models with it.
<!-- __demos__ -->
## Demos