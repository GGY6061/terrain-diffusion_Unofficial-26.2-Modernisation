/*
    Terrain Diffusion (added to a local copy of Photon by the mod's patcher).
    Storm cells, their anvils, shelf clouds and rain shafts from the regional weather, raymarched
    out to the edge of the drawn world (Distant Horizons included) and blended with Photon's own
    cloud layers like one more layer.
*/

CloudsResult td_draw_storms(
    vec3 air_viewer_pos,
    vec3 ray_dir,
    vec3 clear_sky,
    float distance_to_terrain,
    float dither
) {
    if (!td_active()) {
        return clouds_not_hit;
    }

    // Photon's cloud space (metres, CLOUDS_SCALE per block, from the planet's centre) to world blocks
    float altitude = (length(air_viewer_pos) - planet_radius) / CLOUDS_SCALE;
    vec3 origin = vec3(
        cameraPosition.x + air_viewer_pos.x / CLOUDS_SCALE,
        SEA_LEVEL + altitude,
        cameraPosition.z + air_viewer_pos.z / CLOUDS_SCALE
    );
    float max_distance
        = distance_to_terrain >= 0.0 ? distance_to_terrain / CLOUDS_SCALE : -1.0;

    // light, as Photon lights its cumulus
    bool moonlit = sun_dir.y < -0.04;
    vec3 light_dir = moonlit ? moon_dir : sun_dir;
    vec3 base_pos = vec3(
        0.0,
        planet_radius + max(uCloudBaseAltitudeY - SEA_LEVEL, 0.0) * CLOUDS_SCALE,
        0.0
    );
    vec3 light_color
        = sunlight_color * atmosphere_transmittance(base_pos, light_dir);
    light_color = atmosphere_post_processing(light_color);
    light_color *= moonlit ? moon_color : sun_color;

#if defined PROGRAM_DEFERRED0
    const int steps = 20;
#else
    const int steps = 40;
#endif

    TdClouds c = td_march(
        origin,
        ray_dir,
        max_distance,
        light_dir,
        light_color,
        sky_color,
        1.0,
        dither,
        steps
    );
    if (c.transmittance > 0.999) {
        return clouds_not_hit;
    }

    float apparent_distance = c.depth * CLOUDS_SCALE;
    vec3 scattering = clouds_aerial_perspective(
        c.scattering,
        c.transmittance,
        air_viewer_pos,
        air_viewer_pos + ray_dir * apparent_distance,
        ray_dir,
        clear_sky
    );

    return CloudsResult(
        vec4(scattering, c.ambient),
        c.transmittance,
        apparent_distance
    );
}

CloudsResult draw_clouds(
    vec3 air_viewer_pos,
    vec3 ray_dir,
    vec3 clear_sky,
    float distance_to_terrain,
    float dither
) {
    CloudsResult result = td_photon_draw_clouds(
        air_viewer_pos,
        ray_dir,
        clear_sky,
        distance_to_terrain,
        dither
    );
    return blend_layers(
        result,
        td_draw_storms(
            air_viewer_pos,
            ray_dir,
            clear_sky,
            distance_to_terrain,
            dither
        )
    );
}
