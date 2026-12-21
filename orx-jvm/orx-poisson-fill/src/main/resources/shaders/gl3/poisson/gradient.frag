#version 330

uniform sampler2D tex0;
uniform vec2 targetSize;
layout(location = 0) out vec4 o_x;
layout(location = 1) out vec4 o_y;

/** The color of the input at [pixel], black outside the input. */
vec3 color(ivec2 pixel, ivec2 size) {
    if (pixel.x < 0 || pixel.y < 0 || pixel.x >= size.x || pixel.y >= size.y) {
        return vec3(0.0);
    }
    return texelFetch(tex0, pixel, 0).rgb;
}

/** The gradients of an input RGB image, with black around it: per pixel, the step to the neighbor on its right and the
 step to the neighbor below it. Below is down the image as it is drawn, which is down a row in the texture. A target
 larger than the input holds the input in its middle, so a target 2 pixels wider and taller also gets the steps into
 the 1px black border around it. */
void main() {
    ivec2 size = textureSize(tex0, 0);
    ivec2 offset = (ivec2(targetSize) - size) / 2;
    ivec2 pixel = ivec2(floor(gl_FragCoord.xy)) - offset;

    vec3 c = color(pixel, size);
    o_x = vec4(color(pixel + ivec2(1, 0), size) - c, 1.0);
    o_y = vec4(color(pixel - ivec2(0, 1), size) - c, 1.0);
}
