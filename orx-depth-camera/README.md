# orx-depth-camera

Device-independent API for depth cameras.

[`DepthCamera`](src/commonMain/kotlin/DepthCamera.kt) is the interface depth camera implementations provide,
so code written against it doesn't depend on a particular device.
The only implementation at the moment is [orx-kinect-v1](../orx-jvm/orx-kinect-v1/).

## API

- `resolution`: the size of the depth frames.
- `currentFrame`: the most recent depth frame, as a `ColorBuffer`.
- `onFrameReceived { frame -> ... }`: runs the given code on each new frame, on the program's thread.
  Use it to process a frame once when the camera delivers it, instead of on every program frame:
  a Kinect delivers 30 frames per second, usually fewer than the display draws.
- `flipH` and `flipV`: mirror the image horizontally or vertically.
- `depthMeasurement`: how the depth values in a frame are expressed.
  - `RAW_NORMALIZED` (the default): raw device values scaled to 0–1, so the whole range is visible
    when the frame is drawn.
  - `METERS`: distance in meters, as floating point. Anything farther than 1 meter looks fully
    saturated when the frame is drawn directly, so map it to colors first, as in the example below.
  - `RAW`: the values exactly as the device provides them. With orx-kinect-v1 the frame is an
    unsigned integer texture (`usampler2D` in a shader), and `flipH` and `flipV` aren't applied.

## Usage

This example uses orx-kinect-v1 for the camera and orx-fx for the color map:

```kotlin
import org.openrndr.application
import org.openrndr.draw.colorBuffer
import org.openrndr.extra.depth.camera.DepthCamera
import org.openrndr.extra.depth.camera.DepthMeasurement
import org.openrndr.extra.fx.colormap.TurboColormap
import org.openrndr.extra.kinect.v1.Kinect1

fun main() = application {
    configure { // default resolution of the Kinect v1 depth camera
        width = 640
        height = 480
    }
    program {
        val kinect = extend(Kinect1())
        val device = kinect.openDevice()
        val camera: DepthCamera = device.depthCamera
        camera.flipH = true // to make a mirror
        camera.depthMeasurement = DepthMeasurement.METERS
        val colormap = TurboColormap().apply {
            minValue = 0.5 // meters
            maxValue = 5.0
        }
        val output = colorBuffer(camera.resolution.x, camera.resolution.y)
        camera.onFrameReceived { frame ->
            colormap.apply(frame, output)
        }
        device.depthCamera.enabled = true // starting the stream is specific to the Kinect
        extend {
            drawer.image(output)
        }
    }
}
```

More examples are in the [orx-kinect-v1 demos](../orx-jvm/orx-kinect-v1/src/demo/kotlin).
