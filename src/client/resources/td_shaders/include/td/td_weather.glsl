/*
    Terrain Diffusion: regional weather for shader packs.

    Include once per program, after #version. Needs GLSL 1.30 or later. Declares only its own
    uniforms (all named u...), and its functions are all named td_..., so it can sit next to any
    pack's code. The Terrain Diffusion mod sets the uniforms through Iris; without the mod they are
    0 and td_active() is false, so a pack can fall back to its own weather.

    Coordinates are world block coordinates (cameraPosition + player-space position); heights are
    block y. A block is uWorldScaleMetersPerBlock metres wide and tall.

    uWeatherGridTex, one texel per grid cell, linear filtering, clamped:
        R  cloud cover of the low and towering cloud, and storm intensity, 0..1
        G  height of the cloud tops: 0 at uCloudBaseAltitudeY, 1 at uCloudTopAltitudeY (anvils)
        B  rain or snow reaching the ground (rain shafts), 0..1
        A  air temperature at the ground, (degC + 40) / 80; below 0.5 it is freezing
    uCloudLayersTex, the same cells, two grids side by side; the left one:
        R  form of the low cloud: 0 heaps (cumulus), 0.5 a lumpy layer (stratocumulus), 1 a smooth
           sheet (stratus; nimbostratus where it rains)
        G  middle cloud, 3 to 6 km: altocumulus, altostratus where thick or near rain, 0..1
        B  high cloud, 7 to 12 km: cirrus, cirrostratus where thick, cirrocumulus in patches, 0..1
        A  lenticular (wave) clouds downwind of mountains in a strong, stable wind, 0..1
    the right one: R anvil cover (thunderstorm tops blown downwind), GBA reserved.
    Both cover the square from uWeatherGridOriginXZ to uWeatherGridOriginXZ + uWeatherGridWorldSize
    and move with the weather. They reach beyond uDhRenderDistanceBlocks, and at least 40 km:
    clouds and storms stay in sight far beyond the drawn terrain.

    uCloudShapeTex and uCloudDetailTex are tiling 3D noise (see the mod's CloudNoise): R
    Perlin-Worley and GBA cellular noise at 4, 8 and 16 cells; and RGB cellular noise at 4, 8 and
    16 cells, A Perlin noise.

    This file is part of the Terrain Diffusion mod (MIT licence).
*/

#if !defined TD_WEATHER_GLSL
#define TD_WEATHER_GLSL
#define TD_WEATHER
#define TD_CLOUD_TYPES

uniform sampler2D uWeatherGridTex;
uniform sampler2D uCloudLayersTex;
uniform sampler3D uCloudShapeTex;
uniform sampler3D uCloudDetailTex;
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
uniform vec2 uCloudUpperWind;             // wind at the cloud tops (m/s): cirrus streaks and anvils follow it
uniform vec4 uCloudQuality;               // x view steps, y light steps, z fine detail 0..1
uniform vec4 uCloudOptions;               // x shadows on the ground 0/1, y reach (blocks), z noise ready 0/1, w replace the pack's clouds 0/1

// --- basics ---------------------------------------------------------------------------------

float td_saturate(float x) { return clamp(x, 0.0, 1.0); }
float td_lstep(float a, float b, float x) { return clamp((x - a) / (b - a), 0.0, 1.0); }
float td_remap(float v, float lo, float hi, float new_lo, float new_hi) {
    return new_lo + (v - lo) / max(hi - lo, 1e-5) * (new_hi - new_lo);
}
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
// as the drawn world; no further than the player's setting.
float td_cloud_reach() {
    float r = max(td_horizon(), td_active() ? 0.5 * uWeatherGridWorldSize : 0.0);
    return uCloudOptions.y > 0.0 ? min(r, max(uCloudOptions.y, td_horizon())) : r;
}

// How far td_render_clouds draws (blocks): the setting, else 150 km, where the haze hides all.
float td_far_reach() {
    float r = uCloudOptions.y > 0.0 ? uCloudOptions.y : 150000.0 / max(uWorldScaleMetersPerBlock, 0.05);
    return max(r, td_horizon());
}

vec2 td_grid_uv(vec2 xz) { return (xz - uWeatherGridOriginXZ) / max(uWeatherGridWorldSize, 1.0); }

// 1 inside the grid, fading to 0 over its outer eighth: where a pack's own weather takes over.
float td_grid_weight(vec2 xz) {
    if (!td_active()) return 0.0;
    vec2 uv = td_grid_uv(xz);
    vec2 d = min(uv, 1.0 - uv);
    return smoothstep(0.0, 0.12, min(d.x, d.y));
}

// Whether the grid's weather goes on past its edge (to the horizon, as at the edge) rather than
// fading out there for a pack's own weather to take over. On while td_render_clouds draws all layers.
bool td_beyond = false;

// The weather at world (x, z): RGBA as in the texture, with RGB fading out at the grid's edge.
vec4 td_sample(vec2 xz) {
    if (!td_active()) return vec4(0.0, 0.0, 0.0, 0.6);
    vec4 w = textureLod(uWeatherGridTex, td_grid_uv(xz), 0.0);
    return td_beyond ? w : vec4(w.rgb * td_grid_weight(xz), w.a);
}

// uCloudLayersTex holds two grids side by side: the layers (left), the anvils (right).
vec2 td_layers_uv(vec2 xz, float half_index) {
    float n = float(textureSize(uCloudLayersTex, 0).y);
    vec2 uv = clamp(td_grid_uv(xz), vec2(0.5 / n), vec2(1.0 - 0.5 / n));
    return vec2((uv.x + half_index) * 0.5, uv.y);
}

// The cloud layers at world (x, z), as in uCloudLayersTex, fading out at the grid's edge.
vec4 td_layers(vec2 xz) {
    if (!td_active()) return vec4(0.5, 0.0, 0.0, 0.0);
    vec4 l = textureLod(uCloudLayersTex, td_layers_uv(xz, 0.0), 0.0);
    return td_beyond ? l : vec4(l.r, l.gba * td_grid_weight(xz));
}

// The anvils at world (x, z): R how much anvil spreads overhead (blown downwind from storm tops).
vec4 td_anvils(vec2 xz) {
    if (!td_active()) return vec4(0.0);
    vec4 a = textureLod(uCloudLayersTex, td_layers_uv(xz, 1.0), 0.0);
    return td_beyond ? a : a * td_grid_weight(xz);
}

float td_celsius(vec4 w) { return w.a * 80.0 - 40.0; }

// Height of the cloud tops (block y) for a sample.
float td_cloud_top(vec4 w) { return mix(uCloudBaseAltitudeY, uCloudTopAltitudeY, w.g); }

// Direction the wind blows towards (x, z), never zero.
vec2 td_wind_dir() {
    float l = length(uWindVector);
    return l > 0.01 ? uWindVector / l : vec2(0.8, 0.6);
}

// Direction of the wind at the cloud tops, never zero.
vec2 td_upper_dir() {
    float l = length(uCloudUpperWind);
    return l > 0.01 ? uCloudUpperWind / l : td_wind_dir();
}

// Heights in metres above sea level, and back to block y.
float td_alt(float y) { return (y - uSeaLevelY) * td_mpb(); }
float td_y(float metres) { return uSeaLevelY + metres / td_mpb(); }
float td_base_m() { return td_alt(uCloudBaseAltitudeY); }
float td_tropo_m() { return max(td_alt(uCloudTopAltitudeY), td_base_m() + 2500.0); }
// The middle layer (altocumulus, altostratus, lenticular) and the high one (cirrus).
const float TD_MID_THICK = 2000.0;
float td_mid_base_m() { return max(td_base_m() + 1400.0, 0.3 * td_tropo_m()); }
float td_high_m() { return max(0.82 * td_tropo_m(), td_mid_base_m() + TD_MID_THICK + 1500.0); }

// How far the ground curves away below a point at horizontal distance d (blocks), in blocks:
// far cloud layers sink towards the horizon.
float td_curve(float d) {
    float m = d * td_mpb();
    return m * m / (2.0 * 6.371e6) / td_mpb();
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

// Mip level for the cloud noise: coarser far away, where fine noise would only shimmer.
float td_lod = 0.0;

bool td_has_noise() { return uCloudOptions.z > 0.5; }

// Whether a patched pack (Photon) lets the weather draw every cloud in place of its own layers.
bool td_replaces_clouds() { return td_active() && uCloudOptions.w > 0.5; }

// Cloud shadows on the ground wanted (the player's setting).
bool td_cloud_shadows() { return uCloudOptions.x > 0.5; }

// The shape noise at uvw (one tile per unit); value noise stands in until the textures are made.
vec4 td_shape(vec3 uvw) {
    if (td_has_noise()) return textureLod(uCloudShapeTex, uvw, td_lod);
    float a = td_noise(uvw * 4.0), b = td_noise(uvw * 8.0 + 31.7), c = td_noise(uvw * 16.0 + 7.9);
    return vec4(mix(a, b, 0.3), a, b, c);
}

vec4 td_detail_noise(vec3 uvw) {
    if (td_has_noise()) return textureLod(uCloudDetailTex, uvw, td_lod);
    float a = td_noise(uvw * 4.0 + 3.3), b = td_noise(uvw * 8.0 + 11.1), c = td_noise(uvw * 16.0 + 5.2);
    return vec4(a, b, c, a);
}

// --- cloud and precipitation ----------------------------------------------------------------

// Extinction of thick cloud and of heavy rain (per metre).
const float TD_CLOUD_EXTINCTION = 0.035;
const float TD_RAIN_EXTINCTION = 0.0016;
// Of the middle cloud (thinner, less water) and of lenticular clouds.
const float TD_MID_EXTINCTION = 0.022;
// Optical depth straight up through the thickest high cloud (ice: thin and bright).
const float TD_HIGH_DEPTH = 0.9;

// Set by the density functions for the light: how much light a sample scatters onward from
// where it lies in its cloud (low in the creases between billows and at the base, 1 on the
// rounded tops of the lobes). 1 for layers.
float td_inscatter = 1.0;

/*
    Heaped cloud at q (metres, moving with the clouds), z metres above the base: cumulus,
    congestus and cumulonimbus, built from turrets. Each turret is a column with a domed top
    rising to its own height (from its own updraught); turrets of two sizes overlap, and where
    the cover is thick they merge into one body lower down. Towers lean downshear. Six octaves
    of round cellular billows give the cauliflower and its creases; the base and the outer rim
    fray into wisps (fractus).
*/
float td_convective(vec2 q, float z, float depth, float cover, float tower, float storm, float detail) {
    vec2 qs = q - td_upper_dir() * (z * mix(0.1, 0.28, tower));
    // a slow, smooth warp, so the turrets do not repeat with the noise's tile (gentle enough not
    // to squeeze them into long ridges)
    vec2 warp = vec2(td_noise(vec3(q / 38000.0, 0.913)), td_noise(vec3(q / 38000.0 + 17.3, 4.21)));
    qs += (warp - 0.5) * 9000.0;
    float big = mix(mix(6500.0, 9500.0, tower), 14000.0, storm);
    vec4 tb = td_shape(vec3(qs.x / big + 0.5, 0.613, qs.y / big + 0.25));
    // how strongly the cell convects: patchy within the cell, so even a cell of full cover
    // grows as a cluster of towers of its own shape rather than filling its footprint
    float cluster = td_noise(vec3(qs / 4200.0, 2.71));
    float strength = td_saturate(cover * 1.35 * (0.5 + 0.75 * cluster));
    // each turret's height: its updraught (a smooth random per turret) and the cell's cover
    float top1 = depth * td_saturate(mix(0.38, 1.0, tb.r) * mix(0.62, 1.0, strength) + 0.12 * storm);
    float top2 = top1 * mix(0.72, 1.06, tb.g);
    // the base: the condensation level, a little uneven
    float zb = z - 110.0 * tb.a;
    if (zb < 0.0 || z > max(top1, top2)) { td_inscatter = 1.0; return 0.0; }
    // the turrets' footprints: columns (the same at every height) that bulge out and draw in as
    // they rise (noise that changes with height), so the sides are stacked lobes, not flutes
    vec4 ta2 = td_shape(vec3(qs.x / big, 0.137, qs.y / big));
    vec4 ta3 = td_shape(vec3(qs.x / big + 0.31, z / (big * 0.7) + 0.42, qs.y / big + 0.17));
    float c1 = mix(ta2.g, ta3.g, 0.55), c2 = mix(ta2.b, ta3.b, 0.65);
    // the turrets merge into one body low down where the cover is full, but stand apart as they
    // rise (a storm's broad base under its cluster of towers)
    float merge = max(1.0 - strength, 0.3 * smoothstep(0.15, 0.85, z / max(depth, 1.0)));
    float merge2 = min(merge + 0.12, 0.95);
    // domed tops: below the dome the footprint keeps its width; over it the width falls off as a
    // circle's (cellular noise falls off linearly from a cell's middle, so the threshold rises so)
    float a = mix(0.12, 0.62, tower);
    float u1 = td_saturate((z / max(top1, 1.0) - a) / (1.0 - a));
    float u2 = td_saturate((z / max(top2, 1.0) - a) / (1.0 - a));
    float thr1 = 1.0 - (1.0 - merge) * sqrt(1.0 - u1 * u1);
    float thr2 = 1.0 - (1.0 - merge2) * sqrt(1.0 - u2 * u2);
    // soft inside (so the billows can cut deep creases), zero outside
    float d1 = smoothstep(thr1 - 0.03, thr1 + 0.4, c1);
    float d2 = smoothstep(thr2 - 0.03, thr2 + 0.3, c2) * smoothstep(merge - 0.05, merge + 0.2, c1);
    float body = max(d1, d2) * smoothstep(0.0, 45.0, zb);
    float coarse = body;
    float hh = z / max(top1, 1.0);
    if (body > 0.0 && detail > 0.0) {
        vec3 p3 = vec3(qs.x, z, qs.y);
        float b1 = mix(1500.0, 2900.0, tower);
        vec4 da = td_detail_noise(p3 / b1);
        // the finest octaves only near (far away they would only shimmer)
        float fine = 1.0 - smoothstep(0.3, 1.3, td_lod);
        vec4 db = fine > 0.0 ? td_detail_noise(p3 / (b1 * 0.29) + 0.37) : vec4(0.5);
        // the lobes (three octaves, contrast raised so the outline follows them: round bulges
        // with deep creases between), and finer billows on them
        float lobes = td_saturate((da.r * 0.5 + da.g * 0.3 + da.b * 0.2 - 0.28) / 0.44);
        float billow = lobes * 0.72 + mix(0.5, db.r * 0.5 + db.g * 0.3 + db.b * 0.2, fine) * 0.28;
        float wisp = mix(da.a, da.a * 0.55 + db.a * 0.45, fine);
        // the base and the rim fray into wisps; the sides and tops are crisp billows
        float rag = mix(wisp, 1.0 - billow, smoothstep(0.04, 0.2, hh) * smoothstep(0.0, 0.25, coarse));
        // (the base is flat, the condensation level: it frays only a little)
        body = td_saturate(td_remap(body, rag * mix(0.3, 0.72, smoothstep(0.02, 0.14, hh)) * detail, 1.0, 0.0, 1.0));
        body = td_saturate(body * mix(1.6, 2.6, smoothstep(0.08, 0.3, hh)));   // crisp, solid lobes
    } else {
        body = td_saturate(body * 1.6);
    }
    // light scattered onward: dark creases and a darker base, bright domed tops
    float depth_p = 0.05 + pow(td_saturate(coarse), mix(0.5, 2.0, smoothstep(0.3, 0.85, hh)));
    float vertical_p = pow(td_saturate(td_remap(hh, 0.0, 0.16, 0.12, 1.0)), 0.8);
    td_inscatter = mix(1.0, td_saturate(depth_p) * vertical_p, 0.6);
    return body;
}

/*
    The low cloud and the towers at q (metres, moving with the clouds), height hm (metres above
    sea level), under grid cell w with layers l: heaped cloud (td_convective), stratocumulus as a
    lumpy layer of closed cells, stratus and nimbostratus as a sheet.
*/
float td_low_cloud(vec2 q, float hm, vec4 w, vec4 l, float detail) {
    float cover = w.r;
    td_inscatter = 1.0;
    if (cover < 0.01) return 0.0;
    float base = td_base_m();
    float depth = max(w.g * (td_tropo_m() - base), 150.0);
    float z = hm - base;
    if (z < 0.0 || z > depth) return 0.0;
    float h = z / depth;
    float form = l.r;
    float tower = smoothstep(0.25, 0.6, w.g);       // vertical growth: congestus and cumulonimbus
    float storm = smoothstep(0.5, 0.85, w.g);
    float heaped = max(1.0 - smoothstep(0.2, 0.55, form), tower);
    float st = smoothstep(0.6, 0.92, form) * (1.0 - tower);   // a smooth sheet
    float sc = max(0.0, 1.0 - heaped - st);                   // a lumpy layer between

    float d = 0.0;
    if (heaped > 0.01) d = td_convective(q, z, depth, cover, tower, storm, detail) * heaped;
    float ins = td_inscatter;
    if (sc + st > 0.01) {
        float tile = mix(7000.0, 26000.0, st / max(sc + st, 1e-3));
        vec4 s = td_shape(vec3(q.x, z * mix(0.55, 1.0, st) + 1777.0, q.y) / tile);
        float lumps = td_saturate(s.g * 0.8 + s.r * 0.35 - 0.05);
        float sheet = 0.72 + 0.28 * s.r;
        float shape = (lumps * sc + sheet * st) / max(sc + st, 1e-3);
        float bottom = smoothstep(0.0, mix(0.06, 0.18, st), h);
        float top = 1.0 - smoothstep(0.7, 1.0, h);
        float layer = td_saturate(td_remap(shape * bottom * top, 1.0 - cover, 1.0, 0.0, 1.0)) * cover;
        if (layer > 0.0 && detail > 0.0) {
            vec4 dt = td_detail_noise(vec3(q.x, z, q.y) / mix(2200.0, 3600.0, st) + s.gba * 0.1);
            float fbm = dt.r * 0.625 + dt.g * 0.25 + dt.b * 0.125;
            float erode = mix(fbm, 1.0 - fbm, td_saturate(h * 7.0));
            layer = td_saturate(td_remap(layer, erode * mix(0.36, 0.16, st) * detail, 1.0, 0.0, 1.0));
        }
        d = max(d, layer * (sc + st));
        ins = mix(ins, pow(td_saturate(td_remap(h, 0.0, 0.3, 0.35, 1.0)), 0.8), (sc + st) / (sc + st + heaped));
    }
    td_inscatter = ins;
    return d;
}

/*
    Cloud and precipitation density at world position p (blocks): x cloud (0..1), y rain or
    snow (0..1). The low cloud, storm towers, their anvils and shelf clouds, and the rain shafts
    (the middle and high layers are drawn on their own, td_mid_cloud and td_high_cloud).

    deep_only 1: only deep cloud (towering storms, their anvils and shelf clouds) and the rain
    shafts, for packs that draw ordinary cumulus themselves; 0: every cloud from the base up.
    detail 0 is cheaper (shadows, far away). w and l return the grid's cell.
*/
vec2 td_density_cell(vec3 p, float deep_only, float detail, out vec4 w, out vec4 l) {
    td_inscatter = 1.0;
    w = vec4(0.0);
    l = vec4(0.5, 0.0, 0.0, 0.0);
    if (!td_active()) return vec2(0.0);
    float mpb = td_mpb();
    float hm = td_alt(p.y);
    // the grid's cells are read a little off the point, by a smooth offset that changes with
    // height: cloud fields get ragged, lobed edges and walls that bulge and lean instead of
    // following the cells' outlines straight up
    vec2 qw = (p.xz - uCloudDriftXZ) * mpb / 5200.0;
    float hw = hm / 3400.0;
    vec2 off = vec2(td_noise(vec3(qw, hw + 0.37)), td_noise(vec3(qw + 7.9, hw + 5.21))) - 0.5;
    vec2 xzw = p.xz + off * (2600.0 / mpb);
    w = td_sample(xzw);
    l = td_layers(xzw);
    float base = td_base_m();
    float span = max(td_tropo_m() - base, 1.0);
    float z = hm - base;                        // metres above the cloud base
    vec2 q = (p.xz - uCloudDriftXZ) * mpb;      // metres, moving with the clouds
    vec2 upper = td_upper_dir();
    float cloud = 0.0, rain = 0.0;

    // the low cloud and the towers (only the towers for packs with their own cumulus)
    float keep = mix(1.0, smoothstep(0.35, 0.55, w.g), deep_only);
    if (keep > 0.0 && z > 0.0) cloud = td_low_cloud(q, hm, w, l, detail) * keep;

    // the anvil (incus): spread downwind from a storm's top (worked out over the whole grid) and
    // flattened under the tropopause, thick near the storm and thinning downwind into translucent,
    // fibrous ice (cirrus spissatus) streaked along the wind; pouches (mammatus) hang from its
    // underside near the storm, and an overshooting dome punches above the deck over the core
    if (z > 0.5 * span && z < span + 1200.0) {
        float a = td_anvils(p.xz).r;
        float core = smoothstep(0.55, 0.85, w.g) * w.r;
        if (a > 0.01) {
            vec2 r = vec2(dot(q, upper), dot(q, vec2(-upper.y, upper.x)));
            vec4 f1 = td_shape(vec3(r.x / 70000.0, z / 5000.0, r.y / 3800.0));
            vec4 f2 = td_detail_noise(vec3(r.x / 30000.0, z / 1700.0, r.y / 1400.0) + 0.31);
            float fib = f1.r * 0.6 + f2.a * 0.4;
            float aa = a * (0.5 + 1.0 * fib);
            float thick = mix(220.0, 0.4 * span, smoothstep(0.08, 0.95, aa)) * (0.8 + 0.4 * f1.g);
            float v = (span - z) / max(thick, 1.0);           // 0 at the top, 1 at the underside
            float profile = smoothstep(-0.12, 0.04, v) * (1.0 - smoothstep(0.72, 1.0 + 0.2 * (f2.a - 0.5), v));
            float dens = smoothstep(0.03, 0.5, aa) * profile;
            if (detail > 0.0 && dens > 0.0) {
                vec4 dt = td_detail_noise(vec3(r.x / 14000.0, z / 1500.0, r.y / 1100.0) + f1.gba * 0.2);
                float fbm = dt.r * 0.4 + dt.g * 0.3 + dt.a * 0.3;
                dens = td_saturate(td_remap(dens, (1.0 - fbm) * 0.55 * detail, 1.0, 0.0, 1.0));
            }
            // ice: thin and translucent at the fringes, opaque only where it is thick
            dens *= mix(0.22, 0.85, smoothstep(0.15, 0.85, aa));
            float pouches = smoothstep(0.84, 0.95, v) * (1.0 - smoothstep(0.95, 1.08, v))
                          * smoothstep(0.55, 0.8, f1.b) * smoothstep(0.3, 0.7, a) * (1.0 - core);
            if (dens > cloud || pouches > 0.0) td_inscatter = 1.0;
            cloud = max(cloud, max(dens, pouches * 0.6));
        }
        // the overshooting top: a billowed dome over the strongest updraught, above the deck
        if (core > 0.2 && z > span - 400.0) {
            vec4 s = td_shape(vec3(q.x, z * 1.4, q.y) / 8000.0);
            float bill = s.g * 0.6 + s.b * 0.4;
            float dome = core * (1.0 - smoothstep(0.0, 1100.0 * core * (0.55 + 0.7 * bill), z - span + 250.0));
            float od = td_saturate(dome * 1.5 - 0.45);
            if (od > cloud) td_inscatter = 1.0;
            cloud = max(cloud, od);
        }
    }

    // the shelf cloud: tiers hanging below the base along the gust front ahead of a storm's rain
    if (z < 0.04 * span && z > -900.0) {
        vec4 core = td_sample(p.xz - td_wind_dir() * (2600.0 / mpb));
        float s = smoothstep(0.4, 0.75, core.g) * smoothstep(0.25, 0.65, core.b) * (1.0 - 0.75 * w.b);
        if (s > 0.01) {
            float n = td_shape(vec3(q / 7000.0, 0.37).xzy).r;
            float bottom = -700.0 * s * (0.6 + 0.4 * n);
            float d = smoothstep(bottom, bottom + 220.0, z) * (1.0 - smoothstep(-50.0, 140.0, z));
            float tiers = 0.65 + 0.35 * sin(z * 0.032 + n * 7.0);  // the shelf's layered look
            cloud = max(cloud, s * d * tiers);
        }
    }

    // rain shafts below the base, slanted by the wind; light rain evaporates on the way (virga);
    // ragged scud (fractus) hangs under the base of a raining sheet
    if (z < 0.0 && w.b > 0.01) {
        float below = -z;                                           // metres under the base
        float height = max(base - td_alt(uSeaLevelY), 300.0);
        float reach = mix(0.35, 1.25, smoothstep(0.05, 0.45, w.b)) * height;
        float fall = 1.0 - smoothstep(0.55 * reach, reach, below);
        vec2 sq = q + td_wind_dir() * below * 0.3;
        vec4 n4 = td_shape(vec3(sq.x / 3200.0, hm / 28000.0, sq.y / 3200.0));
        float n = n4.r * 0.75 + n4.a * 0.25;
        float shafts = smoothstep(0.7 - 0.45 * w.b, 1.0 - 0.3 * w.b, n + 0.3 * w.b);
        rain = w.b * fall * mix(0.3, 1.0, shafts);
        if (deep_only < 0.5 && below < 350.0 && l.r > 0.6) {
            float scud = smoothstep(0.62, 0.85, n4.g) * (1.0 - smoothstep(120.0, 350.0, below)) * smoothstep(0.0, 60.0, below);
            cloud = max(cloud, scud * w.b * 0.6);
        }
    }
    return vec2(cloud, rain);
}

vec2 td_density(vec3 p, float deep_only, float detail) {
    vec4 w, l;
    return td_density_cell(p, deep_only, detail, w, l);
}

/*
    The middle cloud at q (metres, moving with the clouds) and height hm: altocumulus as rows of
    rounded cells, altostratus as a grey sheet where the cover is thick or rain is near, and the
    smooth, stacked lenses of wave clouds, which stand over the ground (qs: world metres) while
    the wind blows through them.
*/
float td_mid_cloud(vec2 q, vec2 qs, float hm, vec4 w, vec4 l, float detail) {
    float z = hm - td_mid_base_m();
    if (z < 0.0 || z > TD_MID_THICK) return 0.0;
    vec2 wd = td_upper_dir(), wp = vec2(-wd.y, wd.x);
    float d = 0.0;
    float cover = l.g;
    if (cover > 0.01) {
        float sheet = td_saturate(smoothstep(0.6, 0.92, cover) + 1.5 * w.b);
        float thick = mix(550.0, TD_MID_THICK, sheet);
        float h = z / thick;
        if (h < 1.0) {
            vec2 r = vec2(dot(q, wd), dot(q, wp));
            vec4 s = td_shape(vec3(r.x / 2600.0, z / 2400.0 + 0.31, r.y / 4400.0));
            vec4 big = td_shape(vec3(q / 38000.0, 0.73).xzy);
            float cells = s.g * 0.65 + s.b * 0.35;
            float patchy = cover * (0.55 + 0.9 * big.r);
            float ac = td_saturate(td_remap(cells * smoothstep(0.0, 0.3, h) * (1.0 - smoothstep(0.45, 1.0, h)),
                                            1.0 - patchy, 1.0, 0.0, 1.0));
            float as = (0.55 + 0.45 * big.g) * smoothstep(0.0, 0.2, h) * (1.0 - smoothstep(0.65, 1.0, h)) * cover;
            d = mix(ac, as, sheet);
            if (detail > 0.0 && d > 0.0) {
                vec4 dt = td_detail_noise(vec3(q.x, z, q.y) / 1200.0);
                d = td_saturate(td_remap(d, (1.0 - dt.g) * 0.32 * (1.0 - 0.6 * sheet) * detail, 1.0, 0.0, 1.0));
            }
        }
    }
    float lens = l.a;
    if (lens > 0.01) {
        vec2 r = vec2(dot(qs, wd), dot(qs, wp));
        vec4 n = td_shape(vec3(r.x / 30000.0, 0.61, r.y / 75000.0));
        float foot = smoothstep(0.92 - 0.35 * lens, 1.0 - 0.15 * lens, n.r * 0.8 + n.g * 0.2);
        for (int k = 0; k < 3; k++) {
            float size = foot - 0.33 * float(k);
            if (size <= 0.0) break;
            float half_thick = 300.0 * sqrt(size);
            float zc = z - 500.0 - float(k) * 560.0;
            d = max(d, (1.0 - smoothstep(0.55 * half_thick, half_thick, abs(zc))) * min(1.0, 1.6 * size));
        }
    }
    return d;
}

/*
    The high cloud over q (metres, moving with the clouds): x its optical depth straight up,
    y how much of it is a smooth veil (cirrostratus, which makes the halo). Cirrus streaks lie
    along the wind at their height and curl into hooks; cirrocumulus ripples come in patches.
*/
vec2 td_high_cloud(vec2 q, vec4 l) {
    float cover = l.b;
    if (cover < 0.01) return vec2(0.0);
    vec2 wd = td_upper_dir(), wp = vec2(-wd.y, wd.x);
    vec2 r = vec2(dot(q, wd), dot(q, wp));
    vec4 bend = td_shape(vec3(r / 80000.0, 0.13));
    r += vec2(bend.g - 0.5, bend.r - 0.5) * vec2(7000.0, 11000.0);
    vec4 a = td_shape(vec3(r.x / 110000.0, r.y / 7000.0, 0.41));
    vec4 b = td_shape(vec3(r.x / 26000.0, r.y / 1400.0, 0.83));
    float fibres = a.r * 0.55 + b.r * 0.3 + b.a * 0.15;
    float ci = td_saturate(td_remap(fibres, 1.0 - 0.85 * cover, 1.0, 0.0, 1.0));
    float veil = smoothstep(0.6, 0.95, cover) * (0.4 + 0.3 * a.g);
    vec4 c = td_shape(vec3(q / 2400.0, 0.27));
    float spot = smoothstep(0.62, 0.8, td_shape(vec3(q / 50000.0, 0.91)).g) * cover;
    float cc = td_saturate(td_remap(c.a * 0.7 + c.b * 0.3, 1.0 - 0.7 * spot, 1.0, 0.0, 1.0)) * spot;
    return vec2((max(ci, veil) + 0.8 * cc) * TD_HIGH_DEPTH, veil);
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

/*
    Cloud shadow on the ground (or anything) at world position p: how much of the direct light
    from light_dir gets through every layer, 1 in the open. Dense near the base, where most
    clouds are; samples 4 to 16.
*/
float td_ground_shadow(vec3 p, vec3 light_dir, int samples, float dither) {
    if (!td_active() || light_dir.y < 0.015) return 1.0;
    float mpb = td_mpb();
    float base = td_base_m(), tropo = td_tropo_m();
    float hm0 = td_alt(p.y);
    float od = 0.0;
    float saved_lod = td_lod;
    td_lod = 1.0;
    // the low layer and the towers: most samples in the first 2.5 km above the base
    float lo = max(hm0, base), hi = tropo;
    if (lo < hi) {
        for (int i = 0; i < 16; i++) {
            if (i >= samples) break;
            float f = (float(i) + dither) / float(samples);
            float a = mix(lo, hi, f * f), b = mix(lo, hi, min(1.0, (f + 1.0 / float(samples)) * (f + 1.0 / float(samples))));
            float ya = td_y(a);
            vec3 s = p + light_dir * ((ya - p.y) / light_dir.y);
            od += td_density(s, 0.0, 0.0).x * TD_CLOUD_EXTINCTION * (b - a) / light_dir.y;
        }
    }
    // the middle layer, two samples
    float mb = td_mid_base_m();
    if (hm0 < mb + TD_MID_THICK) {
        for (int i = 0; i < 2; i++) {
            float a = mb + TD_MID_THICK * (0.25 + 0.5 * float(i));
            vec3 s = p + light_dir * ((td_y(a) - p.y) / light_dir.y);
            vec4 w = td_sample(s.xz), l = td_layers(s.xz);
            vec2 q = (s.xz - uCloudDriftXZ) * mpb;
            od += td_mid_cloud(q, s.xz * mpb, a, w, l, 0.0) * TD_MID_EXTINCTION * 0.5 * TD_MID_THICK / light_dir.y;
        }
    }
    // the high cloud
    float hh = td_high_m();
    if (hm0 < hh) {
        vec3 s = p + light_dir * ((td_y(hh) - p.y) / light_dir.y);
        od += td_high_cloud((s.xz - uCloudDriftXZ) * mpb, td_layers(s.xz)).x / max(light_dir.y, 0.1);
    }
    td_lod = saved_lod;
    // light scattered forwards through the cloud still arrives in part
    return exp(-0.4 * od);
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
    vec4 l = td_layers(xz);
    float thickness = w.r * (0.35 + 2.2 * w.g) + 0.3 * l.g * l.g;
    return mix(1.0, 0.25, 1.0 - exp(-1.2 * thickness));
}

// The same over the player, without a texture lookup (cheap, for per-frame colours).
float td_ambient_dim_here() {
    if (uWeatherActive < 0.5) return 1.0;
    float thickness = uWeatherHere.x * (0.35 + 2.2 * uWeatherHere.y);
    return mix(1.0, 0.25, 1.0 - exp(-1.2 * thickness));
}

// --- light ----------------------------------------------------------------------------------

float td_hg(float c, float g) {
    float g2 = g * g;
    return (1.0 - g2) / (12.5663706 * pow(max(1.0 + g2 - 2.0 * g * c, 1e-4), 1.5));
}

// Phase of cloud droplets: a sharp forward peak (the silver lining of a cloud's edge against the
// sun), a broad forward lobe, and a weak backward one.
float td_cloud_phase(float c, float g) {
    return 0.55 * td_hg(c, 0.85 * g) + 0.3 * td_hg(c, 0.35 * g) + 0.15 * td_hg(c, -0.3 * g);
}

/*
    The colour of the sunlight that reaches height hm (metres above sea level) with the sun at
    sine of elevation mu, after the air it crossed: white high in the sky, golden low down, red
    and gone as it sets. High clouds keep the sun a little after it set on the ground. 1 for
    the sun at the zenith at sea level.
*/
vec3 td_sun_tint(float mu, float hm) {
    hm = max(hm, 0.0);
    float dip = sqrt(2.0 * hm / 6.371e6);       // how far below the horizon the sun still shows
    float e = mu + dip;
    float deg = asin(clamp(e, -1.0, 1.0)) * 57.29578;
    float airmass = 1.0 / (max(e, 0.0) + 0.50572 * pow(max(deg, 0.0) + 6.07995, -1.6364));
    vec3 rayleigh = vec3(0.0458, 0.1076, 0.2646) * exp(-hm / 8000.0);
    float aerosol = 0.08 * exp(-hm / 1500.0);
    vec3 zenith = exp(-(vec3(0.0458, 0.1076, 0.2646) + 0.08));
    return exp(-(rayleigh + aerosol) * airmass) / zenith * smoothstep(-0.015, 0.01, e);
}

// --- raymarching ----------------------------------------------------------------------------

struct TdClouds {
    vec3 scattering;      // light scattered towards the viewer
    float transmittance;  // of what lies behind
    float depth;          // apparent distance (blocks), large when nothing was hit
    float ambient;        // share of sky light, for packs that add their own flashes
};

// The light a lit sample sends to the viewer: sun (several orders of scattering), sky, ground.
struct TdLight {
    vec3 dir;          // towards the sun or moon
    vec3 color;        // its light (white for the sun when tinted)
    vec3 sky;          // light of the sky (x 4 pi)
    vec3 haze;         // colour of the haze at the horizon (x 4 pi)
    bool tint;         // colour the sunlight by the air it crossed (td_sun_tint)
    float cos_view;    // cosine between the view ray and the light
    float day;         // 0 at night, 1 by day
};

const float TD_ISO = 0.0795775;   // 1 / 4 pi

// Sunlight scattered by a sample with optical depth od towards the light, local extinction sigma (per metre).
float td_sun_scatter(float od, float sigma, float cos_view) {
    // light scattered many times reaches deeper and turns ever less forward: thick cloud sends
    // back most of the sunlight it gets (it is bright white with the sun behind the viewer)
    float sun = 0.0, a = 1.0, b = 1.0, g = 1.0;
    for (int o = 0; o < 4; o++) {
        sun += b * exp(-od * a) * td_cloud_phase(cos_view, g);
        a *= 0.5;
        b *= 0.65;
        g *= 0.45;
    }
    // dark edges where the cloud faces the viewer away from the sun (light enters, but has not
    // yet scattered towards the eye)
    float powder = 1.0 - exp(-sigma * 160.0);
    return sun * mix(mix(0.35, 1.0, powder), 1.0, td_saturate(0.5 + 0.5 * cos_view));
}

// Adds a stretch of cloud (light scattered inside it, its transmittance) to what lies in front.
void td_add(inout TdClouds r, inout float weight, inout float weighted, vec3 scattering, float transmittance, float t) {
    float hit = r.transmittance * (1.0 - transmittance);
    r.scattering += r.transmittance * scattering;
    weighted += hit * t;
    weight += hit;
    r.transmittance *= transmittance;
}

// Haze between the viewer and something metres away: its share of the light that arrives.
float td_haze(float metres) {
    float humid = uWeatherActive > 0.5 ? td_saturate(uWeatherHere.w) : 0.6;
    return 1.0 - exp(-metres / mix(80000.0, 30000.0, humid));
}

// The middle layer between t0 and t1 along the ray, marched in its own steps.
void td_march_mid(inout TdClouds r, inout float weight, inout float weighted, vec3 origin, vec3 dir,
                  float t0, float t1, TdLight L, float dither, int steps, float detail) {
    float mpb = td_mpb();
    float dt = (t1 - t0) / float(steps);
    for (int i = 0; i < 32; i++) {
        if (i >= steps || r.transmittance < 0.01) break;
        float t = t0 + (float(i) + dither) * dt;
        vec3 p = origin + dir * t;
        p.y += td_curve(t * length(dir.xz));
        vec4 w = td_sample(p.xz), l = td_layers(p.xz);
        if (l.g + l.a < 0.01) continue;
        float metres = t * mpb;
        td_lod = clamp(log2(metres / 9000.0), 0.0, 3.0);
        vec2 q = (p.xz - uCloudDriftXZ) * mpb;
        float hm = td_alt(p.y);
        float d = td_mid_cloud(q, p.xz * mpb, hm, w, l, metres < 30000.0 ? detail : 0.0);
        if (d < 1e-3) continue;
        float sigma = d * TD_MID_EXTINCTION;
        float step_t = exp(-sigma * dt * mpb);
        // light: two samples up towards the light, within the layer
        float od = 0.0;
        float seg = 150.0;
        for (int j = 0; j < 2; j++) {
            vec3 ps = p + L.dir * ((float(j) + 0.5) * seg / mpb);
            vec2 qs = (ps.xz - uCloudDriftXZ) * mpb;
            od += td_mid_cloud(qs, ps.xz * mpb, td_alt(ps.y), w, l, 0.0) * TD_MID_EXTINCTION * seg;
            seg *= 3.0;
        }
        vec3 sun = L.color * (L.tint ? td_sun_tint(L.dir.y, hm) : vec3(1.0));
        float above = 1.0 - 0.4 * td_saturate((hm - td_mid_base_m()) / TD_MID_THICK);
        vec3 s = sun * td_sun_scatter(od, sigma, L.cos_view) * L.day + L.sky * TD_ISO * (0.55 + 0.45 * (1.0 - above));
        s *= 0.96;
        s = mix(s, L.haze * TD_ISO, td_haze(metres));
        td_add(r, weight, weighted, s * (1.0 - step_t), step_t, t);
    }
}

// The high cloud where the ray crosses its height (at t): thin ice, lit by the sun from any side.
void td_add_high(inout TdClouds r, inout float weight, inout float weighted, vec3 origin, vec3 dir, float t,
                 TdLight L) {
    float mpb = td_mpb();
    vec3 p = origin + dir * t;
    vec4 l = td_layers(p.xz);
    if (l.b < 0.01) return;
    td_lod = clamp(log2(t * mpb / 20000.0), 0.0, 3.0);
    vec2 hc = td_high_cloud((p.xz - uCloudDriftXZ) * mpb, l);
    if (hc.x < 1e-3) return;
    // seen at a slant, more of it lies along the ray (a slab, so not without bound)
    float tau = hc.x / max(abs(dir.y), 0.08);
    float trans = exp(-tau);
    float hm = td_alt(p.y);
    vec3 sun = L.color * (L.tint ? td_sun_tint(L.dir.y, hm) : vec3(1.0));
    // ice crystals: a sharp forward peak, and the 22 degree halo in a veil of cirrostratus
    float c = L.cos_view;
    float phase = mix(td_hg(c, 0.85), td_hg(c, -0.1), 0.3);
    float ring = (acos(clamp(c, -1.0, 1.0)) - 0.3840) / 0.012;
    phase += hc.y * 0.12 * exp(-ring * ring);
    vec3 s = sun * phase * exp(-0.15 * tau) * L.day + L.sky * TD_ISO * 0.9;
    s = mix(s, L.haze * TD_ISO, td_haze(t * mpb));
    td_add(r, weight, weighted, s * (1.0 - trans), trans, t);
}

/*
    Raymarches the regional clouds from world position origin along dir (normalised), up to
    max_distance blocks (the terrain; negative for open sky) and never past the drawn world,
    which they fade into: every layer (low, towering, middle, high, wave clouds) and the rain
    shafts, each lit by the sun through the cloud above it, by the sky and by the ground.

    light_dir/light_color: the sun or the moon (light_color white for the sun when tint is on);
    sky_color: light from the sky; haze_color: the horizon (all linear, x 4 pi, in the pack's
    units). steps: 24 to 128; light_steps 2 to 8; detail 0..1 (fine billows near the viewer).
    deep_only: as td_density; then the middle and high layers are left out as well.
*/
TdClouds td_render_clouds(vec3 origin, vec3 dir, float max_distance, vec3 light_dir, vec3 light_color,
                          vec3 sky_color, vec3 haze_color, float deep_only, float dither, int steps,
                          int light_steps, float detail, bool tint) {
    TdClouds r = TdClouds(vec3(0.0), 1.0, 1e7, 0.0);
    if (!td_active()) return r;
    float mpb = td_mpb();
    float lo = min(uSeaLevelY, uCloudBaseAltitudeY) - 64.0, hi = uCloudTopAltitudeY + 1000.0 / mpb;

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
    bool layers = deep_only < 0.5;
    td_beyond = layers;
    float t_end = (layers ? td_far_reach() : td_cloud_reach()) / max(horizontal, 1e-3);
    if (max_distance >= 0.0) t_end = min(t_end, max_distance);
    t1 = min(t1, t_end);

    TdLight L;
    L.dir = light_dir;
    L.color = light_color;
    L.sky = sky_color;
    L.haze = haze_color;
    L.tint = tint;
    L.cos_view = dot(dir, light_dir);
    L.day = tint ? 1.0 : smoothstep(-0.05, 0.1, light_dir.y);

    // where the ray crosses the middle layer and the high cloud
    float m0 = 1e9, m1 = -1.0, th = 1e9;
    if (layers && abs(dir.y) > 1e-5) {
        float ma = (td_y(td_mid_base_m()) - origin.y) / dir.y, mb = (td_y(td_mid_base_m() + TD_MID_THICK) - origin.y) / dir.y;
        m0 = max(0.0, min(ma, mb));
        m1 = min(max(ma, mb), t_end);
        float hh = (td_y(td_high_m()) - origin.y) / dir.y;
        if (hh > 0.0 && hh < t_end) th = hh;
    }
    bool mid_done = !(m1 > m0), high_done = th > 1e8;
    int mid_steps = max(4, steps / 6);

    vec3 flash_color = vec3(0.75, 0.8, 1.0) * 60.0 * uLightningFlashIntensity;
    float weight = 0.0, weighted = 0.0;
    float base_m = td_base_m();

    // Coarse steps through clear air, growing with distance (the slab is crossed in about
    // `steps` of them); where one finds cloud the march backs up and goes on in fine steps of a
    // few pixels, so a cloud's surface is found sharply and lit from where it really is.
    float span_t = max(t1 - t0, 1e-3);
    float fine_min = 12.0 / mpb;
    float t = t0;
    bool fine = false, entered = false;
    int empty = 0;
    float hit_t = 0.0;
    int max_iter = min(steps * 3, 400);
    {
        float c0 = 2.0 * sqrt(span_t * max(fine_min, 1e-3)) / float(steps);
        t += dither * max(c0, fine_min);
    }
    for (int i = 0; i < 400; i++) {
        if (i >= max_iter || t >= t1 || r.transmittance < 0.01) break;
        float coarse = max(2.0 * sqrt(span_t * max(t - t0, fine_min)) / float(steps), fine_min);
        float fine_dt = min(coarse, max(t * 0.0035, fine_min));
        float dt = fine ? fine_dt : coarse;
        float ta = t;
        // the middle and high layers, in their turn along the ray
        if (!mid_done && ta >= m0 && m0 <= th) {
            td_march_mid(r, weight, weighted, origin, dir, m0, m1, L, dither, mid_steps, detail);
            mid_done = true;
        }
        if (!high_done && ta >= th) {
            td_add_high(r, weight, weighted, origin, dir, th, L);
            high_done = true;
        }
        if (!mid_done && ta >= m0) {
            td_march_mid(r, weight, weighted, origin, dir, m0, m1, L, dither, mid_steps, detail);
            mid_done = true;
        }

        vec3 p = origin + dir * ta;
        p.y += td_curve(ta * horizontal);
        float metres = ta * mpb;
        td_lod = clamp(log2(metres / 7000.0), 0.0, 3.0);
        vec4 w, l;
        float near_detail = detail * (1.0 - smoothstep(25000.0, 70000.0, metres));
        vec2 d = td_density_cell(p, deep_only, near_detail, w, l);
        float ins = td_inscatter;
        if (!fine && d.x > 1e-3) {
            // cloud ahead: back up to the clear sample before and go on in fine steps
            fine = true;
            entered = false;
            empty = 0;
            hit_t = t;
            t = max(t0, t - coarse + dither * fine_dt);
            continue;
        }
        if (fine) {
            if (d.x > 1e-3) {
                entered = true;
                empty = 0;
            } else if (entered ? ++empty > 8 : t > hit_t + fine_dt) {
                // out of the cloud again (or the wisp was missed): back to coarse steps
                fine = false;
            }
        }
        t += dt;
        if (d.x + d.y < 1e-3) continue;
        float celsius = td_celsius(w);
        float sigma = td_extinction(d, celsius);          // per block
        float step_t = exp(-sigma * dt);
        float hm = td_alt(p.y);

        // light from the sun through the cloud above, in growing steps (metres: 30, 66, 145, ...)
        float od = 0.0, seg = 30.0, along = 0.0;
        float saved_lod = td_lod;
        td_lod = max(td_lod, 1.0);
        int detail_steps = light_steps >= 6 ? 3 : (light_steps >= 4 ? 2 : 1);
        for (int j = 0; j < 8; j++) {
            if (j >= light_steps) break;
            // the first steps (a few hundred metres) see the billows, so the lobes shade each
            // other and the creases between them; the rest the coarse shapes
            float ld = j < detail_steps ? near_detail : 0.0;
            vec2 dl = td_density(p + L.dir * ((along + 0.5 * seg) / mpb), deep_only, ld);
            od += td_extinction(dl, celsius) / mpb * seg;
            along += seg;
            seg *= 2.2;
        }
        td_lod = saved_lod;
        vec3 sun = L.color * (L.tint ? td_sun_tint(L.dir.y, hm) : vec3(1.0)) * L.day;
        float sun_s = td_sun_scatter(od, sigma / mpb, L.cos_view) * ins;

        // skylight: dimmed by the cloud overhead (storm bases and their rain are dark), and by the
        // cloud around the sample (its own shaded side sees half the sky, its inside less); the
        // ground lights the base a little (more over snow)
        float above = max(td_cloud_top(w) - p.y, 0.0) * mpb * w.r;
        float sky_t = 0.15 + 0.85 * exp(-above * 0.0004);
        float occ = 0.0;
        if (light_steps >= 3) {
            td_lod = max(saved_lod, 1.0);
            // in a cone around the zenith, turned from pixel to pixel (straight up, the
            // occlusion would draw every bump of the cloud out into a vertical streak)
            float ang = dither * 6.2832 + float(i) * 2.39996;
            vec2 o = vec2(cos(ang), sin(ang)) * 0.6 / mpb;
            occ = td_density(p + vec3(o.x * 180.0, 180.0 / mpb, o.y * 180.0), deep_only, 0.0).x * 180.0
                + td_density(p + vec3(-o.y * 600.0, 600.0 / mpb, o.x * 600.0), deep_only, 0.0).x * 420.0
                + td_density(p + vec3(-o.x * 1600.0, 1600.0 / mpb, -o.y * 1600.0), deep_only, 0.0).x * 1000.0;
            td_lod = saved_lod;
            occ *= TD_CLOUD_EXTINCTION;
        } else {
            occ = d.x * 8.0 * (1.0 - td_saturate((hm - base_m) / 1500.0));
        }
        sky_t *= mix(0.4, 1.0, exp(-0.25 * occ)) * mix(0.55, 1.0, ins);
        float snow = 1.0 - td_lstep(-2.0, 1.0, celsius);
        vec3 ground = L.color * (L.tint ? td_sun_tint(L.dir.y, 0.0) : vec3(1.0)) * max(L.dir.y, 0.0)
                    * mix(0.12, 0.5, snow) * TD_ISO * (1.0 - td_saturate((hm - base_m) / 2000.0));
        float rain_share = d.y / max(d.x + d.y, 1e-4);
        float albedo = mix(0.98, 0.7, rain_share);
        vec3 s = sun * sun_s + L.sky * (sky_t * TD_ISO) + ground * L.day * 0.6;
        float flash = exp(-length((p - uLightningFlashPos) * mpb) / 3500.0);
        s += flash_color * flash * TD_ISO;
        s *= albedo;
        // far clouds fade into the haze of the sky
        s = mix(s, L.haze * TD_ISO, td_haze(metres));

        r.ambient += r.transmittance * (1.0 - step_t) * sky_t * TD_ISO;
        td_add(r, weight, weighted, s * (1.0 - step_t), step_t, ta);
    }
    // layers the main march did not reach (it ended, or saw them first behind everything)
    if (!mid_done && !high_done && th < m0) {
        td_add_high(r, weight, weighted, origin, dir, th, L);
        high_done = true;
    }
    if (!mid_done && r.transmittance > 0.01) td_march_mid(r, weight, weighted, origin, dir, m0, m1, L, dither, mid_steps, detail);
    if (!high_done && r.transmittance > 0.01) td_add_high(r, weight, weighted, origin, dir, th, L);
    if (weight > 0.0) r.depth = weighted / weight;
    td_beyond = false;
    return r;
}

/*
    The same, as earlier versions had it: the sun's colour as given, four light steps, fine detail.
    light_dir/light_color: the sun or the moon; sky_color: light from the sky (both linear, in the
    pack's units). steps: 24 to 64.
*/
TdClouds td_march(vec3 origin, vec3 dir, float max_distance, vec3 light_dir, vec3 light_color,
                  vec3 sky_color, float deep_only, float dither, int steps) {
    return td_render_clouds(origin, dir, max_distance, light_dir, light_color, sky_color, sky_color,
                            deep_only, dither, steps, 4, 1.0, false);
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
