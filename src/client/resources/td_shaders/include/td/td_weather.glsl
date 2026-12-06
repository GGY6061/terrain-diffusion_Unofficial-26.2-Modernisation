/*
    Terrain Diffusion: regional weather for shader packs.

    Include once per program, after #version. Needs GLSL 1.30 or later. Declares only its own
    uniforms (all named u...), and its functions are all named td_..., so it can sit next to any
    pack's code. The Terrain Diffusion mod sets the uniforms through Iris; without the mod they are
    0 and td_active() is false, so a pack can fall back to its own weather.

    Coordinates are world block coordinates (cameraPosition + player-space position); heights are
    block y. A block is uWorldScaleMetersPerBlock metres wide and tall.

    uWeatherGridTex, one texel per grid cell, linear filtering, clamped:
        R  cloud density and storm intensity, 0..1
        G  height of the cloud tops: 0 at uCloudBaseAltitudeY, 1 at uCloudTopAltitudeY (anvils)
        B  rain or snow reaching the ground (rain shafts), 0..1
        A  air temperature at the ground, (degC + 40) / 80; below 0.5 it is freezing
    It covers the square from uWeatherGridOriginXZ to uWeatherGridOriginXZ + uWeatherGridWorldSize
    and moves with the weather. It reaches beyond uDhRenderDistanceBlocks, and at least 40 km:
    clouds and storms stay in sight far beyond the drawn terrain.

    This file is part of the Terrain Diffusion mod (MIT licence).
*/

#if !defined TD_WEATHER_GLSL
#define TD_WEATHER_GLSL
#define TD_WEATHER

uniform sampler2D uWeatherGridTex;
uniform vec2 uWeatherGridOriginXZ;
uniform float uWeatherGridWorldSize;      // 0 while there is no regional weather
uniform float uWorldScaleMetersPerBlock;  // 5 at scale 6, 15 at scale 2
uniform float uCloudBaseAltitudeY;        // cloud base (lifting condensation level)
uniform float uCloudTopAltitudeY;         // tropopause: the highest storm tops
uniform float uSeaLevelY;
uniform float uDhRenderDistanceBlocks;    // how far the world is drawn (Distant Horizons, else view distance)
uniform vec2 uWindVector;                 // mean wind where the player is, m/s (x east, y = world z south)
uniform float uWindGust;                  // how far the gust now exceeds the mean, m/s
uniform vec3 uLightningFlashPos;          // where the last flash lit the cloud
uniform float uLightningFlashIntensity;   // 0..1
uniform float uWeatherActive;             // 1 when the world runs Terrain Diffusion's regional weather
uniform vec4 uWeatherHere;                // over the player: cloud (R), cloud tops (G), degC, humidity 0..1
uniform vec2 uCloudDriftXZ;               // how far the clouds have drifted (blocks), for noise
uniform vec2 uWindOffsetXZ;               // how far the air near the ground has moved (blocks), wraps
uniform float uWindPhase;                 // flutter phase in cycles, faster in more wind, wraps

// --- basics ---------------------------------------------------------------------------------

float td_saturate(float x) { return clamp(x, 0.0, 1.0); }
float td_lstep(float a, float b, float x) { return clamp((x - a) / (b - a), 0.0, 1.0); }
float td_mpb() { return max(uWorldScaleMetersPerBlock, 0.05); }

// Whether there is regional weather to draw.
bool td_active() { return uWeatherGridWorldSize > 0.0; }

// How far the world is drawn, in blocks (at least 256).
float td_horizon() { return max(uDhRenderDistanceBlocks, 256.0); }

// 1 nearby, fading to 0 towards the edge of the drawn world (no hard cut at the last chunk).
float td_horizon_fade(float horizontal_distance) {
    float d = td_horizon();
    return 1.0 - smoothstep(0.8 * d, 1.1 * d, horizontal_distance);
}

// How far the clouds reach (blocks): to the grid's edge, where they fade out, and at least as far
// as the drawn world.
float td_cloud_reach() { return max(td_horizon(), td_active() ? 0.5 * uWeatherGridWorldSize : 0.0); }

vec2 td_grid_uv(vec2 xz) { return (xz - uWeatherGridOriginXZ) / max(uWeatherGridWorldSize, 1.0); }

// 1 inside the grid, fading to 0 over its outer eighth: where a pack's own weather takes over.
float td_grid_weight(vec2 xz) {
    if (!td_active()) return 0.0;
    vec2 uv = td_grid_uv(xz);
    vec2 d = min(uv, 1.0 - uv);
    return smoothstep(0.0, 0.12, min(d.x, d.y));
}

// The weather at world (x, z): RGBA as in the texture, with RGB fading out at the grid's edge.
vec4 td_sample(vec2 xz) {
    if (!td_active()) return vec4(0.0, 0.0, 0.0, 0.6);
    vec4 w = textureLod(uWeatherGridTex, td_grid_uv(xz), 0.0);
    return vec4(w.rgb * td_grid_weight(xz), w.a);
}

float td_celsius(vec4 w) { return w.a * 80.0 - 40.0; }

// Height of the cloud tops (block y) for a sample.
float td_cloud_top(vec4 w) { return mix(uCloudBaseAltitudeY, uCloudTopAltitudeY, w.g); }

// Direction the wind blows towards (x, z), never zero.
vec2 td_wind_dir() {
    float l = length(uWindVector);
    return l > 0.01 ? uWindVector / l : vec2(0.8, 0.6);
}

// --- noise ----------------------------------------------------------------------------------

uvec3 td_pcg3(uvec3 v) {
    v = v * 1664525u + 1013904223u;
    v.x += v.y * v.z; v.y += v.z * v.x; v.z += v.x * v.y;
    v ^= v >> 16u;
    v.x += v.y * v.z; v.y += v.z * v.x; v.z += v.x * v.y;
    return v;
}

float td_hash(ivec3 c) { return float(td_pcg3(uvec3(c)).x) * (1.0 / 4294967296.0); }

// Value noise, 0..1.
float td_noise(vec3 p) {
    vec3 i = floor(p);
    vec3 f = p - i;
    vec3 u = f * f * (3.0 - 2.0 * f);
    ivec3 c = ivec3(i);
    float a = td_hash(c), b = td_hash(c + ivec3(1, 0, 0));
    float d = td_hash(c + ivec3(0, 1, 0)), e = td_hash(c + ivec3(1, 1, 0));
    float g = td_hash(c + ivec3(0, 0, 1)), h = td_hash(c + ivec3(1, 0, 1));
    float k = td_hash(c + ivec3(0, 1, 1)), l = td_hash(c + ivec3(1, 1, 1));
    return mix(mix(mix(a, b, u.x), mix(d, e, u.x), u.y), mix(mix(g, h, u.x), mix(k, l, u.x), u.y), u.z);
}

// 2D value noise repeating every 256 cells, 0..1 (for patterns that slide with a wrapping offset).
float td_noise2_wrap(vec2 p) {
    vec2 i = floor(p);
    vec2 f = p - i;
    vec2 u = f * f * (3.0 - 2.0 * f);
    ivec2 c = ivec2(i);
    float a = td_hash(ivec3(c & 255, 7)), b = td_hash(ivec3((c + ivec2(1, 0)) & 255, 7));
    float d = td_hash(ivec3((c + ivec2(0, 1)) & 255, 7)), e = td_hash(ivec3((c + ivec2(1, 1)) & 255, 7));
    return mix(mix(a, b, u.x), mix(d, e, u.x), u.y);
}

// Up to three octaves; detail 0 gives one.
float td_fbm(vec3 p, float detail) {
    float v = td_noise(p);
    if (detail < 0.5) return v;
    v = v * 0.6 + td_noise(p * 2.03 + 17.1) * 0.27;
    v += td_noise(p * 4.11 + 41.7) * 0.13;
    return v;
}

// --- cloud and precipitation ----------------------------------------------------------------

// Extinction of thick cloud and of heavy rain (per metre).
const float TD_CLOUD_EXTINCTION = 0.035;
const float TD_RAIN_EXTINCTION = 0.0016;

/*
    Cloud and precipitation density at world position p (blocks): x cloud (0..1), y rain or
    snow (0..1).

    deep_only 1: only deep cloud (towering storms, their anvils and shelf clouds) and the rain
    shafts, for packs that draw ordinary cumulus themselves; 0: every cloud from the base up.
    detail 0 is cheaper (shadows, far away).
*/
vec2 td_density(vec3 p, float deep_only, float detail) {
    if (!td_active()) return vec2(0.0);
    float mpb = td_mpb();
    vec4 w = td_sample(p.xz);
    float base = uCloudBaseAltitudeY;
    float span = max(uCloudTopAltitudeY - base, 1.0);
    float z = p.y - base;                       // blocks above the cloud base
    vec2 q = p.xz - uCloudDriftXZ;              // noise moves with the clouds
    vec2 wind = td_wind_dir();
    float cloud = 0.0, rain = 0.0;

    // the cloud itself: a flat base, billowing up to a rounded top; storms tower and bulge
    float deep = smoothstep(0.12, 0.3, w.g);
    float storm = smoothstep(0.35, 0.7, w.g);
    float keep = mix(1.0, deep, deep_only);
    float top = w.g * span;
    if (z > 0.0 && z < top && w.r * keep > 0.01) {
        float h = z / max(top, 1.0);
        float profile = smoothstep(0.0, 0.04, h) * (1.0 - smoothstep(mix(0.4, 0.65, storm), 1.0, h));
        vec3 m = vec3(q.x, p.y, q.y) * mpb;     // metres
        // cells a few kilometres across (bigger for storms), changing shape with height
        float n = td_noise(m / mix(2200.0, 4500.0, storm));
        float d = w.r * profile * 1.6 - n * (0.8 - 0.3 * storm) - 0.12 * (1.0 - w.r);
        if (d > -0.3) {
            // billows: cauliflower edges, eaten away most where the cloud is thin
            float b = detail > 0.5
                ? td_noise(m / 650.0 + 13.7) * 0.6 + td_noise(m / 240.0 + 41.3) * 0.28 + td_noise(m / 90.0 + 7.1) * 0.12
                : 0.5;
            d -= (b - 0.25) * 0.5 * (1.0 - td_saturate(d * 1.4));
        }
        cloud = td_saturate(d * 1.6) * keep;
    }

    // the anvil: blown downwind from a storm's top, just under the tropopause
    if (z > 0.76 * span && z < span) {
        float reach = 14000.0 / mpb;
        vec4 a1 = td_sample(p.xz - wind * 0.45 * reach), a2 = td_sample(p.xz - wind * reach);
        float a = max(max(smoothstep(0.55, 0.85, w.g) * w.r, smoothstep(0.55, 0.85, a1.g) * a1.r),
                      0.6 * smoothstep(0.55, 0.85, a2.g) * a2.r);
        if (a > 0.01) {
            float hb = (z - 0.76 * span) / (0.24 * span);
            float profile = smoothstep(0.0, 0.4, hb) * (1.0 - smoothstep(0.7, 1.0, hb));
            float n = td_noise(vec3(q.x * mpb / 3500.0, p.y * mpb / 900.0, q.y * mpb / 3500.0));
            cloud = max(cloud, td_saturate(a * profile * 1.4 - 0.45 * n) * 0.8);
        }
    }

    // the shelf cloud: tiers hanging below the base along the gust front ahead of a storm's rain
    if (z < 0.04 * span && z > -900.0 / mpb) {
        vec4 core = td_sample(p.xz - wind * (2600.0 / mpb));
        float s = smoothstep(0.4, 0.75, core.g) * smoothstep(0.25, 0.65, core.b) * (1.0 - 0.75 * w.b);
        if (s > 0.01) {
            float zm = z * mpb;                                     // metres from the base
            float n = td_noise(vec3(q * (mpb / 1800.0), 3.7).xzy);
            float bottom = -700.0 * s * (0.6 + 0.4 * n);
            float d = smoothstep(bottom, bottom + 220.0, zm) * (1.0 - smoothstep(-50.0, 140.0, zm));
            float tiers = 0.65 + 0.35 * sin(zm * 0.032 + n * 7.0);  // the shelf's layered look
            cloud = max(cloud, s * d * tiers);
        }
    }

    // rain shafts below the base, slanted by the wind; light rain evaporates on the way (virga)
    if (z < 0.0 && w.b > 0.01) {
        float below = -z * mpb;                                     // metres under the base
        float height = max((base - uSeaLevelY) * mpb, 300.0);
        float reach = mix(0.35, 1.25, smoothstep(0.05, 0.45, w.b)) * height;
        float fall = 1.0 - smoothstep(0.55 * reach, reach, below);
        vec2 sq = (q + wind * (-z) * 0.3) * mpb;
        float n = td_noise(vec3(sq.x / 800.0, p.y * mpb / 7000.0, sq.y / 800.0)) * 0.75
                + td_noise(vec3(sq.x / 200.0, p.y * mpb / 3000.0, sq.y / 200.0)) * 0.25;
        float shafts = smoothstep(0.7 - 0.45 * w.b, 1.0 - 0.3 * w.b, n + 0.3 * w.b);
        rain = w.b * fall * mix(0.3, 1.0, shafts);
    }
    return vec2(cloud, rain);
}

// Extinction (per block) for a density from td_density; snow (cold) blocks more light than rain.
float td_extinction(vec2 d, float celsius) {
    float snow = 1.0 - td_lstep(-1.0, 2.0, celsius);
    return (d.x * TD_CLOUD_EXTINCTION + d.y * TD_RAIN_EXTINCTION * (1.0 + 1.5 * snow)) * td_mpb();
}

/*
    How much sunlight (or moonlight) gets through the regional clouds to world position p,
    coming from light_dir (world space, pointing at the light). 1 when clear.
*/
float td_sun_transmittance(vec3 p, vec3 light_dir, float deep_only) {
    if (!td_active() || light_dir.y < 0.01) return 1.0;
    float lo = max(p.y, uCloudBaseAltitudeY - 900.0 / td_mpb());
    float hi = uCloudTopAltitudeY;
    if (lo >= hi) return 1.0;
    float t0 = (lo - p.y) / light_dir.y, t1 = (hi - p.y) / light_dir.y;
    const int STEPS = 6;
    float dt = (t1 - t0) / float(STEPS);
    float od = 0.0;
    for (int i = 0; i < STEPS; i++) {
        vec3 s = p + light_dir * (t0 + (float(i) + 0.5) * dt);
        od += td_density(s, deep_only, 0.0).x * TD_CLOUD_EXTINCTION * td_mpb() * dt;
    }
    return exp(-0.35 * od);   // light scattered forwards through cloud still arrives in part
}

// A cheaper, softer cloud shadow from the grid alone (three texture reads, no noise), for vertex shaders.
float td_sun_transmittance_fast(vec3 p, vec3 light_dir) {
    if (!td_active() || light_dir.y < 0.01) return 1.0;
    float base = uCloudBaseAltitudeY, span = max(uCloudTopAltitudeY - base, 1.0);
    float od = 0.0;
    for (int i = 0; i < 3; i++) {
        float lo = base + span * (i == 0 ? 0.0 : (i == 1 ? 0.1 : 0.35));
        float hi = base + span * (i == 0 ? 0.1 : (i == 1 ? 0.35 : 1.0));
        float h = max(0.5 * (lo + hi), p.y);
        vec4 w = td_sample(p.xz + light_dir.xz * ((h - p.y) / light_dir.y));
        float inside = td_saturate((td_cloud_top(w) - lo) / (hi - lo));
        od += w.r * inside * (hi - lo) / light_dir.y * td_mpb() * TD_CLOUD_EXTINCTION * 0.5;
    }
    return exp(-0.35 * od);
}

// How much the sky's light is dimmed under the clouds over world (x, z): 1 clear, ~0.25 under a supercell.
float td_ambient_dim(vec2 xz) {
    vec4 w = td_sample(xz);
    float thickness = w.r * (0.35 + 2.2 * w.g);
    return mix(1.0, 0.25, 1.0 - exp(-1.2 * thickness));
}

// The same over the player, without a texture lookup (cheap, for per-frame colours).
float td_ambient_dim_here() {
    if (uWeatherActive < 0.5) return 1.0;
    float thickness = uWeatherHere.x * (0.35 + 2.2 * uWeatherHere.y);
    return mix(1.0, 0.25, 1.0 - exp(-1.2 * thickness));
}

// --- raymarching ----------------------------------------------------------------------------

struct TdClouds {
    vec3 scattering;      // light scattered towards the viewer
    float transmittance;  // of what lies behind
    float depth;          // apparent distance (blocks), large when nothing was hit
    float ambient;        // share of sky light, for packs that add their own flashes
};

float td_hg(float c, float g) {
    float g2 = g * g;
    return (1.0 - g2) / (12.5663706 * pow(1.0 + g2 - 2.0 * g * c, 1.5));
}

/*
    Raymarches the regional clouds, storms and rain shafts from world position origin along dir
    (normalised), up to max_distance blocks (the terrain; negative for open sky) and never past
    the drawn world, which it fades into.

    light_dir/light_color: the sun or the moon; sky_color: light from the sky (both linear,
    in the pack's units). steps: 24 to 64.
*/
TdClouds td_march(vec3 origin, vec3 dir, float max_distance, vec3 light_dir, vec3 light_color,
                  vec3 sky_color, float deep_only, float dither, int steps) {
    TdClouds r = TdClouds(vec3(0.0), 1.0, 1e7, 0.0);
    if (!td_active()) return r;
    float mpb = td_mpb();
    float lo = min(uSeaLevelY, uCloudBaseAltitudeY) - 64.0, hi = uCloudTopAltitudeY;

    // the slab between the lowest rain and the highest anvil
    float t0 = 0.0, t1 = 1e8;
    if (abs(dir.y) > 1e-5) {
        float a = (lo - origin.y) / dir.y, b = (hi - origin.y) / dir.y;
        t0 = max(0.0, min(a, b));
        t1 = max(a, b);
    } else if (origin.y < lo || origin.y > hi) {
        return r;
    }
    float horizontal = length(dir.xz);
    t1 = min(t1, td_cloud_reach() / max(horizontal, 1e-3));
    if (max_distance >= 0.0) t1 = min(t1, max_distance);
    if (t1 <= t0) return r;

    float cos_theta = dot(dir, light_dir);
    float phase = mix(td_hg(cos_theta, 0.65), td_hg(cos_theta, -0.2), 0.3);
    const float ISO = 0.0795775;   // 1 / 4 pi
    float phase1 = mix(phase, ISO, 0.5);
    vec3 flash_color = vec3(0.75, 0.8, 1.0) * 60.0 * uLightningFlashIntensity;
    float day = smoothstep(-0.05, 0.1, light_dir.y);
    float weight = 0.0, weighted = 0.0;

    for (int i = 0; i < steps; i++) {
        // steps grow with distance: fine near the viewer, coarse far away
        float f0 = (float(i) + dither) / float(steps), f1 = (float(i) + 1.0 + dither) / float(steps);
        float ta = mix(t0, t1, f0 * f0), tb = mix(t0, t1, min(f1 * f1, 1.0));
        float dt = tb - ta;
        if (dt <= 0.0) continue;
        vec3 p = origin + dir * ta;
        float metres = ta * mpb;
        float detail = metres < 9000.0 ? 1.0 : 0.0;
        vec2 d = td_density(p, deep_only, detail);
        if (d.x + d.y < 1e-3) continue;
        vec4 w = td_sample(p.xz);
        float celsius = td_celsius(w);
        float sigma = td_extinction(d, celsius);
        float step_t = exp(-sigma * dt);

        // light from the sun through the cloud above, in growing steps (metres: 80, 240, 720, 2160)
        float od = 0.0, seg = 80.0 / mpb, along = 0.0;
        for (int j = 0; j < 4; j++) {
            vec2 dl = td_density(p + light_dir * (along + 0.5 * seg), deep_only, 0.0);
            od += td_extinction(dl, celsius) * seg;
            along += seg;
            seg *= 3.0;
        }
        // light scattered many times inside the cloud still gets through (octaves of ever weaker
        // extinction, ever less directional)
        float sun = exp(-od) * phase + 0.5 * exp(-0.3 * od) * phase1 + 0.25 * exp(-0.09 * od) * ISO;
        // skylight: dimmed by all the cloud overhead, so storm bases and their rain are dark
        float above = max(td_cloud_top(w) - p.y, 0.0) * mpb * w.r;
        float sky_t = 0.12 + 0.88 * exp(-above * 0.00035);
        float rain_share = d.y / max(d.x + d.y, 1e-4);
        float albedo = mix(0.98, 0.7, rain_share);
        vec3 s = light_color * (sun * day) + sky_color * (sky_t * ISO);
        float flash = exp(-length((p - uLightningFlashPos) * mpb) / 3500.0);
        s += flash_color * flash * ISO;
        s *= albedo;
        // far clouds fade into the haze of the sky
        s = mix(s, sky_color * ISO, 1.0 - exp(-metres / 60000.0));

        r.scattering += r.transmittance * (1.0 - step_t) * s;
        r.ambient += r.transmittance * (1.0 - step_t) * sky_t * ISO;
        float hit = r.transmittance * (1.0 - step_t);
        weighted += hit * ta;
        weight += hit;
        r.transmittance *= step_t;
        if (r.transmittance < 0.01) break;
    }
    if (weight > 0.0) r.depth = weighted / weight;
    return r;
}

// --- wind -----------------------------------------------------------------------------------

/*
    How a plant or leaf vertex at world position p sways in the wind (blocks). Use the same call
    in gbuffers_terrain and in the shadow pass, so the shadows move with the plants.

    exposure: 0 sheltered .. 1 in the open, e.g. skylight squared, halved for leaves.
    tall_top: the top half of a two-block plant (bends further).

    The lean grows with the wind speed plus gusts and saturates in a gale; gust patches sweep
    across the land with the wind, and the flutter quickens as the wind rises.
*/
vec3 td_wind_displacement(vec3 p, float exposure, bool tall_top) {
    float speed = length(uWindVector) + uWindGust;
    vec2 dir = td_wind_dir();
    vec2 side = vec2(-dir.y, dir.x);

    float gust = td_noise2_wrap((p.xz - uWindOffsetXZ) / 18.0);
    gust = gust * gust * (3.0 - 2.0 * gust);

    float lean = 0.5 * (1.0 - exp(-speed / 11.0)) * (0.5 + 0.9 * gust);
    float amp = min(0.025 + 0.0045 * speed, 0.14) * (0.6 + 0.8 * gust);

    float ph = 6.2831853 * uWindPhase;
    float k = dot(p, vec3(1.37, 0.71, 1.13));
    float along = sin(ph + k) + 0.5 * sin(2.0 * ph + 1.7 * k);
    float across = sin(3.0 * ph + 2.3 * k + 1.1) * 0.6;

    vec3 offset = vec3(dir.x, 0.0, dir.y) * (lean + amp * along) + vec3(side.x, 0.0, side.y) * (amp * across);
    offset.y = -0.35 * lean * lean - 0.2 * amp * abs(along);    // the top dips as it bends
    if (tall_top) offset *= 1.8;
    return offset * exposure;
}

#endif // TD_WEATHER_GLSL
