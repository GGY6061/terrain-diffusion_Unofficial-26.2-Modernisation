#version 330 compatibility

#include "/include/td/td_weather.glsl"

uniform sampler2D lightmap;
uniform float far;
uniform vec3 fogColor;

in vec4 glcolor;
in vec2 lmcoord;
in float sunFacing;
in float cloudLight;
in float ambientDim;
in float viewDistance;

/* RENDERTARGETS: 0,4 */
layout(location = 0) out vec4 color;
layout(location = 1) out vec4 sunShare;   // the direct light's share and the sky's reach, for cloud shadows

void main() {
    // the chunks the game draws itself cover this; Distant Horizons only beyond them
    if (viewDistance < 0.9 * far) discard;

    vec3 light = texture(lightmap, lmcoord).rgb;
    float sky = clamp((lmcoord.y * 16.0 - 0.5) / 15.0, 0.0, 1.0);
    float shade = mix(0.6, 1.0, sunFacing * cloudLight) * ambientDim;
    vec3 c = glcolor.rgb * light * mix(1.0, shade, sky * sky);

    float horizon = max(uDhRenderDistanceBlocks, far);
    c = mix(c, fogColor, smoothstep(0.55 * horizon, horizon, viewDistance));
    color = vec4(c, glcolor.a);
    sunShare = vec4(sunFacing * cloudLight, sky * sky, 0.0, 1.0);
}
