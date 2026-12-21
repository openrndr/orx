// adapted from https://github.com/kosua20/Rendu/blob/master/resources/common/shaders/screens/convolution-pyramid/laplacian.frag
#version 330

uniform sampler2D tex0;
uniform vec2 targetSize;
out vec4 o_output;

/** The color of the input at [pixel], black outside the input. */
vec3 color(ivec2 pixel, ivec2 size) {
    if (pixel.x < 0 || pixel.y < 0 || pixel.x >= size.x || pixel.y >= size.y) {
        return vec3(0.0);
    }
    return texelFetch(tex0, pixel, 0).rgb;
}

/** Compute the Laplacian field of an input RGB image, with black around it. A target larger than the input holds the
 input in its middle, so a target 2 pixels wider and taller also gets the field of the 1px black border around it. */
void main(){
    ivec2 size = textureSize(tex0, 0);
    ivec2 offset = (ivec2(targetSize) - size) / 2;
    ivec2 pixel = ivec2(floor(gl_FragCoord.xy)) - offset;

    vec3 div = 4.0 * color(pixel, size)
        - color(pixel + ivec2(1, 0), size)
        - color(pixel - ivec2(1, 0), size)
        - color(pixel + ivec2(0, 1), size)
        - color(pixel - ivec2(0, 1), size);

    o_output.rgb = div;
    o_output.a = 1.0;
}
