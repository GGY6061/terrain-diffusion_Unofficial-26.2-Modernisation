/*
    Terrain Diffusion (added to a local copy of Photon by the mod's patcher).
    The regional clouds block the sun too, so their shadows move over vanilla and Distant
    Horizons terrain. While they replace Photon's clouds, their shadow (every layer) is the
    cloud shadow map; otherwise the storms' is multiplied into Photon's.
*/

void td_photon_shadow(inout float shadow, inout float shadow_cumulus_only, vec3 cloud_pos) {
    if (!td_active()) {
        return;
    }
    vec3 p = vec3(
        cameraPosition.x + cloud_pos.x / CLOUDS_SCALE,
        SEA_LEVEL + (length(cloud_pos) - planet_radius) / CLOUDS_SCALE,
        cameraPosition.z + cloud_pos.z / CLOUDS_SCALE
    );
    if (td_replaces_clouds()) {
        float s = td_cloud_shadows() ? td_ground_shadow(p, light_dir, 10, 0.5) : 1.0;
        shadow = s;
        shadow_cumulus_only = s;
    } else {
        shadow *= td_sun_transmittance(p, light_dir, 1.0);
    }
}
