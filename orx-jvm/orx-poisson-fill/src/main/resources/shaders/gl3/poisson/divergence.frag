#version 330

uniform sampler2D tex0; // steps to the right, as gradient.frag writes them
uniform sampler2D tex1; // steps down
uniform vec2 targetSize;
out vec4 o_output;

/** The step in [steps] at [pixel]. Zero outside the input, and for the steps that leave it: the steps to the right in
 its last column and the steps down in its bottom row, which is texture row 0. */
vec3 stepAt(sampler2D steps, ivec2 pixel, ivec2 size, ivec2 direction) {
    ivec2 next = pixel + direction;
    if (pixel.x < 0 || pixel.y < 0 || pixel.x >= size.x || pixel.y >= size.y
            || next.x < 0 || next.y < 0 || next.x >= size.x || next.y >= size.y) {
        return vec3(0.0);
    }
    return texelFetch(steps, pixel, 0).rgb;
}

/** The divergence of the gradients, negated to match the sign of laplacian.frag: for the gradients of an image, the
 field laplacian.frag computes for that image. As the steps that leave the input are left out, the field adds up to
 zero, whatever the gradients hold. A target larger than the input holds the field of the input in its middle. */
void main() {
    ivec2 size = textureSize(tex0, 0);
    ivec2 offset = (ivec2(targetSize) - size) / 2;
    ivec2 pixel = ivec2(floor(gl_FragCoord.xy)) - offset;

    ivec2 right = ivec2(1, 0);
    ivec2 down = ivec2(0, -1);

    // the steps out of this pixel minus the steps into it, from the pixels to its left and above it
    vec3 div = stepAt(tex0, pixel, size, right) - stepAt(tex0, pixel - right, size, right)
        + stepAt(tex1, pixel, size, down) - stepAt(tex1, pixel - down, size, down);

    o_output = vec4(-div, 1.0);
}
