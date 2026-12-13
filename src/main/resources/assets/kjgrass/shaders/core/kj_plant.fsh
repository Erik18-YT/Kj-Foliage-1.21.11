#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:fog.glsl>

layout(location = 0) in float sphericalVertexDistance;
layout(location = 1) in float cylindricalVertexDistance;
layout(location = 2) in vec4 vertexColor;
layout(location = 3) in vec2 texCoord0;

uniform sampler2D Sampler0;   // the block atlas

layout(location = 0) out vec4 fragColor;

void main() {
    vec4 color = texture(Sampler0, texCoord0);
    if (color.a < 0.5) {
        discard;
    }
    color *= vertexColor;
    // fully inside the fog (the render distance, or a close fog of the weather / another mod): it would only be a patch of the fog colour, and where the terrain is not drawn it floats in the sky
    if ((FogRenderDistanceEnd > 0.0 && cylindricalVertexDistance >= FogRenderDistanceEnd) || (FogEnvironmentalEnd > 0.0 && sphericalVertexDistance >= FogEnvironmentalEnd)) {
        discard;
    }
    fragColor = apply_fog(color, sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, FogColor);
}
