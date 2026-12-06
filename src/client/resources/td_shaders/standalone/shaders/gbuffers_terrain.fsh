#version 330 compatibility

#include "/include/td/td_weather.glsl"
#include "/lib/sway.glsl"

const bool shadowHardwareFiltering = true;

uniform sampler2D gtexture;
uniform sampler2D lightmap;
uniform sampler2DShadow shadowtex0;
uniform float alphaTestRef;
uniform float far;
uniform vec3 fogColor;
uniform vec3 sunPosition;
uniform vec3 shadowLightPosition;

in vec2 texcoord;
in vec2 lmcoord;
in vec4 glcolor;
in vec3 shadowClip;
in float sunFacing;
in float cloudLight;
in float ambientDim;
in float viewDistance;

/*
const int colortex4Format = RG8;
const vec4 colortex4ClearColor = vec4(0.0, 0.0, 0.0, 0.0);
*/

/* RENDERTARGETS: 0,4 */
layout(location = 0) out vec4 color;
layout(location = 1) out vec4 sunShare;   // the direct light's share and the sky's reach, for cloud shadows

float shadowVisibility() {
    vec3 s = pack_distort(shadowClip) * 0.5 + 0.5;
    if (any(lessThan(s, vec3(0.0))) || any(greaterThan(s, vec3(1.0)))) return 1.0;
    return texture(shadowtex0, vec3(s.xy, s.z - 0.0005));
}

void main() {
    vec4 albedo = texture(gtexture, texcoord) * glcolor;
    if (albedo.a < alphaTestRef) discard;

    // vanilla lighting, with the sunlit share taken away in shadow, under clouds and under storms
    vec3 light = texture(lightmap, lmcoord).rgb;
    float sky = pack_skylight(lmcoord);
    float sun = sunFacing * (sunFacing > 0.0 ? shadowVisibility() : 0.0) * cloudLight;
    float shade = mix(0.6, 1.0, sun) * ambientDim;
    vec3 c = albedo.rgb * light * mix(1.0, shade, sky * sky);

    // haze towards the edge of the drawn world, so it ends without a hard edge
    float horizon = uDhRenderDistanceBlocks > 0.0 ? uDhRenderDistanceBlocks : far;
    c = mix(c, fogColor, smoothstep(0.55 * horizon, horizon, viewDistance));

    color = vec4(c, albedo.a);
    sunShare = vec4(sun, sky * sky, 0.0, 1.0);
}
