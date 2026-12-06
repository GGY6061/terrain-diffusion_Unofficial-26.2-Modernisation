#version 330 compatibility

/*
    The regional weather: clouds, storm cells with their anvils and shelf clouds, and rain shafts,
    raymarched from the eye to the terrain (vanilla or Distant Horizons depth) or to the edge of
    the drawn world, into which they fade. Drawn at half resolution into colortex1 (light
    scattered towards the eye, and what lets through of the scene behind), with the clouds'
    shadow on what the pixel sees into colortex2; composite1 smooths both and lays them over the
    scene.
*/

#include "/include/td/td_weather.glsl"
#include "/lib/depth.glsl"

const int shadowMapResolution = 2048;
const float shadowDistance = 128.0;
const float sunPathRotation = -25.0;

/*
const int colortex1Format = RGBA16F;
const vec4 colortex1ClearColor = vec4(0.0, 0.0, 0.0, 1.0);
const int colortex2Format = R8;
const vec4 colortex2ClearColor = vec4(1.0, 1.0, 1.0, 1.0);
*/

uniform mat4 gbufferModelViewInverse;
uniform vec3 cameraPosition;
uniform vec3 sunPosition;
uniform vec3 shadowLightPosition;
uniform vec3 skyColor;
uniform vec3 fogColor;
uniform float rainStrength;

in vec2 texcoord;

/* RENDERTARGETS: 1,2 */
layout(location = 0) out vec4 clouds;
layout(location = 1) out vec4 shadow;

void main() {
    shadow = vec4(1.0);
    if (!td_active()) {
        clouds = vec4(0.0, 0.0, 0.0, 1.0);
        return;
    }

    vec3 viewPos;
    float terrain = td_scene_distance(texcoord, viewPos);
    vec3 dir = normalize(mat3(gbufferModelViewInverse) * viewPos);
    vec3 origin = cameraPosition + gbufferModelViewInverse[3].xyz;

    // light: the sun by day (coloured by the air it crossed, td_sun_tint), the moon by night;
    // the sky's own colour, and the haze far clouds fade into
    vec3 sunDir = normalize(mat3(gbufferModelViewInverse) * sunPosition);
    vec3 lightDir = normalize(mat3(gbufferModelViewInverse) * shadowLightPosition);
    bool sunlit = dot(lightDir, sunDir) > 0.0;
    float day = smoothstep(-0.06, 0.15, sunDir.y);
    vec3 lightColor = (sunlit ? vec3(1.0, 0.97, 0.92) * 2.6 : vec3(0.2, 0.25, 0.38) * 0.4)
                    * (1.0 - 0.5 * rainStrength) * 12.566;
    vec3 sky = mix(vec3(0.02, 0.025, 0.045), max(skyColor, vec3(0.08)) * 0.9 + 0.12, day) * 12.566;
    vec3 haze = mix(vec3(0.02, 0.025, 0.045), max(fogColor, vec3(0.08)), day) * 12.566;

    // random start offsets, fixed per pixel (no flicker without temporal smoothing): far, long steps
    // then show as fine grain, which composite1 blurs away, instead of a regular pattern
    float dither = td_hash(ivec3(gl_FragCoord.xy, 11));

    int steps = clamp(int(uCloudQuality.x), 24, 128);
    int lightSteps = clamp(int(uCloudQuality.y), 2, 8);
    float detail = clamp(uCloudQuality.z, 0.0, 1.0);
    TdClouds c = td_render_clouds(origin, dir, terrain, lightDir, lightColor, sky, haze, 0.0, dither,
                                  steps, lightSteps, detail, sunlit);
    clouds = vec4(c.scattering, c.transmittance);

    // the clouds' shadow on the ground (detailed cloud shadows; otherwise the terrain's vertices
    // take a cheaper one from the weather grid)
    if (td_cloud_shadows() && terrain >= 0.0) {
        vec3 p = origin + dir * terrain;
        shadow = vec4(td_ground_shadow(p, lightDir, lightSteps + 2, dither));
    }
}
