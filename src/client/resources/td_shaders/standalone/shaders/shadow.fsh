#version 330 compatibility

const int shadowMapResolution = 2048;
const float shadowDistance = 128.0;
const float sunPathRotation = -25.0;
const bool shadowHardwareFiltering = true;

uniform sampler2D gtexture;

in vec2 texcoord;
in vec4 glcolor;

/* RENDERTARGETS: 0 */
layout(location = 0) out vec4 color;

void main() {
    vec4 albedo = texture(gtexture, texcoord) * glcolor;
    if (albedo.a < 0.1) discard;
    color = albedo;
}
