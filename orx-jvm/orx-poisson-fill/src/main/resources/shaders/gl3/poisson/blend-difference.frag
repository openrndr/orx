#version 330

in vec2 v_texCoord0;
uniform sampler2D tex0; // target image
uniform sampler2D tex1; // source image

out vec4 o_output;

/** The signed difference target - source, of the colors with their alpha divided out. Needs a float target to keep
 the negative values. */
void main() {
    vec4 targetColor = textureLod(tex0, v_texCoord0, 0.0);
    vec4 sourceColor = textureLod(tex1, v_texCoord0, 0.0);
    vec3 t = targetColor.a > 0.0 ? targetColor.rgb / targetColor.a : vec3(0.0);
    vec3 s = sourceColor.a > 0.0 ? sourceColor.rgb / sourceColor.a : vec3(0.0);
    o_output = vec4(t - s, 1.0);
}
