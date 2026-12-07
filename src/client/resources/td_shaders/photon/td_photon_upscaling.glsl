/*
    Terrain Diffusion (added to a local copy of Photon by the mod's patcher).
    Photon draws its clouds at a quarter of the resolution, one pixel of every 4x4 block a frame
    (d1_clouds), and builds the full picture from the frames before (d2_clouds_upscaling). It
    assumes clouds lie far behind anything on the ground: each block takes the farthest depth in
    it, a pixel of terrain nearer than the clouds keeps none, and the frames before are carried
    along with Photon's own cloud wind. The weather's clouds hang low and their rain reaches the
    ground, so they lie in front of terrain and close to the player too. There the clouds of the
    sky, drawn for the sky pixels of a block, were laid over the trees and cacti in it, and the old
    frames, moved every frame by a wind that was not the weather's, dragged them sideways across
    the terrain and piled up while the player stood still (only moving or turning cleared them):
    a grey, dithered veil over everything with sky behind it.

    While the weather is on (its clouds, or Photon's with its storms), each pixel of a block is now drawn for its own depth
    (d1, td_photon_cloud_depth), and this upscaling takes over:
    - the sky follows the weather's own drift, at the distance of the cloud base;
    - a pixel of terrain keeps only the rain and cloud in front of that terrain: it follows the
      terrain as the camera moves (the rain does not drift away from it), takes only what was drawn
      for terrain at about its own distance, and its history is held within what those show, so
      nothing of the sky can collect on it;
    - the history remembers whether a pixel was sky or terrain and how far, so a pixel that
      changes from one to the other starts afresh.
*/

uniform vec2 uCloudDriftVel;   // how fast the weather's clouds drift (blocks per second, x and z)

// colortex12.y of a terrain pixel: this plus 8 log2(distance + 1) (in blocks); of the sky: its age
const float td_terrain_tag = 128.0;

vec2 td_pixel_uv(ivec2 px) {
    return (vec2(px) + 0.5) * view_pixel_size * rcp(taau_render_scale);
}

// How far the terrain seen in a full-resolution pixel is (blocks), or -1 for the sky
float td_pixel_distance(ivec2 px) {
    px = clamp(px, ivec2(0), ivec2(view_res * taau_render_scale) - 1);
    vec2 puv = td_pixel_uv(px);
    float d = texelFetch(depthtex1, px, 0).x;
#ifdef LOD_MOD_ACTIVE
    float dl = texelFetch(lod_depth_tex_shading, px, 0).x;
    if (is_lod_terrain(d, dl)) {
        return length(screen_to_view_space(vec3(puv, dl), true, true));
    }
#endif
    if (d >= 1.0) {
        return -1.0;
    }
    return length(screen_to_view_space(vec3(puv, d), true));
}

float td_encode_terrain(float dist) {
    return td_terrain_tag + 8.0 * log2(max(dist, 0.0) + 1.0);
}

float td_decode_terrain(float y) {
    return exp2((y - td_terrain_tag) / 8.0) - 1.0;
}

// How well what was drawn for terrain at sample_dist stands for terrain at dist (0..1)
float td_terrain_match(float sample_dist, float dist) {
    if (sample_dist < 0.0) {
        return 0.0;
    }
    return exp(-6.0 * abs(log((sample_dist + 1.0) / (dist + 1.0))));
}

// What was drawn for terrain at sample_dist, as if for terrain at dist: rain thickens with distance
vec4 td_to_distance(vec4 v, float sample_dist, float dist) {
    float t = clamp(v.a, 1e-3, 1.0);
    float t_new = pow(t, clamp((dist + 1.0) / (sample_dist + 1.0), 0.5, 2.0));
    v.rgb *= t < 0.999 ? (1.0 - t_new) / (1.0 - t) : 1.0;
    v.a = t_new;
    return v;
}

void td_upscale_clouds(
    vec2 uv,
    ivec2 dst_texel,
    ivec2 src_texel,
    bool is_hand,
    out vec4 clouds_history,
    out vec3 clouds_data
) {
    const int upscaling = CLOUDS_TEMPORAL_UPSCALING;
    const int checkerboard_area = upscaling * upscaling;
    ivec2 offset_now = clouds_checkerboard_offsets[frameCounter % checkerboard_area];
    ivec2 max_src = ivec2(vec2(textureSize(colortex9, 0).xy) * taau_render_scale - 1.0);

    vec4 own = texelFetch(colortex9, src_texel, 0);
    vec2 own_data = texelFetch(colortex10, src_texel, 0).xy;

    if (is_hand) {
        clouds_history = own;
        clouds_data = vec3(1e6, 0.0, 0.0);
        return;
    }

    float dist = td_pixel_distance(dst_texel);
    bool sky = dist < 0.0;
    // the block's sample this frame was drawn for this very pixel
    bool fresh = src_texel * upscaling + offset_now == dst_texel;

    // What this frame drew around this pixel for the same kind of pixel (sky, or terrain at
    // about this distance), and the range it spans
    vec4 sum = vec4(0.0);
    vec2 sum_data = vec2(0.0);
    float sum_w = 0.0;
    vec4 lo = vec4(1e9), hi = vec4(-1e9);
    for (int y = -1; y <= 1; y++) {
        for (int x = -1; x <= 1; x++) {
            ivec2 t = clamp(src_texel + ivec2(x, y), ivec2(0), max_src);
            ivec2 s = t * upscaling + offset_now;
            float sd = s == dst_texel ? dist : td_pixel_distance(s);
            float match = sky ? float(sd < 0.0) : td_terrain_match(sd, dist);
            if (match < 0.01) {
                continue;
            }
            vec4 v = texelFetch(colortex9, t, 0);
            vec2 vd = texelFetch(colortex10, t, 0).xy;
            if (!sky) {
                v = td_to_distance(v, sd, dist);
                vd.x *= (dist + 1.0) / (sd + 1.0);
            }
            vec2 o = vec2(s - dst_texel);
            float w = match / (1.0 + dot(o, o) / float(checkerboard_area));
            sum += w * v;
            sum_data += w * vd;
            sum_w += w;
            if (match > 0.25) {
                lo = min(lo, v);
                hi = max(hi, v);
            }
        }
    }
    bool have_box = hi.a >= lo.a;
    vec4 spatial = sum_w > 0.0 ? sum / sum_w : (sky ? own : vec4(0.0, 0.0, 0.0, 1.0));
    vec2 spatial_data = sum_w > 0.0 ? sum_data / sum_w : (sky ? own_data : vec2(1e6, 0.0));

    // Where this pixel was in the last frame: terrain stays where it is, the sky's clouds move
    // with the weather's drift at about the distance of the cloud base
    vec3 view_dir = screen_to_view_space(vec3(uv, 1.0), false, false);
    vec3 eye = gbufferModelViewInverse[3].xyz;
    vec3 world_dir = normalize(view_to_scene_space(view_dir) - eye);
    float reach;
    if (sky) {
        float above = uCloudBaseAltitudeY - cameraPosition.y;
        if (abs(world_dir.y) < 0.01) {
            reach = 4000.0;
        } else if ((above > 0.0) == (world_dir.y > 0.0)) {
            reach = abs(above / world_dir.y);
        } else {
            reach = 2000.0 / abs(world_dir.y);
        }
        reach = clamp(reach, 32.0, 1e5);
    } else {
        reach = dist;
    }
    vec3 pos = world_dir * reach + eye;
    if (sky) {
        vec3 drift;
        if (td_replaces_clouds()) {
            drift = vec3(uCloudDriftVel.x, 0.0, uCloudDriftVel.y);
        } else {
            // Photon's own clouds, with the storms in front: its cumulus wind
            const float angle = CLOUDS_CUMULUS_WIND_ANGLE * degree;
            drift = -CLOUDS_CUMULUS_WIND_SPEED * rcp(CLOUDS_SCALE) * float(daylight_cycle_enabled)
                * vec3(cos(angle), 0.0, sin(angle));
        }
        pos -= drift * frameTime;
    }
    vec2 previous_uv = reproject_scene_space(pos, false, false).xy;

    ivec2 history_texel = ivec2(previous_uv * view_res * taau_render_scale);
    vec3 history_data = texelFetch(colortex12, history_texel, 0).xyz;
    // (the sky's history smoothly filtered, but not next to terrain, whose pixels hold only what
    // lies in front of it: there the nearest pixel)
    bool near_terrain = max_of(textureGather(colortex12, previous_uv * taau_render_scale, 1))
        >= td_terrain_tag - 0.5;
    vec4 history = sky && !near_terrain
        ? max0(catmull_rom_filter_fast(colortex11, previous_uv * taau_render_scale, 0.5))
        : texelFetch(colortex11, history_texel, 0);

    bool was_terrain = history_data.y >= td_terrain_tag - 0.5;
    bool disocclusion = clamp01(previous_uv) != previous_uv
        || any(isnan(history))
        || world_age_changed
        || was_terrain != !sky;
    if (!sky && !disocclusion) {
        // a different surface was there (an edge moved across this pixel)
        disocclusion = td_terrain_match(td_decode_terrain(history_data.y), dist) < 0.5;
    }

    float camera_speed = rcp(sqr(frameTime))
        * length_squared(cameraPosition - previousCameraPosition);
    float velocity_factor = 75.0 * camera_speed / max(sqr(reach), eps);
    velocity_factor = velocity_factor / (velocity_factor + 1.0);

    if (!sky) {
        // Terrain: what this frame drew for this pixel (or near it), the history held within what
        // this frame shows for terrain at this distance
        vec4 current = fresh ? own : spatial;
        vec2 current_data = fresh ? own_data : spatial_data;
        if (disocclusion) {
            history = current;
            history_data = vec3(0.0, 0.0, current_data.y);
        } else if (have_box) {
            vec4 margin = 0.1 * (hi - lo) + vec4(vec3(1e-3), 0.02);
            history = clamp(history, lo - margin, hi + margin);
        }
        float history_weight = disocclusion ? 0.0 : (fresh ? 0.75 : 1.0);
        clouds_history = max0(mix(current, history, history_weight));
        // (Photon lays the clouds over terrain farther away than this: always, for what lies
        // in front of the terrain is all this pixel holds)
        clouds_data.x = min(current_data.x, 0.9 * dist);
        clouds_data.y = td_encode_terrain(dist);
        clouds_data.z = mix(current_data.y, history_data.z, history_weight);
        return;
    }

    // The sky, as Photon does it, with the weather's drift and only the sky's samples
    float apparent_distance = own_data.x;
    float ambient_scattering = own_data.y;
    vec4 current = own;
    if (disocclusion) {
        if (!fresh) {
            current = spatial;
            apparent_distance = spatial_data.x;
            ambient_scattering = spatial_data.y;
        }
        history = current;
        history_data = vec3(apparent_distance, 0.0, ambient_scattering);
    } else if (velocity_factor > 0.1 && have_box) {
        history = mix(history, clamp(history, lo, hi), velocity_factor);
    }

    if (!fresh && !disocclusion) {
        current = history;
        apparent_distance = history_data.x;
        ambient_scattering = history_data.z;
    }

    float pixel_age = disocclusion ? 0.0 : max0(history_data.y);
    float history_weight = 1.0 - rcp(max(pixel_age - float(checkerboard_area), 1.0));

#ifndef TAAU
    vec2 pixel_center_offset = 1.0 - abs(fract(previous_uv * view_res) * 2.0 - 1.0);
    float offcenter_rejection = sqrt(pixel_center_offset.x * pixel_center_offset.y);
    history_weight *= mix(1.0, offcenter_rejection, history_weight);
#endif

    clouds_history = max0(mix(current, history, history_weight));
    clouds_data.x = mix(apparent_distance, history_data.x, history_weight);
    clouds_data.y = min(pixel_age + 1.0, float(CLOUDS_ACCUMULATION_LIMIT));
    clouds_data.z = mix(ambient_scattering, history_data.z, history_weight);
}
