#version 330 compatibility

/*
    The regional weather: clouds, storm cells with their anvils and shelf clouds, and rain shafts,
    raymarched from the eye to the terrain (vanilla or Distant Horizons depth) or to the edge of
    the drawn world, into which they fade. Drawn at half resolution into colortex1 (light
    scattered towards the eye, and what lets through of the scene behind); composite1 smooths it
    and lays it over the scene.
*/

#include "/include/td/td_weather.glsl"
#include "/lib/depth.glsl"

const int shadowMapResolution = 2048;
const float shadowDistance = 128.0;
const float sunPathRotation = -25.0;

/*
const int colortex1Format = RGBA16F;
const vec4 colortex1ClearColor = vec4(0.0, 0.0, 0.0, 1.0);
*/

uniform mat4 gbufferModelViewInverse;
uniform vec3 cameraPosition;
uniform vec3 sunPosition;
uniform vec3 shadowLightPosition;
uniform vec3 skyColor;
uniform float rainStrength;

in vec2 texcoord;

/* RENDERTARGETS: 1 */
layout(location = 0) out vec4 clouds;

void main() {
    if (!td_active()) {
        clouds = vec4(0.0, 0.0, 0.0, 1.0);
        return;
    }

    vec3 viewPos;
    float terrain = td_scene_distance(texcoord, viewPos);
    vec3 dir = normalize(mat3(gbufferModelViewInverse) * viewPos);
    vec3 origin = cameraPosition + gbufferModelViewInverse[3].xyz;

    // light: the sun by day (warmer low down), the moon by night; the sky's own colour
    vec3 sunDir = normalize(mat3(gbufferModelViewInverse) * sunPosition);
    vec3 lightDir = normalize(mat3(gbufferModelViewInverse) * shadowLightPosition);
    float day = smoothstep(-0.06, 0.15, sunDir.y);
    vec3 sun = mix(vec3(1.0, 0.5, 0.25), vec3(1.0, 0.95, 0.88), smoothstep(0.02, 0.4, sunDir.y)) * 2.6;
    vec3 moon = vec3(0.2, 0.25, 0.38) * 0.4;
    vec3 lightColor = mix(moon, sun, day) * (1.0 - 0.5 * rainStrength) * 12.566;
    vec3 sky = mix(vec3(0.02, 0.025, 0.045), max(skyColor, vec3(0.08)) * 0.9 + 0.12, day) * 12.566;

    // random start offsets, fixed per pixel (no flicker without temporal smoothing): far, long steps
    // then show as fine grain, which composite1 blurs away, instead of a regular pattern
    float dither = td_hash(ivec3(gl_FragCoord.xy, 11));

    TdClouds c = td_march(origin, dir, terrain, lightDir, lightColor, sky, 0.0, dither, 64);
    clouds = vec4(c.scattering, c.transmittance);
}
