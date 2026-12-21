#version 330

in vec2 v_texCoord0;

uniform sampler2D tex0; // membrane
uniform sampler2D tex1; // target image
uniform sampler2D tex2; // source image
uniform sampler2D tex3; // mask
uniform sampler2D tex4; // soft mask

uniform float softMaskGain;
out vec4 o_output;

/** Inside the mask, the source shifted by the membrane, which makes it match the target along the edge of the mask.
 Outside it, the target. */
void main(){

    vec4 targetColor = textureLod(tex1, v_texCoord0, 0.0);
    float mask = textureLod(tex3, v_texCoord0, 0.0).r == 1.0 ? 1.0 : 0.0;
    float softMask = textureLod(tex4, v_texCoord0, 0.0).r;

    // divide the alpha out, as blend-difference.frag does
    vec4 sourceColor = textureLod(tex2, v_texCoord0, 0.0);
    vec3 source = sourceColor.a > 0.0 ? sourceColor.rgb / sourceColor.a : vec3(0.0);

    vec4 membraneColor = textureLod(tex0, v_texCoord0, 0.0);
    vec3 membrane = membraneColor.rgb / membraneColor.a;

    vec3 blend = membrane + source;

    o_output.rgb = mix(targetColor.rgb, blend, mask * clamp(softMask * softMaskGain, 0.0, 1.0));
    o_output.a = 1.0;
}
