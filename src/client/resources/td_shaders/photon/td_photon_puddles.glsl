/*
    Terrain Diffusion (added to a local copy of Photon by the mod's patcher).
    Wet ground and puddles that dry after the rain. Photon's puddles follow Iris' wetness, which
    follows the rain level; under the regional weather they follow the water the mod keeps on the
    ground around the player instead (uGroundWater): rain wets surfaces within a few game minutes
    and fills the hollows; afterwards sun, wind and dry air dry them, wet surfaces first, the
    puddles later, shrinking into the deepest hollows. Without the regional weather Photon's own
    puddles are drawn.
*/

uniform vec2 uGroundWater;   // x how wet surfaces are 0..1, y how full the puddles are 0..1

bool get_rain_puddles(
    vec3 world_pos,
    vec3 flat_normal,
    vec2 light_levels,
    float porosity,
    uint material_mask,
    inout vec3 normal,
    inout vec3 albedo,
    inout vec3 f0,
    inout float roughness,
    inout float ssr_multiplier
) {
    if (uWeatherActive < 0.5) {
        return td_photon_get_rain_puddles(
            world_pos, flat_normal, light_levels, porosity, material_mask,
            normal, albedo, f0, roughness, ssr_multiplier
        );
    }

#ifndef RAIN_PUDDLES
    return false;
#endif

    if (material_mask == MATERIAL_LEAVES) {
        return false;
    }

    // only where the rain reaches: open to the sky, away from torches (Photon's own test)
    float exposed = biome_may_rain * (1.0 - cube(light_levels.x))
        * linear_step(14.0 / 15.0, 1.0, light_levels.y);
    float wet = clamp01(uGroundWater.x) * exposed;
    float fill = clamp01(uGroundWater.y);
    if (wet < eps && fill < eps) {
        return false;
    }

    // the ground's relief in Photon's puddle noise: high where the hollows are
    float relief = texture(noisetex, world_pos.xz * 0.025).w;

    // puddles shrink into the deepest hollows as they dry
    float level = mix(0.62, 0.45, sqrt(fill));

    // damp surfaces dry first on the high spots; a damp rim stays round the puddles
    float damp = clamp01((wet - 0.5 * (1.0 - relief)) / 0.3);
    damp = max(damp, linear_step(level - 0.12, level, relief) * min(1.0, 3.0 * fill) * exposed);
    albedo *= 1.0 - 0.45 * porosity * damp;                                // soaked soil and sand darken
    roughness = mix(roughness, roughness * 0.35, damp * (1.0 - porosity)); // wet stone shines
    float puddle = fill > eps ? linear_step(level, level + 0.04, relief) : 0.0;
    puddle *= step(0.99, flat_normal.y) * exposed;

    if (puddle < eps) {
        return damp > eps;
    }

    const float puddle_f0 = 0.02;
    const float puddle_roughness = 0.002;

    albedo *= 1.0 - 0.67 * porosity * puddle;
    puddle *= 1.0 - porosity;
    albedo *= 1.0 - 0.33 * puddle;

    f0 = max(f0, mix(f0, vec3(puddle_f0), puddle));
    roughness = mix(roughness, puddle_roughness, puddle);   // a mirror only where the water is
    ssr_multiplier = max(ssr_multiplier, puddle);

    // ripples while it rains
    const float h = 0.1;
    float ripple0 = get_ripple_height(world_pos.xz);
    float ripple1 = get_ripple_height(world_pos.xz + vec2(h, 0.0));
    float ripple2 = get_ripple_height(world_pos.xz + vec2(0.0, h));

    vec3 ripple_normal = vec3(ripple1 - ripple0, ripple2 - ripple0, h);
    ripple_normal.xy *= 0.05
        * smoothstep(0.0, 0.1, abs(dot(flat_normal, normalize(world_pos - cameraPosition))));
    ripple_normal = normalize(ripple_normal).xzy;

    normal = mix(normal, flat_normal, puddle);
    normal = mix(normal, ripple_normal, puddle * rainStrength);
    normal = normalize_safe(normal);

    return true;
}
