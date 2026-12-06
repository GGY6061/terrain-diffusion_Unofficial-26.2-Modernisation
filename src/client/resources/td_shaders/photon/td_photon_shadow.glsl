/*
    Terrain Diffusion (added to a local copy of Photon by the mod's patcher).
    The regional storms block the sun too: their optical depth along the light, multiplied into
    Photon's cloud shadow map, so their shadows move over vanilla and Distant Horizons terrain.
*/

float td_storm_shadow(vec3 cloud_pos) {
    if (!td_active()) {
        return 1.0;
    }
    vec3 p = vec3(
        cameraPosition.x + cloud_pos.x / CLOUDS_SCALE,
        SEA_LEVEL + (length(cloud_pos) - planet_radius) / CLOUDS_SCALE,
        cameraPosition.z + cloud_pos.z / CLOUDS_SCALE
    );
    return td_sun_transmittance(p, light_dir, 1.0);
}
