#version 330 compatibility

/*
    Lays the half-resolution clouds from composite over the scene, smoothed over 3 x 3 of their
    texels; texels that see something at another distance (a tree in front of a cloud, the sky
    beside a hill) count for little, so edges stay sharp. The clouds' shadow, smoothed the same
    way, takes the direct light's share (colortex4, from the terrain) away from the scene first.
*/

#include "/include/td/td_weather.glsl"
#include "/lib/depth.glsl"

uniform sampler2D colortex0;
uniform sampler2D colortex1;
uniform sampler2D colortex2;
uniform sampler2D colortex4;
uniform float viewWidth;
uniform float viewHeight;

in vec2 texcoord;

/* RENDERTARGETS: 0 */
layout(location = 0) out vec4 color;

void main() {
    vec3 scene = texture(colortex0, texcoord).rgb;
    if (!td_active()) {
        color = vec4(scene, 1.0);
        return;
    }
    vec3 viewPos;
    float here = td_scene_distance(texcoord, viewPos);
    if (here < 0.0) here = 1e6;

    vec2 size = floor(vec2(viewWidth, viewHeight) * 0.5);
    vec2 p = texcoord * size - 0.5;
    ivec2 centre = ivec2(floor(p + 0.5));
    vec4 sum = vec4(0.0);
    float weights = 0.0, shade = 0.0;
    for (int y = -1; y <= 1; y++) {
        for (int x = -1; x <= 1; x++) {
            ivec2 k = clamp(centre + ivec2(x, y), ivec2(0), ivec2(size) - 1);
            vec2 off = vec2(k) - p;
            float w = exp(-dot(off, off) * 0.9);
            float there = td_scene_distance((vec2(k) + 0.5) / size, viewPos);
            if (there < 0.0) there = 1e6;
            w *= exp(-abs(there - here) / (0.04 * min(here, there) + 1.0));
            sum += texelFetch(colortex1, k, 0) * w;
            shade += texelFetch(colortex2, k, 0).r * w;
            weights += w;
        }
    }
    vec4 clouds = weights > 1e-4 ? sum / weights : texture(colortex1, texcoord);
    // the cloud shadow: of the light the terrain got (0.6 of it without the sun, all with it,
    // where the sky reaches), the sun's share is dimmed
    if (td_cloud_shadows()) {
        float shadow = weights > 1e-4 ? shade / weights : texture(colortex2, texcoord).r;
        vec2 share = texture(colortex4, texcoord).rg;
        float got = 0.6 + 0.4 * share.r;
        scene *= mix(1.0, (0.6 + 0.4 * share.r * shadow) / got, share.g);
    }
    vec3 lit = scene * clouds.a + clouds.rgb;
    // sunlit cloud tops roll off softly instead of clipping to flat white (the scene alone is untouched)
    vec3 soft = mix(lit, 0.8 + 0.2 * (1.0 - exp(-(lit - 0.8) / 0.2)), step(0.8, lit));
    color = vec4(mix(lit, soft, 1.0 - clouds.a), 1.0);
}
