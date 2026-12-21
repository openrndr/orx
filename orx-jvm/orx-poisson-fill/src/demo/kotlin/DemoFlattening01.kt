import org.openrndr.application
import org.openrndr.draw.ColorType
import org.openrndr.draw.Filter2to2
import org.openrndr.draw.colorBuffer
import org.openrndr.draw.filterShaderFromCode
import org.openrndr.draw.loadImage
import org.openrndr.poissonfill.Divergence
import org.openrndr.poissonfill.Gradient
import org.openrndr.poissonfill.LaplacianIntegrator

/**
 * Keeps the gradients where the brightness changes by at least [threshold] from one pixel to the next,
 * and clears the others.
 */
class KeepEdges : Filter2to2(filterShaderFromCode("""
    #version 330
    in vec2 v_texCoord0;
    uniform sampler2D tex0;
    uniform sampler2D tex1;
    uniform float threshold;
    layout(location = 0) out vec4 o_x;
    layout(location = 1) out vec4 o_y;

    void main() {
        vec3 x = texture(tex0, v_texCoord0).rgb;
        vec3 y = texture(tex1, v_texCoord0).rgb;
        const vec3 luminance = vec3(0.2126, 0.7152, 0.0722);
        float keep = step(threshold, length(vec2(dot(x, luminance), dot(y, luminance))));
        o_x = vec4(x * keep, 1.0);
        o_y = vec4(y * keep, 1.0);
    }
""".trimIndent(), "keep-edges")) {
    var threshold: Double by parameters
}

/**
 * Demonstrates texture flattening in the gradient domain. `Gradient` turns the photo into gradients,
 * `KeepEdges` clears the weak ones, and `Divergence` and `LaplacianIntegrator` turn what is left
 * back into an image. Fine texture, like the out-of-focus grass, flattens out, while strong edges,
 * like the cheetah's spots, stay.
 *
 * The gradients are computed into buffers 2 pixels wider and taller than the photo, so that they
 * include the 1-pixel black border around the photo, which the integrator needs.
 *
 * If the mouse pointer is on the right half of the window, the photo is shown as it is.
 */
fun main() = application {
    configure {
        width = 640
        height = 480
    }
    program {
        val photo = loadImage("demo-data/images/image-001.png")
        fun buffer() = colorBuffer(photo.width + 2, photo.height + 2, type = ColorType.FLOAT32)

        val x = buffer()
        val y = buffer()
        Gradient().apply(photo, x, y)

        val edgesX = buffer()
        val edgesY = buffer()
        val keepEdges = KeepEdges()
        keepEdges.threshold = 0.05
        keepEdges.apply(x, y, edgesX, edgesY)

        val field = buffer()
        Divergence().apply(edgesX, edgesY, field)
        val flattened = LaplacianIntegrator(photo.width, photo.height).process(field)

        extend {
            if (mouse.position.x < width / 2.0) {
                drawer.image(flattened)
            } else {
                drawer.image(photo)
            }
        }
    }
}
