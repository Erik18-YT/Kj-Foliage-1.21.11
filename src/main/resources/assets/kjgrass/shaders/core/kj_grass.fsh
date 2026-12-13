#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:fog.glsl>

layout(location = 0) in float sphericalVertexDistance;
layout(location = 1) in float cylindricalVertexDistance;
layout(location = 2) in vec4 vertexColor;
layout(location = 3) in vec2 texUV;

uniform sampler2D Sampler0;   // the block atlas (the tuft sprite lives in it)

layout(location = 0) out vec4 fragColor;

void main() {
    vec3 col = vertexColor.rgb;
    // how many texels of the tuft texture one screen pixel covers (derivatives are taken before any branch)
    vec2 duv = dFdx(texUV);
    vec2 dvv = dFdy(texUV);
    if (texUV.x >= 0.0) {
        // textured tuft: alpha = the leaf mask (the share of the texel the leaf covers), grey = the colour (level 0 only: the atlas gets no mip levels here)
        vec2 sz = vec2(textureSize(Sampler0, 0));
        vec2 fx = duv * sz;
        vec2 fy = dvv * sz;
        float foot = max(dot(fx, fx), dot(fy, fy));   // (texels per pixel)^2
        if (foot <= 1.5) {
            // the texels are as big as the pixels or bigger (near): one tap, the pixels / leaves exactly as drawn, no blending between them
            vec4 tx = textureLod(Sampler0, texUV, 0.0);
            if (tx.a < 0.5) {
                discard;
            }
            col *= tx.rgb;
        } else {
            // smaller than a pixel (far): thin leaves would flicker with a single tap. Four taps spread over the pixel (a rotated grid, never further than
            // 1.5 texels from the centre: the 6 texel gutters of the atlas keep the neighbour sprites out) average the coverage, so a thin leaf gets thinner
            // and steady instead of blinking; a leaf that covers 40% of the pixel is kept
            float k = min(1.0, 3.0 / sqrt(foot));
            vec2 ux = duv * k;
            vec2 uy = dvv * k;
            vec4 acc = vec4(0.0);
            vec4 t0 = textureLod(Sampler0, texUV + ux * 0.125 + uy * 0.375, 0.0);
            vec4 t1 = textureLod(Sampler0, texUV - ux * 0.125 - uy * 0.375, 0.0);
            vec4 t2 = textureLod(Sampler0, texUV + ux * 0.375 - uy * 0.125, 0.0);
            // (round 72) the fourth tap adds 1.0 at most, so if the first three are below 0.6 the pixel is dropped anyway (0.59 keeps a margin for rounding): the same result, one tap less
            if (t0.a + t1.a + t2.a < 0.59) {
                discard;
            }
            vec4 t3 = textureLod(Sampler0, texUV - ux * 0.375 + uy * 0.125, 0.0);
            acc = vec4(t0.rgb * t0.a + t1.rgb * t1.a + t2.rgb * t2.a + t3.rgb * t3.a, t0.a + t1.a + t2.a + t3.a);
            if (acc.a < 1.6) {
                discard;
            }
            col *= acc.rgb / acc.a;
        }
    }

    vec4 color = vec4(col, 1.0);
    // fully inside the fog (the render distance, or a close fog of the weather / another mod): it would only be a patch of the fog colour, and where the terrain is not drawn it floats in the sky
    if ((FogRenderDistanceEnd > 0.0 && cylindricalVertexDistance >= FogRenderDistanceEnd) || (FogEnvironmentalEnd > 0.0 && sphericalVertexDistance >= FogEnvironmentalEnd)) {
        discard;
    }
    fragColor = apply_fog(color, sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, FogColor);
}
