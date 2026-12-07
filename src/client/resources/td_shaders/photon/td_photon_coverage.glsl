/*
    Terrain Diffusion (added to a local copy of Photon by the mod's patcher).
    Photon's low cloud layer takes its coverage from the regional weather where there is some,
    and its own everywhere else (the two blend at the edge of the weather: of the far grid, about
    300 km out, or of the near grid where there is no far one). Deep storms, their anvils and the
    rain shafts are drawn by td_photon_storms.glsl.
*/

float clouds_cumulus_local_coverage(vec2 pos) {
    float photon = td_photon_local_coverage(pos);
    // pos: cloud-space metres from the camera; CLOUDS_SCALE of them per block
    vec2 world_xz = cameraPosition.xz + pos / CLOUDS_SCALE;
    vec4 w;
    float weight;
    if (td_active()) {
        // the near page, blending into the far page beyond it (weight: how much the weather covers)
        w = td_paged(uWeatherGridTex, 0.0, 1.0, world_xz, weight);
        if (weight <= 0.0) return photon;
    } else if (uWeatherActive > 0.5) {
        // the regional weather runs but no grid is over the player (for a moment): the cover where the
        // player stands everywhere, not Photon's own (which, with the weather's humidity, is overcast
        // in any humid climate)
        w = vec4(uWeatherHere.x, 0.0, 0.0, 0.0);
        weight = 1.0;
    } else {
        return photon;
    }

    // Photon's cloud shape noise, moving with the regional clouds
    vec2 shape_pos = (world_xz - uCloudDriftXZ) * CLOUDS_SCALE;
    float shape = texture(noisetex, (0.000027 / CLOUDS_CUMULUS_SIZE) * shape_pos).w;

    // as much of the sky covered as the weather says (scattered, broken, overcast; not all or
    // nothing): the shape noise (about normal, mean 0.535, sd 0.086) made about uniform, then
    // the cloud where it stands in the top `cover` of it, from 0.3 at its edge (about where
    // Photon's billows leave anything) to solid inside
    float cover = clamp(w.r, 0.0, 1.0);
    float u = 1.0 / (1.0 + exp((0.535 - shape) / 0.0474));
    float ours = clamp((u - (1.0 - cover)) / 0.35 + 0.3, 0.0, 1.0) * step(0.005, cover);

    return mix(photon, ours, weight);
}
