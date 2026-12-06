/*
    Terrain Diffusion (added to a local copy of Photon by the mod's patcher).
    Photon's low cloud layer takes its coverage from the regional weather where there is some,
    and its own everywhere else (the two blend at the edge of the weather grid). Deep storms,
    their anvils and the rain shafts are drawn by td_photon_storms.glsl.
*/

float clouds_cumulus_local_coverage(vec2 pos) {
    float photon = td_photon_local_coverage(pos);

    // pos: cloud-space metres from the camera; CLOUDS_SCALE of them per block
    vec2 world_xz = cameraPosition.xz + pos / CLOUDS_SCALE;
    float weight = td_grid_weight(world_xz);
    if (weight <= 0.0) return photon;

    vec4 w = textureLod(uWeatherGridTex, td_grid_uv(world_xz), 0.0);

    // Photon's cloud shape noise, moving with the regional clouds
    vec2 shape_pos = (world_xz - uCloudDriftXZ) * CLOUDS_SCALE;
    float shape = texture(noisetex, (0.000027 / CLOUDS_CUMULUS_SIZE) * shape_pos).w;

    float cover = clamp(w.r * 1.15, 0.0, 1.0);
    float ours = linear_step(1.0 - cover, 1.0, shape);
    ours = mix(ours, cover, 0.8 * smoothstep(0.6, 0.95, cover));   // overcast: a closed deck

    return mix(photon, ours, weight);
}
