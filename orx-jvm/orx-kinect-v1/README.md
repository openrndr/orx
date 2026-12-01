# orx-kinect-v1

Kinect V1 RGB and depth camera support.

If using Linux, add the [udev rules](https://github.com/OpenKinect/libfreenect/tree/master/platform/linux/udev) to be able to access the camera without being a root user.

## Example usage

```kotlin
fun main() = application {
    configure { // default resolution of the Kinect v1 depth camera
        width = 640
        height = 480
    }
    program {
        val kinect = extend(Kinect1())
        val device = kinect.openDevice()
        device.depthCamera.flipH = true // to make a mirror
        device.depthCamera.enabled = true
        extend {
            drawer.image(device.depthCamera.currentFrame)
        }
    }
}
```

The depth map is stored in the red channel only, so it is displayed in red tones.

More examples, including color maps, multiple devices, raw depth processing and calibration with
[orx-depth-camera-calibrator](../orx-depth-camera-calibrator), are in [src/demo/kotlin](src/demo/kotlin).
These demos need a connected Kinect, so no screenshots are shown below.
