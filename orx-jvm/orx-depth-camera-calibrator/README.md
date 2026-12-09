# orx-depth-camera-calibrator

Depth camera calibration helper.

Adjust depth and transformation matrices when using one or more depth cameras.

A depth camera in an installation is rarely mounted exactly where the software expects it:
the image has to be shifted, rotated and scaled to line up with the projection or the room,
and the range of depths to react to has to be tuned on site. `DepthCameraCalibrator` is an
extension that provides those settings per camera, lets you tune them with the keyboard or
with [orx-gui](https://github.com/openrndr/orx/tree/master/orx-jvm/orx-gui), and shows a
calibration view while you do it.

It works with any `DepthCamera` from
[orx-depth-camera](https://github.com/openrndr/orx/tree/master/orx-depth-camera), such as
the one provided by [orx-kinect-v1](https://github.com/openrndr/orx/tree/master/orx-jvm/orx-kinect-v1).

## Usage

```kotlin
val camera = device.depthCamera
// the calibrator requires depth measured in meters
camera.depthMeasurement = DepthMeasurement.METERS

val calibrator = DepthCameraCalibrator(this, camera)

val gui = GUI()
calibrator.addControlsTo(gui)
extend(gui)

calibrator.onCalibrationChange { calibration ->
    // pass the depth range on to whatever processes the depth image
    myFilter.minDepth = calibration.minDepth
    myFilter.maxDepth = calibration.maxDepth
}
extend(calibrator)

extend {
    val calibration = calibrator.getCalibration(camera)
    // draw with the offset, rotation and scale of this camera applied
    drawer.isolatedWithCalibration(calibration) {
        image(outputBuffer, calibration.position, calibration.width, calibration.height)
    }
}

// the calibrator has no key of its own for showing the calibration view
keyboard.keyDown.listen {
    if (it.name == "k") calibrator.enabled = !calibrator.enabled
}
```

The order matters:

 - Pass all cameras to the constructor: `DepthCameraCalibrator(this, camera1, camera2)`.
   Each one must already be set to `DepthMeasurement.METERS`.
 - Call `addControlsTo(gui)` before `extend(gui)`.
 - Call `onCalibrationChange` after `extend(gui)`, so the callback is not triggered again
   for every parameter the GUI restores at startup. The callback is called once for each
   camera when it is registered, and afterwards whenever a value changes.
 - Call `extend(calibrator)` after `extend(gui)`, otherwise the calibration view is drawn on
   top of the GUI.

See [Kinect1Demo10DepthCameraCalibration.kt](https://github.com/openrndr/orx/blob/master/orx-jvm/orx-kinect-v1/src/demo/kotlin/Kinect1Demo10DepthCameraCalibration.kt)
for a complete program.

## Calibration view

While `calibrator.enabled` is true, the depth image of every camera is drawn over the
program with the Turbo colormap, mapped to the range between the camera's `minDepth` and
`maxDepth` and with its calibration applied. This makes it easy to see what each camera
captures and where it ends up on screen.

## Settings

Each camera has a `Calibration`, obtained with `getCalibration(camera)`:

| Setting | Meaning | Keys |
|---|---|---|
| `offset` | position of the image, relative to the window height | arrow keys |
| `rotation` | rotation of the image in degrees | `l` / `r` |
| `scale` | scale of the image | `-` / `=` |
| `minDepth` | nearest depth of interest, in meters | `a` / `s` |
| `maxDepth` | farthest depth of interest, in meters | `d` / `f` |
| `flipH`, `flipV` | mirror the camera image | |
| `tuneWithKeyboard` | whether the keys above affect this camera | |

`1` / `2` and `3` / `4` change `minDepth` and `maxDepth` of all cameras at once. Depths
change one centimeter per key press. Keys only work while the calibration view is shown.

With several cameras, turn `tuneWithKeyboard` off in the GUI for all but the one you are
adjusting. The GUI also has a reset button per camera, and since the settings are GUI
parameters they can be saved and loaded with the GUI.

`Calibration` also provides `position`, `width` and `height`: the rectangle that fits the
camera image to the height of the window, centered on the origin, for drawing inside
`isolatedWithCalibration`.
