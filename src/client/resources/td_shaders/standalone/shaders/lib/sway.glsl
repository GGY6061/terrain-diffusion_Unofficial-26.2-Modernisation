// Which blocks sway and how (ids from block.properties). The same call in gbuffers_terrain and
// shadow, so the shadows of plants move with them.
vec3 pack_sway(vec3 world_pos, float block_id, bool top_vertex, float skylight) {
    int id = int(block_id + 0.5);
    float exposure = skylight * skylight;
    if (id == 10001 || id == 10002) return top_vertex ? td_wind_displacement(world_pos, exposure, false) : vec3(0.0);
    if (id == 10003) return td_wind_displacement(world_pos, exposure, top_vertex);
    if (id == 10004) return td_wind_displacement(world_pos, exposure * 0.45, false);
    return vec3(0.0);
}

// Shadow map distortion: more resolution near the player. Used when drawing and reading the map.
vec3 pack_distort(vec3 clip) {
    float f = length(clip.xy) * 0.85 + 0.15;
    return vec3(clip.xy / f, clip.z * 0.25);
}

// Sky light, 0..1, from the vanilla light map coordinate.
float pack_skylight(vec2 lmcoord) {
    return clamp((lmcoord.y * 16.0 - 0.5) / 15.0, 0.0, 1.0);
}
