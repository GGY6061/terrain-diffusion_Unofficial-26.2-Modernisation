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
    // Photon draws the map on the plane through the player that faces the light. Away from the
    // sun that plane climbs (d sin e cos e blocks at d blocks, the sun e above the horizon), above
    // a low cloud base within a few hundred blocks, and the weather's shadows count only the cloud
    // above the point they are given: there the shadows were lost. Every point below the cloud
    // base on one ray of sunlight has the same shadow, so take it from below the base (terrain
    // above the base fades out of the map in get_cloud_shadows).
    float y_low = uCloudBaseAltitudeY - 1.0;
    if (p.y > y_low && light_dir.y > 0.01) {
        p -= light_dir * ((p.y - y_low) / light_dir.y);
    }
    if (td_replaces_clouds()) {
        float s = td_cloud_shadows() ? td_ground_shadow(p, light_dir, 10, 0.5) : 1.0;
        shadow = s;
        shadow_cumulus_only = s;
    } else {
        shadow *= td_sun_transmittance(p, light_dir, 1.0);
    }
}
