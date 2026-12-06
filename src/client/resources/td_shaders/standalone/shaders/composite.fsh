#version 330 compatibility

/*
    The regional weather over the finished scene: clouds, storm cells with their anvils and shelf
    clouds, and rain shafts, raymarched from the eye to the terrain (vanilla or Distant Horizons
    depth) or to the edge of the drawn world, into which they fade.
*/

#include "/include/td/td_weather.glsl"

const int shadowMapResolution = 2048;
const float shadowDistance = 128.0;
const float sunPathRotation = -25.0;

uniform sampler2D colortex0;
uniform sampler2D depthtex0;
uniform mat4 gbufferProjectionInverse;
uniform mat4 gbufferModelViewInverse;
uniform vec3 cameraPosition;
uniform vec3 sunPosition;
uniform vec3 shadowLightPosition;
uniform vec3 skyColor;
uniform float rainStrength;
uniform int frameCounter;

#ifdef DISTANT_HORIZONS
uniform sampler2D dhDepthTex0;
uniform mat4 dhProjectionInverse;
#endif

in vec2 texcoord;

/* RENDERTARGETS: 0 */
layout(location = 0) out vec4 color;

vec3 unproject(mat4 projectionInverse, float depth) {
    vec4 v = projectionInverse * vec4(vec3(texcoord, depth) * 2.0 - 1.0, 1.0);
    return v.xyz / v.w;
}

void main() {
    vec3 scene = texture(colortex0, texcoord).rgb;
    if (!td_active()) {
        color = vec4(scene, 1.0);
        return;
    }

    // how far the terrain is along this pixel (negative: open sky)
    float depth = texture(depthtex0, texcoord).r;
    vec3 viewPos = unproject(gbufferProjectionInverse, depth);
    float terrain = depth < 1.0 ? length(viewPos) : -1.0;
#ifdef DISTANT_HORIZONS
    if (depth >= 1.0) {
        float dhDepth = texture(dhDepthTex0, texcoord).r;
        if (dhDepth < 1.0) {
            viewPos = unproject(dhProjectionInverse, dhDepth);
            terrain = length(viewPos);
        }
    }
#endif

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

    float dither = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))) + 0.618034 * float(frameCounter % 64));

    TdClouds clouds = td_march(origin, dir, terrain, lightDir, lightColor, sky, 0.0, dither, 40);
    color = vec4(scene * clouds.transmittance + clouds.scattering, 1.0);
}
