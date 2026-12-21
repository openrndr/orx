// adapted from https://github.com/kosua20/Rendu/blob/master/resources/common/shaders/screens/convolution-pyramid/fill-boundary.frag

#version 330

in vec2 v_texCoord0;
uniform sampler2D tex0; // difference between target and source
uniform sampler2D tex1; // mask

out vec4 o_output;

/** Output the difference, with an alpha of 1, only on the boundary of the mask: the pixels inside it that have a
 neighbor outside it. Both images are known there, also when the source is transparent outside the mask. */
void main(){

    o_output = vec4(0.0);

    bool inMask = textureLod(tex1, v_texCoord0, 0.0).r == 1.0;
    bool nextToOutside =
        textureLodOffset(tex1, v_texCoord0, 0.0, ivec2( 1, 0)).r != 1.0 ||
        textureLodOffset(tex1, v_texCoord0, 0.0, ivec2( 0, 1)).r != 1.0 ||
        textureLodOffset(tex1, v_texCoord0, 0.0, ivec2(-1, 0)).r != 1.0 ||
        textureLodOffset(tex1, v_texCoord0, 0.0, ivec2( 0,-1)).r != 1.0;

    if (inMask && nextToOutside) {
        o_output.rgb = textureLod(tex0, v_texCoord0, 0.0).rgb;
        o_output.a = 1.0;
    }
}
