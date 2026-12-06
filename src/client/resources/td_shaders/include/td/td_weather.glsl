/*
    Terrain Diffusion: regional weather for shader packs.

    Include once per program, after #version. Needs GLSL 1.30 or later. Declares only its own
    uniforms (all named u...), and its functions are all named td_..., so it can sit next to any
    pack's code. The Terrain Diffusion mod sets the uniforms through Iris; without the mod they are
    0 and td_active() is false, so a pack can fall back to its own weather.

    Coordinates are world block coordinates (cameraPosition + player-space position); heights are
    block y. A block is uWorldScaleMetersPerBlock metres wide and tall.

    The weather comes in two pages, N x N cells each, of the same fields: the near grid (from
    uWeatherGridOriginXZ, uWeatherGridWorldSize blocks across, about 80 km) and the far grid (from
    uWeatherFarOriginXZ, uWeatherFarWorldSize across, about 600 km, around the player; 0 while there
    is none). Within the near grid the near page is used, blending to the far page over its outer
    margin; beyond the far grid the far page's edge goes on. Linear filtering, clamped.

    uWeatherGridTex, 2N x N: the near page (x < N), the far page (x >= N); one texel per cell:
        R  cloud cover of the low and towering cloud, and storm intensity, 0..1
        G  height of the cloud tops: 0 at uCloudBaseAltitudeY, 1 at uCloudTopAltitudeY (anvils)
        B  rain or snow reaching the ground (rain shafts), 0..1
        A  air temperature at the ground, (degC + 40) / 80; below 0.5 it is freezing
    uCloudLayersTex, 6N x N: three blocks of N per page, the near page's first. Block 0:
        R  form of the low cloud: 0 heaps (cumulus), 0.5 a lumpy layer (stratocumulus), 1 a smooth
           sheet (stratus; nimbostratus where it rains)
        G  middle cloud, 3 to 6 km: altocumulus, altostratus where thick or near rain, 0..1
        B  high cloud, 7 to 12 km: cirrus, cirrostratus where thick, cirrocumulus in patches, 0..1
        A  lenticular (wave) clouds downwind of mountains in a strong, stable wind, 0..1
    block 1: how the cloud is organised, 0..1 each:
        R  anvil cover (thunderstorm tops blown downwind)
        G  cloud streets: heaped cloud in rows along the low wind
        B  open cells: rings of heaped cloud around clear middles, 10 to 40 km across
        A  trapped lee waves: bands of cloud across the low wind
    block 2: RG the low wind (m/s, x east, z south) as 0.5 + v / 80; BA reserved.
    (The older single-page layout, uWeatherGridTex N x N and uCloudLayersTex 2N x N holding blocks
    0 and 1, still works: there is then no far page, no organisation and no local wind.)
    They move with the weather and reach far beyond uDhRenderDistanceBlocks: clouds and storms stay
    in sight far beyond the drawn terrain.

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
uniform vec2 uWeatherFarOriginXZ;         // the far grid's corner (blocks)
uniform float uWeatherFarWorldSize;       // its width (blocks), about 600 km; 0 while there is none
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

// Whether there is a far page (uWeatherGridTex twice as wide as high, and a far grid).
bool td_has_far() {
    if (uWeatherFarWorldSize <= 0.0) return false;
    ivec2 s = textureSize(uWeatherGridTex, 0);
    return s.x >= 2 * s.y;
}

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
    // with a far page, out to where the haze hides all (as td_far_reach), within the far grid
    if (td_active() && td_has_far()) r = max(r, min(0.5 * uWeatherFarWorldSize, 150000.0 / td_mpb()));
    return uCloudOptions.y > 0.0 ? min(r, max(uCloudOptions.y, td_horizon())) : r;
}

// How far td_render_clouds draws (blocks): the setting, else 150 km, where the haze hides all.
float td_far_reach() {
    float r = uCloudOptions.y > 0.0 ? uCloudOptions.y : 150000.0 / max(uWorldScaleMetersPerBlock, 0.05);
    return max(r, td_horizon());
}

// --- the weather grids -----------------------------------------------------------------------

// Grid coordinates of world (x, z), 0..1 across the near grid and across the far grid.
vec2 td_near_uv(vec2 xz) { return (xz - uWeatherGridOriginXZ) / max(uWeatherGridWorldSize, 1.0); }
vec2 td_far_uv(vec2 xz) { return (xz - uWeatherFarOriginXZ) / max(uWeatherFarWorldSize, 1.0); }

// 1 inside a grid (grid coordinates uv), fading to 0 over its outer eighth.
float td_edge_fade(vec2 uv) {
    vec2 d = min(uv, 1.0 - uv);
    return smoothstep(0.0, 0.12, min(d.x, d.y));
}

// Texture coordinates of grid coordinates uv in block b of a texture nb blocks wide (n texels
// each), kept half a texel inside the block, so that blocks and pages never bleed into each other.
vec2 td_block_uv(vec2 uv, float b, float nb, float n) {
    uv = clamp(uv, vec2(0.5 / n), vec2(1.0 - 0.5 / n));
    return vec2((uv.x + b) / nb, uv.y);
}

// Blocks per page in uCloudLayersTex: 3, or 2 in the older single-page layout.
float td_layer_blocks() {
    ivec2 s = textureSize(uCloudLayersTex, 0);
    return s.x >= 6 * s.y ? 3.0 : 2.0;
}

// Texture coordinates of world (x, z) in the near page of uWeatherGridTex (as packs read it).
vec2 td_grid_uv(vec2 xz) {
    ivec2 s = textureSize(uWeatherGridTex, 0);
    float n = float(s.y);
    return td_block_uv(td_near_uv(xz), 0.0, float(s.x) / n, n);
}

// 1 inside the near grid, fading to 0 over its outer eighth (with td_grid_uv, for packs that read
// the near page only; td_paged reads the far page beyond it).
float td_grid_weight(vec2 xz) {
    if (!td_active()) return 0.0;
    return td_edge_fade(td_near_uv(xz));
}

/*
    Block b (of bpp per page) of tex at world (x, z): the near page inside the near grid, blending
    to the far page over the near grid's outer margin, the far page beyond it, its edge texels
    going on past its edge (with no far page, the near page's). fade: 1 where a page covers the
    point, falling to 0 past the far grid's edge (the near grid's, with no far page).
*/
vec4 td_paged(sampler2D tex, float b, float bpp, vec2 xz, out float fade) {
    ivec2 s = textureSize(tex, 0);
    float n = float(s.y), nb = float(s.x) / n;
    vec2 un = td_near_uv(xz);
    float wn = td_edge_fade(un);
    fade = wn;
    if (wn >= 1.0 || nb < 2.0 * bpp || !td_has_far()) return textureLod(tex, td_block_uv(un, b, nb, n), 0.0);
    vec2 uf = td_far_uv(xz);
    vec4 f = textureLod(tex, td_block_uv(uf, bpp + b, nb, n), 0.0);
    fade = max(wn, td_edge_fade(uf));
    if (wn <= 0.0) return f;
    return mix(f, textureLod(tex, td_block_uv(un, b, nb, n), 0.0), wn);
}

// Whether the grid's weather goes on past its edge (to the horizon, as at the edge) rather than
// fading out there for a pack's own weather to take over. On while td_render_clouds draws all layers.
bool td_beyond = false;

// The weather at world (x, z): RGBA as in uWeatherGridTex, with RGB fading out at the edge.
vec4 td_sample(vec2 xz) {
    if (!td_active()) return vec4(0.0, 0.0, 0.0, 0.6);
    float fade;
    vec4 w = td_paged(uWeatherGridTex, 0.0, 1.0, xz, fade);
    return td_beyond ? w : vec4(w.rgb * fade, w.a);
}

// Texture coordinates of world (x, z) in block half_index of the near page of uCloudLayersTex.
vec2 td_layers_uv(vec2 xz, float half_index) {
    ivec2 s = textureSize(uCloudLayersTex, 0);
    float n = float(s.y);
    return td_block_uv(td_near_uv(xz), half_index, float(s.x) / n, n);
}

// The cloud layers at world (x, z), as block 0 of uCloudLayersTex, fading out at the edge.
vec4 td_layers(vec2 xz) {
    if (!td_active()) return vec4(0.5, 0.0, 0.0, 0.0);
    float fade;
    vec4 l = td_paged(uCloudLayersTex, 0.0, td_layer_blocks(), xz, fade);
    return td_beyond ? l : vec4(l.r, l.gba * fade);
}

// The anvils and the organisation at world (x, z), as block 1: R how much anvil spreads overhead
// (blown downwind from storm tops), G cloud streets, B open cells, A lee waves.
vec4 td_anvils(vec2 xz) {
    if (!td_active()) return vec4(0.0);
    float fade;
    vec4 a = td_paged(uCloudLayersTex, 1.0, td_layer_blocks(), xz, fade);
    return td_beyond ? a : a * fade;
}

// The low wind at world (x, z), m/s (x east, y = world z south); the player's without a local one.
vec2 td_wind(vec2 xz) {
    float bpp = td_layer_blocks();
    if (!td_active() || bpp < 3.0) return uWindVector;
    float fade;
    return (td_paged(uCloudLayersTex, 2.0, bpp, xz, fade).rg - 0.5) * 80.0;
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

// Cheaper hashes for the noise (float arithmetic only, after Dave Hoskins' "hash without sine"):
// one, two or four values 0..1 for integer coordinates c.
vec4 td_hash4(vec3 c) {
    vec4 p = fract(c.xyzx * vec4(0.1031, 0.1030, 0.0973, 0.1099));
    p += dot(p, p.wzxy + 33.33);
    return fract((p.xxyz + p.yzzw) * p.zywx);
}
float td_hash1(ivec3 c) {
    vec3 p = fract(vec3(c) * 0.1031);
    p += dot(p, p.zyx + 31.32);
    return fract((p.x + p.y) * p.z);
}
vec2 td_hash2(ivec3 c) {
    vec3 p = fract(vec3(c) * vec3(0.1031, 0.1030, 0.0973));
    p += dot(p, p.yzx + 33.33);
    return fract((p.xx + p.yz) * p.zy);
}

// Value noise, 0..1.
float td_noise(vec3 p) {
    vec3 i = floor(p);
    vec3 f = p - i;
    vec3 u = f * f * (3.0 - 2.0 * f);
    ivec3 c = ivec3(i);
    float a = td_hash1(c), b = td_hash1(c + ivec3(1, 0, 0));
    float d = td_hash1(c + ivec3(0, 1, 0)), e = td_hash1(c + ivec3(1, 1, 0));
    float g = td_hash1(c + ivec3(0, 0, 1)), h = td_hash1(c + ivec3(1, 0, 1));
    float k = td_hash1(c + ivec3(0, 1, 1)), l = td_hash1(c + ivec3(1, 1, 1));
    return mix(mix(mix(a, b, u.x), mix(d, e, u.x), u.y), mix(mix(g, h, u.x), mix(k, l, u.x), u.y), u.z);
}

// 2D value noise, 0..1 (salt picks an independent one), and two at once.
float td_noise2(vec2 p, int salt) {
    vec2 i = floor(p);
    vec2 f = p - i;
    vec2 u = f * f * (3.0 - 2.0 * f);
    ivec3 c = ivec3(ivec2(i), salt);
    float a = td_hash1(c), b = td_hash1(c + ivec3(1, 0, 0));
    float d = td_hash1(c + ivec3(0, 1, 0)), e = td_hash1(c + ivec3(1, 1, 0));
    return mix(mix(a, b, u.x), mix(d, e, u.x), u.y);
}
vec2 td_noise2x2(vec2 p, int salt) {
    vec2 i = floor(p);
    vec2 f = p - i;
    vec2 u = f * f * (3.0 - 2.0 * f);
    ivec3 c = ivec3(ivec2(i), salt);
    vec2 a = td_hash2(c), b = td_hash2(c + ivec3(1, 0, 0));
    vec2 d = td_hash2(c + ivec3(0, 1, 0)), e = td_hash2(c + ivec3(1, 1, 0));
    return mix(mix(a, b, u.x), mix(d, e, u.x), u.y);
}

/*
    Cellular noise at p (one cell per unit; salt picks an independent one): random points, one per
    cell of a grid, and the plane split between them. x the distance to the nearest point, y to the
    second nearest less x (0 on the walls between cells), z to the third nearest less x (0 where
    three cells meet), w a hash of the nearest cell, 0..1. jit: how far the points stray from
    their cells' middles (0.8: within 0.1..0.9 of the cell; 1: anywhere in it, so that the
    grid never shows, at the cost of a rare error in y and z).
*/
vec4 td_cells(vec2 p, int salt, float jit) {
    vec2 i = floor(p), f = p - i;
    float d1 = 9.0, d2 = 9.0, d3 = 9.0, id = 0.0;
    for (int k = 0; k < 9; k++) {
        vec2 c = vec2(float(k % 3 - 1), float(k / 3 - 1));
        vec2 h = td_hash2(ivec3(ivec2(i + c), salt));
        vec2 r = c + 0.5 + jit * (h - 0.5) - f;
        float d = dot(r, r);
        if (d < d1) { d3 = d2; d2 = d1; d1 = d; id = fract(h.x * 31.7 + h.y * 17.3); }
        else if (d < d2) { d3 = d2; d2 = d; }
        else if (d < d3) d3 = d;
    }
    d1 = sqrt(d1);
    return vec4(d1, sqrt(d2) - d1, sqrt(d3) - d1, id);
}

/*
    Parallel lines over the plane at q (metres): 1 on a line, 0 midway between, along direction dir
    (unit), about sp metres apart. Where the direction and the spacing change from place to place a
    pattern drawn along them would bunch up far from where it starts, so it is drawn instead for
    the two nearest of twelve fixed directions and of a ladder of spacings (sp0 x 1.25^i), each
    with its own phase, and the nearer ones win: the lines fork and join where the wind turns or
    the spacing changes, as rows of cloud do.
*/
float td_lines(vec2 q, vec2 dir, float sp, float sp0, int salt, vec2 jitter) {
    // (jitter, -0.5..0.5, smooth: moves the changeovers about, so they never run straight)
    float a = atan(dir.y, dir.x);
    a = (a < 0.0 ? a + 3.14159265 : a) * (12.0 / 3.14159265) + jitter.x;    // 0..12
    float ia = floor(a), ta = smoothstep(0.25, 0.75, a - ia);
    float sb = log2(max(sp / sp0, 1.0)) * 3.1062837 + 1.5 * jitter.y;     // per 1.25 times the spacing
    float is = floor(sb), ts = smoothstep(0.25, 0.75, sb - is);
    float v = 0.0;
    for (int k = 0; k < 4; k++) {
        float wgt = ((k & 1) == 0 ? 1.0 - ta : ta) * ((k >> 1) == 0 ? 1.0 - ts : ts);
        if (wgt <= 0.0) continue;
        float ai = mod(ia + float(k & 1), 12.0), si = max(is + float(k >> 1), 0.0);
        float ang = ai * 0.26179939;
        vec2 n = vec2(-sin(ang), cos(ang));
        float x = dot(q, n) / (sp0 * exp2(si * 0.32192809)) + td_hash1(ivec3(int(ai), int(si), salt));
        v = max(v, (0.5 + 0.5 * cos(6.2831853 * x)) * min(1.0, 2.0 * wgt));
    }
    return v;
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
// How far the sample being drawn is from the viewer (metres), 0 when not drawing.
float td_view_m = 0.0;
// The detail wanted for the coarse billows of big far clouds (td_render_clouds sets it for the
// samples along the view ray only, not for the light), 0 otherwise.
float td_far_detail = 0.0;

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

// The shape noise at uvw without its tile showing: the tile is read at an offset chosen per
// patch (patch: a coordinate one unit per patch, from noise that never repeats), blended where two
// patches meet (after Inigo Quilez's "texture repetition").
vec4 td_shape_nt(vec3 uvw, vec2 patch_xz) {
    float k = td_noise2(patch_xz, 3) * 8.0;
    float i = floor(k), f = k - i;
    vec4 a = td_shape(uvw + sin(vec3(3.0, 7.0, 5.0) * i));
    vec4 b = td_shape(uvw + sin(vec3(3.0, 7.0, 5.0) * (i + 1.0)));
    return mix(a, b, smoothstep(0.2, 0.8, f - 0.1 * dot(a - b, vec4(1.0))));
}

// --- organisation of the low cloud ----------------------------------------------------------

// Direction of the low wind (m/s), never zero.
vec2 td_dir_of(vec2 wind) {
    float l = length(wind);
    return l > 0.3 ? wind / l : td_wind_dir();
}

/*
    Rows of cloud streets at q (metres, moving with the clouds): 0..1, 1 along a row. Horizontal
    rolls in the boundary layer line the heaped cloud up along the low wind, the rows about 2.7
    times the layer's depth (bl metres) apart; they meander, fork and join, and break here and there.
*/
float td_street_rows(vec2 q, vec2 wind, float bl) {
    float sp = clamp(2.7 * bl, 2000.0, 8000.0);
    vec2 bend = td_noise2x2(q / 22000.0, 33) - 0.5;
    vec2 d = td_dir_of(wind), n = vec2(-d.y, d.x);
    // (where one set of rows gives way to another, the changeover wanders at the rows' own scale,
    // so the rows fork between clouds instead of along a seam)
    vec2 jit = bend.yx + (td_noise2x2(q / (1.5 * sp), 38) - 0.5) * 0.8;
    float rows = td_lines(q + bend * (0.55 * sp), d, sp, 2000.0, 43, jit);
    // the breaks in the rows are long along them, short across
    float gaps = smoothstep(0.15, 0.45, td_noise2(vec2(dot(q, d) / (2.5 * sp), dot(q, n) / (0.8 * sp)), 34));
    return smoothstep(0.35, 0.92, rows) * gaps;
}

/*
    Open cells at q (metres, moving with the clouds): rings of heaped cloud around clear middles, the
    cells 10 to 40 km across (wider the deeper the cloud, depth metres), their walls a little
    wavy. x 0..1 on a ring, y where three cells meet (the biggest clouds stand there). Cell sizes
    come in steps of sqrt 2, blended, so the cells never bunch up where the depth changes.
*/
vec2 td_open_cells(vec2 q, float depth) {
    float sb = log2(clamp(6.5 * depth, 10000.0, 40000.0) / 10000.0) * 2.0;
    float is = floor(sb), ts = smoothstep(0.3, 0.7, sb - is);
    // the walls wander (two scales of warp, some kilometres), so the cells are of all shapes and
    // no row of them lines up
    vec2 bend = td_noise2x2(q / 7000.0, 35) - 0.5;
    vec2 wq = q + bend * 5000.0 + (td_noise2x2(q / 17000.0, 39) - 0.5) * 9000.0;
    vec2 r = vec2(0.0);
    for (int k = 0; k < 2; k++) {
        float wgt = k == 0 ? 1.0 - ts : ts;
        if (wgt <= 0.0) continue;
        float si = is + float(k);
        vec4 c = td_cells(wq / (10000.0 * exp2(0.5 * si)), 51 + int(si), 1.0);
        // the walls a few kilometres wide
        vec2 m = vec2(1.0 - smoothstep(0.12, 0.45, c.y), 1.0 - smoothstep(0.08, 0.4, c.z));
        r = max(r, m * min(1.0, 2.0 * wgt));
    }
    // the rings break here and there
    return r * mix(0.35, 1.0, smoothstep(0.2, 0.55, td_noise2(q / 6000.0, 36)));
}

/*
    Trapped lee waves at qg (world metres, standing over the ground while the wind blows through):
    0..1, 1 on a crest. Bands across the low wind, the wavelength growing with its speed (6 to 15
    km), the crests narrower than the troughs, gently curved, fanning out as the wind does.
*/
float td_lee_crests(vec2 qg, vec2 wind) {
    float lambda = clamp(570.0 * length(wind), 6000.0, 15000.0);
    vec2 bend = td_noise2x2(qg / 26000.0, 37) - 0.5;
    vec2 d = td_dir_of(wind);
    float v = td_lines(qg + bend * (0.7 * lambda), vec2(-d.y, d.x), lambda, 6000.0, 47, bend.yx);
    return smoothstep(0.55, 0.97, v);
}

/*
    How the grid's organisation o (as td_anvils: g streets, b open cells, a lee waves) arranges the
    low cloud at q (metres, moving with the clouds) and qg (world metres), in the low wind `wind`,
    for heaped cloud depth metres deep with its base at base metres:
      x  multiplies the heaped cloud's cover (rows, rings, crests; clear between)
      y  multiplies the layer cloud's cover (lee-wave crests)
      z  how much the heaped clouds stretch along the low wind (streets; rows of separate,
         roundish clouds, at most half as long again as wide)
      w  how much bigger the heaped clouds grow (where open cells meet)
*/
vec4 td_organise(vec2 q, vec2 qg, vec4 o, vec2 wind, float depth, float base) {
    vec4 r = vec4(1.0, 1.0, 0.0, 0.0);
    if (o.g > 0.01) {
        // (the layer the rolls fill: the cloud and the air under it; the ground's height is not
        // known here, so the base, above sea level, counts for no more than 1500 m)
        float rows = td_street_rows(q, wind, min(base, 1500.0) + depth);
        r.x *= mix(1.0, mix(0.04, 2.6, rows), o.g);
        r.z = 0.5 * o.g;
    }
    if (o.b > 0.01) {
        vec2 c = td_open_cells(q, depth);
        r.x *= mix(1.0, 2.0 * c.x + 0.25 * c.y, o.b);
        r.w = o.b * c.y;
    }
    if (o.a > 0.01) {
        float crest = td_lee_crests(qg, wind);
        r.x *= mix(1.0, mix(0.05, 2.0, crest), o.a);
        r.y *= mix(1.0, 2.4 * crest, o.a);
    }
    return r;
}

// --- heaped cloud ---------------------------------------------------------------------------

// How far inside a rounded turret a point is (about metres; < 0 outside), dm metres from its
// cloud's middle, z above its base: the turret stands at c, rk wide at its widest, zc above the
// base, and rounds over up to its top tk; below zc its sides curve in a little, to a foot about 0.85
// as wide (so from below the cloud's sides bulge out round its base, not a lip round a flat
// plate): an ellipsoid (loaf 0), or with steeper sides and a broader top (loaf 1: a loaf).
float td_column(vec2 dm, float z, vec2 c, float rk, float tk, float zc, float loaf) {
    vec2 dc = (dm - c) / rk;
    float a = z >= zc ? max(tk - zc, 1.0) : 1.9 * zc + 1.0;
    float dz = (z - zc) / a;
    float r2 = dot(dc, dc), z2 = dz * dz;
    z2 *= mix(1.0, z2, loaf);
    // the semi-axis towards the point, so that the depth is about the same on the sides and the top
    return (1.0 - sqrt(r2 + z2)) * mix(rk, a, z2 / max(r2 + z2, 1e-6));
}

/*
    The heaped clouds of one size. Each cell of a jittered grid (s metres; rot turns the grid, so the
    sizes' grids never line up) may hold one cloud. Its middle, size, height, build, base and
    turrets come from a hash of the cell, so the field never repeats; whether it is there, and how
    big it grows, from the local cover (presence), so clouds shrink away towards clear sky instead
    of being cut off. Middles lie 0.25..0.75 across their cell and no cloud reaches further than
    0.75 of it from its middle, so only the 2x2 cells nearest the point can reach it.
    A cloud is a flat base and nt turrets standing on it, half-ellipsoids rounding over all the way
    up: a squat heap is one broad dome with lower domes on its shoulders (cumulus humilis, wider
    than tall); a tall one a narrower tower rising from a broader mass of lower turrets (congestus).
    The cauliflower comes from the creases where they meet and from the billows (td_convective).
      radii: smallest and largest radius (of the cell; most clouds are small, a few large),
      tall: height range (of the depth convection reaches),
      hw: height per visible width (x squattest, y tallest build; the visible width is about
        1.5 R), z up to how many times taller the biggest of them grow where they tower,
      bulge: how much wider (> 1) or narrower the clouds are at this height,
      sdir, stretch: the clouds stretch along sdir, by up to 1 + stretch times,
      grow: how much bigger than their radii they grow (with the cover: td_convective).
    best keeps the cloud the point lies deepest in: x how far inside (> 0, in its radii), y the
    point's height as a fraction of that cloud's, z its radius (metres; for a squat cloud a little
    more than its height, so that its billows are in proportion to it).
*/
void td_cu_size(vec2 q, float z, float s, mat2 rot, int salt, float presence, vec2 radii, vec2 tall,
                vec3 hw, int nt, float depth, float strength, float storm,
                float spread, float bulge, vec2 sdir, float stretch, float grow, inout vec3 best) {
    if (presence <= 0.0) return;
    // no cloud of this size reaches up here
    float zmax = depth * td_saturate(tall.y + 0.12 * storm);
    if (z > max(mix(min(zmax, 1.6 * radii.y * s * hw.y * hw.z), zmax, storm), 100.0)) return;
    vec2 r2 = rot * q / s;
    vec2 wr = rot * sdir;
    vec2 cell0 = floor(r2), f = r2 - cell0;
    vec2 off = vec2(f.x >= 0.5 ? 1.0 : -1.0, f.y >= 0.5 ? 1.0 : -1.0);
    for (int k = 0; k < 4; k++) {
        vec2 cell = cell0 + vec2(float(k & 1), float(k >> 1)) * off;
        vec4 hh = td_hash4(vec3(cell, float(salt)));
        vec3 hi = hh.xyz;                                     // middle (x, z), presence
        float member = smoothstep(hi.z - 0.15, hi.z + 0.15, presence);
        if (member <= 0.0) continue;
        vec3 lo = fract(hh.www * vec3(7.0, 49.0, 343.0) + hh.xyz * 0.37);   // height, base and stretch, size
        float el = 1.0 + stretch * lo.y;
        // its own size (bigger the more cloud there is; smaller where it is only just there),
        // swollen where the cover is near full; never so big that it reaches past the cells
        // searched (1.2 R, el times along sdir)
        float R0 = min(mix(radii.x, radii.y, lo.z * lo.z) * s * sqrt(member) * grow, 0.58 * s / el);
        float R = min(R0 * (1.0 + spread), 0.58 * s / el);
        // its height: from the depth convection reaches, no taller than its width and build allow
        // (only big clouds tower; storms are as tall as the air lets them); and no wider than
        // about 3.5 times its height (1.7 R: a shallow layer makes small clouds, not flat lenses),
        // unless they spread out under the inversion where the cover is near full
        float build = fract(lo.x * 7.31 + hi.x * 3.17);
        float top = depth * td_saturate(mix(tall.x, tall.y, mix(lo.x, lo.z, 0.5)) * mix(0.72, 1.0, strength) + 0.12 * storm);
        top = mix(min(top, 1.6 * R0 * mix(hw.x, hw.y, build) * mix(1.0, hw.z, lo.z)), top, storm);
        top = clamp(top, 100.0, max(depth, 100.0));
        if (z > top) continue;
        R = min(R, 1.7 * top * (1.0 + spread));
        // (wider than that it is a mound of domes, not one flat lens)
        float wide_k = smoothstep(1.1, 1.7, R / top);
        // where the point is: metres from the middle, the cloud stretched along sdir, its sides
        // bulging out and drawing in
        vec2 d = r2 - cell - 0.25 - 0.5 * hi.xy;
        float along = dot(d, wr);
        vec2 dm = (d - wr * (along * (1.0 - 1.0 / el))) * (s / bulge);
        if (dot(dm, dm) > 1.45 * R * R) continue;
        // how tall it is for its width: 0 a squat heap .. 1 a tower
        float tower_k = smoothstep(0.55, 1.3, top / (1.6 * R));
        // the turrets: the lead one broad (a squat heap's whole dome; a tower's column, narrower)
        // near the middle; the others lower domes on its shoulders, some as tall as it
        float g = -1e4;
        for (int t = 0; t < 4; t++) {
            if (t >= nt) break;
            vec4 th = fract(hh.wzyx * (17.31 + 11.13 * float(t)) + lo.xyzx * (3.71 + 5.37 * float(t)));
            vec2 c; float rk, tk, zc, loaf = 0.0;
            if (t == 0) {
                c = (th.xy - 0.5) * ((0.3 + 0.25 * wide_k) * R);
                rk = R * mix(mix(mix(0.82, 0.94, th.z), mix(0.62, 0.74, th.z), wide_k), mix(0.6, 0.76, th.z), tower_k);
                tk = top * mix(mix(0.78, 0.95, th.w), 1.0, tower_k);
                zc = tk * mix(mix(0.22, 0.38, th.y), mix(0.1, 0.25, th.y), tower_k);
                loaf = 0.35 * (1.0 - tower_k);
            } else {
                // (on a squat heap, rounded domes about as tall as wide rising out of the lead's
                // mound: the cauliflower; on a tower, broad shoulders low down)
                vec2 dir = th.xy - 0.5;
                c = dir * (R * mix(mix(0.2, 0.55, th.z), mix(0.45, 0.7, th.z), wide_k) * inversesqrt(max(dot(dir, dir), 1e-4)));
                rk = R * mix(mix(0.36 + 0.06 * wide_k, 0.55, th.w), mix(0.5, 0.66, th.w), tower_k);
                float ht = fract(th.z * 7.13 + th.w * 3.31);
                tk = top * mix(mix(0.6, 1.0, ht), mix(0.3, 0.75, ht), tower_k);
                zc = max(tk - rk * mix(0.75, 1.05, th.y), 0.3 * tk);
            }
            g = max(g, td_column(dm, z, c, rk, tk, zc, loaf));
        }
        // in units of its radius, or of its height where it is squat (so that the billows take
        // about as much off its top as off its sides); the base flat, the condensation level, a
        // little higher under some clouds
        g = g / min(R, 1.2 * top) - 0.5 * (1.0 - smoothstep(0.0, 45.0, z - 60.0 * lo.y));
        if (g > best.x) best = vec3(g, z / top, 0.5 * (R + min(R, 1.2 * top)));
    }
}

/*
    Heaped cloud at q (metres, moving with the clouds), z metres above the base: cumulus,
    congestus and cumulonimbus, each cloud on its own (td_cu_size): many small ones, fewer
    middling ones and, here and there, a few large ones, in clusters and with clear sky between
    (the local cover swings around the weather's cover over tens of kilometres, and org arranges
    it: td_organise). Each rises to its own height in turrets and rounds off; small ones stay
    wider than tall, only the big ones tower. Towers lean downshear. trunk (td_low_cloud): a
    storm's main tower, x metres inside it (< 0 outside), y the point's height as a fraction of
    it. Cellular billows give the cauliflower and its creases; the base frays into wisps (fractus).
*/
float td_convective(vec2 q, float z, float depth, float cover, float tower, float storm, float detail,
                    vec4 org, vec2 low_dir, vec2 trunk) {
    vec2 up = td_upper_dir();
    vec2 qs = q - up * (z * mix(0.1, 0.28, tower));
    // where the clouds cluster and where the sky stays clear (and a gentle warp, so the grids
    // the clouds sit on never show)
    vec2 nn = td_noise2x2(qs / 13000.0, 11);
    float n1 = nn.x, n2 = nn.y;
    qs += (nn - 0.5) * 2400.0;
    float meso = n1 * 0.6 + n2 * 0.4;
    float swing = (1.0 - 0.65 * td_lstep(0.5, 1.0, cover)) * (1.0 - 0.7 * storm) * (1.0 - 0.6 * td_saturate(org.z + org.w));
    float cl = cover * (1.0 + swing * (smoothstep(0.15, 0.85, meso) * 1.5 - 0.75)) * org.x;
    // the storm's trunk: a cloud of its own, 2.5 km in "radius" (so its billows are a tower's)
    vec3 best = vec3(-1.0, 0.0, 1000.0);
    if (trunk.x > -2000.0) best = vec3(trunk.x / 2500.0 - 0.5 * (1.0 - smoothstep(0.0, 45.0, z)), trunk.y, 2500.0);
    if (cl > 0.0) {
        float strength = td_saturate(cl * 1.2);
        // high cover: the clouds swell out sideways, so they merge (where the weather's cover is
        // high, not where streets or cells only gather it)
        float spread = 0.8 * smoothstep(0.4, 1.0, min(cl, cover * 1.15));
        // the sides bulge out and draw in as they rise: stacked lobes, not flutes
        // (not for the light, which sees the coarse shapes only)
        float bulge = 1.0;
        if (detail > 0.0) {
            vec4 bl = td_shape(vec3(qs.x / 2300.0, z / 2200.0 + 0.42, qs.y / 2300.0));
            bulge += 0.16 * (bl.g * 0.6 + bl.b * 0.4 - 0.5);
        }
        // the large clouds come in some regions and not in others (and where open cells meet)
        float large = max(td_lstep(0.35, 0.75, n1), max(org.w, storm));
        // where streets and cells gather the cloud, it comes in middling clouds more than in specks
        float gather = td_saturate(org.x - 1.0);
        // stretched along the wind aloft a little, along the low wind in streets
        vec2 sdir = mix(up, low_dir, smoothstep(0.0, 0.5, org.z));
        float sl = length(sdir);
        sdir = sl > 0.05 ? sdir / sl : low_dir;
        float stretch = max(0.25, org.z);
        // how tall for their width (height per visible width): small clouds stay squat (humilis),
        // middling ones grow to as tall as wide (mediocris), and where the air lets them tower
        // the bigger ones grow taller than wide (congestus)
        float grow = sqrt(tower);
        // how much of the sky they fill follows the cover: few small clouds where it is low; more,
        // then bigger ones as it rises (the middling and large ones most), until near full cover
        // they spread and merge, with gaps between (broken cloud), not a deck
        float fk = smoothstep(0.15, 0.85, cl);
        td_cu_size(qs, z, 1100.0, mat2(1.0, 0.0, 0.0, 1.0), 1,
                   td_saturate(2.3 * cl) * (1.0 - 0.5 * storm) * (1.0 - 0.35 * gather),
                   vec2(0.2, 0.55), vec2(0.4, 0.95), vec3(0.35, 0.85, mix(1.0, 1.3, grow)), 2,
                   depth, strength, storm, spread, bulge, sdir, stretch, mix(1.2, 1.5, fk), best);
        td_cu_size(qs, z, 3200.0, mat2(0.8196, 0.5729, -0.5729, 0.8196), 2,
                   td_saturate(2.0 * cl + 0.05 + 0.4 * tower + 0.45 * gather),
                   vec2(0.18, 0.58), vec2(0.3, 1.0), vec3(0.45, 1.05, mix(1.0, 2.6, grow)), 3,
                   depth, strength, storm, spread, bulge, sdir, stretch, mix(1.2, 2.6, fk), best);
        // (the large ones follow the weather's cover, swung, but not where rows and rings only
        // gather it: there the walls are of middling clouds, the biggest where cells meet)
        float cw = cl / max(org.x, 1.0);
        td_cu_size(qs, z, 9000.0, mat2(0.2963, 0.9551, -0.9551, 0.2963), 3,
                   td_saturate(1.6 * cw - 0.35 + 0.25 * storm + 0.5 * org.w) * max(large, smoothstep(0.35, 0.8, cw)),
                   vec2(0.22, 0.6), vec2(0.6, 1.0), vec3(0.5, 1.2, mix(1.0, 2.6, grow)), 4,
                   depth, strength, storm, spread, bulge, sdir, stretch * 0.5, mix(1.0, 1.5, fk), best);
    }
    if (best.x <= -0.12) { td_inscatter = 1.0; return 0.0; }
    // soft inside (so the billows can cut deep creases), and a little way out (so the lobes can
    // swell out of the shape as well as the creases cut into it: on the whole the cloud keeps its
    // size), zero beyond
    float body = smoothstep(-0.12, 0.4, best.x);
    float coarse = body;
    float hh = best.y;
    // the billows: all octaves near; far away the coarse lobes still, on clouds big enough to show
    // them (a storm's tower 100 km off), not on small ones (they would only shimmer)
    float det = max(detail, td_far_detail * smoothstep(0.012, 0.035, best.z / max(td_view_m, 1.0)));
    if (det > 0.0) {
        vec3 p3 = vec3(qs.x, z, qs.y);
        // billows in proportion to the cloud: small for a small cumulus, broad on a tower
        float b1 = clamp(best.z * 1.4, 320.0, mix(1500.0, 2900.0, tower));
        vec4 da = td_detail_noise(p3 / b1);
        // the finest octaves only near (far away they would only shimmer: they fade as their
        // billows shrink to a pixel or two)
        float fine = detail > 0.0 ? 1.0 - smoothstep(3.0 * b1, 8.0 * b1, td_view_m) : 0.0;
        vec4 db = fine > 0.0 ? td_detail_noise(p3 / (b1 * 0.29) + 0.37) : vec4(0.5);
        // the lobes (three octaves, contrast raised so the outline follows them: round bulges
        // with deep creases between), and finer billows on them
        float lobes = td_saturate((da.r * 0.5 + da.g * 0.3 + da.b * 0.2 - 0.28) / 0.44);
        float billow = lobes * 0.72 + mix(0.5, db.r * 0.5 + db.g * 0.3 + db.b * 0.2, fine) * 0.28;
        float wisp = mix(da.a, da.a * 0.55 + db.a * 0.45, fine);
        // the base frays into wisps (the lowest tens of metres); the sides, billowed right down
        // to it, and the tops are crisp billows
        float base_k = smoothstep(15.0, 80.0, z);
        float rag = mix(wisp, 1.0 - billow, base_k);
        // (the base is flat, the condensation level, but ragged)
        body = td_saturate(td_remap(body, rag * mix(0.55, 0.78, base_k) * det, 1.0, 0.0, 1.0));
        // crisp, solid lobes: from clear to dense within some tens of metres, whatever the size,
        // but never sharper than a couple of pixels (far small clouds would sparkle)
        float crisp = mix(1.9, 2.6, base_k) * max(1.0, best.z / 450.0);
        body = td_saturate(body * min(crisp, max(1.2, best.z / (0.012 * td_view_m + 1.0))));
    } else {
        // (the billows' mean, so that the coarse cloud, for the light and the shadows and far
        // away, is as big as the billowed one)
        body = td_saturate(td_remap(body, 0.38, 1.0, 0.0, 1.6));
    }
    // light scattered onward: dark creases and a darker base, bright domed tops
    float depth_p = 0.05 + pow(td_saturate(coarse), mix(0.5, 2.0, smoothstep(0.3, 0.85, hh)));
    float vertical_p = pow(td_saturate(td_remap(hh, 0.0, 0.16, 0.12, 1.0)), 0.8);
    td_inscatter = mix(1.0, td_saturate(depth_p) * vertical_p, 0.6);
    return body;
}

/*
    The low cloud and the towers at q (metres, moving with the clouds), height hm (metres above
    sea level), under grid cell w with layers l, read at world xz (blocks): heaped cloud
    (td_convective), stratocumulus as a layer of closed cells, stratus and nimbostratus as a sheet;
    arranged by the grid's organisation (td_organise).
*/
float td_low_cloud(vec2 q, vec2 xz, float hm, vec4 w, vec4 l, float detail) {
    float cover = w.r;
    td_inscatter = 1.0;
    if (cover < 0.01) return 0.0;
    float base = td_base_m();
    float span = td_tropo_m() - base;
    float depth = max(w.g * span, 150.0);
    // a storm's trunk stands to the tropopause wherever the tops pass its threshold (the grid's tops
    // fall off round a storm over a cell or two: on the coarse far page that would round the
    // tower off into a cone well under its anvil)
    float tdepth = w.g > 0.5 ? span * mix(w.g, 0.97, smoothstep(0.56, 0.7, w.g)) : depth;
    float z = hm - base;
    if (z < 0.0 || z > max(depth, tdepth)) return 0.0;
    float h = z / depth;
    float form = l.r;
    float tower = smoothstep(0.25, 0.6, w.g);       // vertical growth: congestus and cumulonimbus
    float storm = smoothstep(0.5, 0.85, w.g);
    float heaped = max(1.0 - smoothstep(0.2, 0.55, form), tower);
    float st = smoothstep(0.6, 0.92, form) * (1.0 - tower);   // a smooth sheet
    float sc = max(0.0, 1.0 - heaped - st);                   // a lumpy layer between
    // the cover is shared between the heaps and the layer, each at full density where it is: as
    // the form turns from heaps to a layer, the layer's cells come in among fewer heaps (broken
    // cloud), and neither fades into a veil over the whole sky
    float c_h = cover * heaped;
    float c_l = heaped < 0.999 ? td_saturate(1.0 - (1.0 - cover) / max(1.0 - c_h, 1e-3)) : 0.0;

    // streets, open cells, lee waves
    vec4 org = vec4(1.0, 1.0, 0.0, 0.0);
    vec2 wind = uWindVector;
    vec4 o = td_anvils(xz);
    if (o.g + o.b + o.a > 0.01) {
        wind = td_wind(xz);
        org = td_organise(q, xz * td_mpb(), o, wind, depth, base);
    }

    float d = 0.0;
    if (heaped > 0.01) {
        // a storm's trunk: where the weather's cloud tops stand high (above about 0.6 of the way to
        // the tropopause) one massive tower rises from the base into the anvil, its walls along
        // that contour of the tops (metres inside it, from their slope), flaring a little as it
        // meets the anvil; the heaped clouds round it stay lower (towers stepping up to it; and on
        // the coarse far page, where the tops slope over a whole 5 km cell, not a cone of them)
        vec2 trunk = vec2(-1e4, 0.0);
        float cdepth = depth;
        if (w.g > 0.45 || (w.g > 0.3 && td_edge_fade(td_near_uv(xz)) < 1.0)) {
            float e = 700.0 / td_mpb();
            vec2 gr = vec2(td_sample(xz + vec2(e, 0.0)).g, td_sample(xz + vec2(0.0, e)).g) - w.g;
            float slope = max(length(gr) / 700.0, 1.5e-5);                 // per metre
            float thr = 0.62 - 0.08 * smoothstep(0.55, 0.9, z / span);
            trunk = vec2(min((w.g - thr) / slope, max(depth, tdepth) - z), z / max(depth, tdepth));
            float near_t = smoothstep(0.0, 0.25, w.g + slope * 3000.0 - thr) * (1.0 - smoothstep(thr - 0.04, thr, w.g));
            cdepth = depth * (1.0 - 0.55 * near_t);
        }
        d = td_convective(q, z, cdepth, c_h, tower, storm, detail, org, td_dir_of(wind), trunk);
    }
    float ins = td_inscatter;
    if (sc + st > 0.01 && c_l > 0.005) {
        float lc = min(c_l * org.y, 1.0);
        float shape = 0.0;
        float mid = 1.0;
        if (sc > 0.01) {
            // closed cells: rounded cells 1 to 3 km across, domed, some thicker than others, with
            // thin clear seams between (wider where the cover is less); as many of them as the
            // cover asks for, the rest of the sky clear
            // (over tens of kilometres the seams open and close, and the cover swings: here a solid
            // deck with only darker seams, there cells standing apart, or none)
            vec2 bend = td_noise2x2(q / 6000.0, 21) - 0.5;
            float open_m = smoothstep(0.25, 0.75, td_noise2(mat2(0.8, 0.6, -0.6, 0.8) * q / 17000.0, 23) * 0.7
                                                + td_noise2(mat2(0.28, -0.96, 0.96, 0.28) * q / 7000.0, 24) * 0.3);
            // lumpy, wavy walls (leaning with height), and lumps on the tops
            vec4 sw = td_shape(vec3(q.x, z * 0.6, q.y) / 3800.0 + 0.19);
            vec4 c = td_cells(q / 1900.0 + bend * 0.6 + (sw.gb - 0.5) * 0.45, 22, 0.8);
            float gap = mix(0.2, -0.04, td_saturate((lc - 0.15) * 1.25)) * (1.0 + 0.6 * bend.x) * mix(0.3, 1.5, open_m);
            // rounded cells, thinning towards the walls between them and into the corners
            mid = min(smoothstep(gap, gap + 0.45, c.y), smoothstep(1.05, 0.35, c.x));
            // each a pillow, round in section: thickest in its middle, some higher than others
            float vv = 2.0 * td_saturate(h / (mix(0.6, 1.0, c.w) * (0.8 + 0.4 * sw.r))) - 1.0;
            float cell = max(smoothstep(0.0, 0.15, mid - 0.8 * vv * vv), 0.55 * (1.0 - open_m) * (1.0 - vv * vv));
            // (each cell there or not by its own hash: as many as the local cover asks for, a
            // little more where the seams close)
            float lcm = td_saturate(lc + (0.5 - open_m) * 0.9 * min(lc, 1.0 - lc));
            cell *= smoothstep(c.w - 0.1, c.w + 0.1, 1.5 * lcm + 0.1);
            shape = cell * sc;
        }
        if (st > 0.01) {
            vec4 s = td_shape_nt(vec3(q.x, z + 1777.0, q.y) / 26000.0, q / 70200.0);
            shape += (0.72 + 0.28 * s.r) * (1.0 - smoothstep(0.7, 1.0, h)) * st;
        }
        shape /= max(sc + st, 1e-3);
        float bottom = smoothstep(0.0, mix(0.06, 0.18, st), h);
        // (the cells fill their share of the sky by their number; the sheet by how much of it
        // stands above the threshold)
        float thr = mix(0.2, 1.0 - lc, st / max(sc + st, 1e-3));
        float layer = td_saturate(td_remap(shape * bottom, thr, 1.0, 0.0, 1.0)) * mix(0.6, 1.0, lc);
        if (layer > 0.0 && detail > 0.0) {
            vec4 dt = td_detail_noise(vec3(q.x, z, q.y) / mix(1100.0, 3600.0, st));
            float fbm = dt.r * 0.625 + dt.g * 0.25 + dt.b * 0.125;
            float erode = mix(fbm, 1.0 - fbm, td_saturate(h * 7.0));
            layer = td_saturate(td_remap(layer, erode * mix(0.4, 0.16, st) * detail, 1.0, 0.0, 1.0));
        }
        float lit = pow(td_saturate(td_remap(h, 0.0, 0.3, 0.35, 1.0)), 0.8) * mix(0.75, 1.0, mid);
        ins = mix(ins, lit, layer / max(layer + d, 1e-4));
        d = max(d, layer);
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
    // (a 2D noise sliding sideways with height: the walls lean one way, then another)
    vec2 qw = (p.xz - uCloudDriftXZ) * mpb / 5200.0 + vec2(0.37, -0.61) * (hm / 3400.0);
    vec2 off = td_noise2x2(qw, 9) - 0.5;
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
    if (keep > 0.0 && z > 0.0) cloud = td_low_cloud(q, xzw, hm, w, l, detail) * keep;

    // the anvil (incus): spread downwind from a storm's top (worked out over the whole grid) and
    // flattened under the tropopause, thick where it grows out of the storm's trunk and thinning
    // downwind, a wedge, into translucent, fibrous ice (cirrus spissatus) streaked along the wind;
    // pouches (mammatus) hang from its underside near the storm, and an overshooting dome punches
    // above the deck over an updraught in the core
    if (z > 0.5 * span && z < span + 2200.0) {
        float a = td_anvils(p.xz).r;
        float core = smoothstep(0.55, 0.85, w.g) * w.r;
        if (a > 0.01) {
            vec2 r = vec2(dot(q, upper), dot(q, vec2(-upper.y, upper.x)));
            vec4 f1 = td_shape(vec3(r.x / 70000.0, z / 5000.0, r.y / 3800.0));
            vec4 f2 = td_detail_noise(vec3(r.x / 30000.0, z / 1700.0, r.y / 1400.0) + 0.31);
            float fib = f1.r * 0.6 + f2.a * 0.4;
            float aa = a * (0.5 + 1.0 * fib);
            float aw = smoothstep(0.03, 1.0, aa);
            float thick = mix(250.0, 0.42 * span, aw * aw) * (0.8 + 0.4 * f1.g);
            // (over the storm's trunk it reaches down to meet it: the tower spreads into it)
            thick = max(thick, 0.36 * span * core);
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
        // the overshooting top: a billowed dome a few kilometres wide over an updraught in the
        // core (one per cell of 11 km), up to 1.5 km above the deck
        if (core > 0.2 && z > span - 400.0) {
            float upd = 1.0 - smoothstep(0.05, 0.36, td_cells(q / 11000.0, 61, 1.0).x);
            vec4 s = td_shape(vec3(q.x, z * 1.4, q.y) / 8000.0);
            float bill = s.g * 0.6 + s.b * 0.4;
            float dome = core * (1.0 - smoothstep(0.0, 1.0 + 1900.0 * upd * core * (0.6 + 0.6 * bill), z - span + 250.0));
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
            vec4 s = td_shape_nt(vec3(r.x / 2600.0, z / 2400.0 + 0.31, r.y / 4400.0), q / 9000.0);
            vec4 big = vec4(td_noise2(q / 21000.0, 13), td_noise2(q / 33000.0, 14), 0.0, 0.0);
            big.r = smoothstep(0.2, 0.8, big.r);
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
        // in trapped lee waves the lenses line up along the crests, across the wind
        vec4 o = td_anvils(qs / td_mpb());
        if (o.a > 0.01) {
            float crest = td_lee_crests(qs, td_wind(qs / td_mpb()));
            float band = smoothstep(0.45, 0.9, crest) * smoothstep(0.3, 0.6, n.g * 0.5 + n.b * 0.5 + 0.25 * lens);
            foot = mix(foot, max(foot * 0.5, band * min(1.0, 0.4 + lens)), o.a);
        }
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
    vec4 a = td_shape_nt(vec3(r.x / 110000.0, r.y / 7000.0, 0.41), r / vec2(60000.0, 16000.0));
    vec4 b = td_shape_nt(vec3(r.x / 26000.0, r.y / 1400.0, 0.83), r / vec2(20000.0, 5000.0));
    float fibres = a.r * 0.55 + b.r * 0.3 + b.a * 0.15;
    float bands = smoothstep(0.2, 0.8, td_noise2(r / vec2(90000.0, 30000.0), 15));
    float patchy = cover * mix(1.0, 0.3 + 1.2 * bands, 1.0 - smoothstep(0.7, 1.0, cover));
    float ci = td_saturate(td_remap(fibres, 1.0 - 0.85 * patchy, 1.0, 0.0, 1.0));
    float veil = smoothstep(0.6, 0.95, cover) * (0.4 + 0.3 * a.g);
    vec4 c = td_shape_nt(vec3(q / 2400.0, 0.27), q / 8000.0);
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
        float fine_dt = min(coarse, max(t * 0.0075, 1.6 * fine_min));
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
        td_view_m = metres;
        vec4 w, l;
        float near_detail = detail * (1.0 - smoothstep(25000.0, 70000.0, metres));
        td_far_detail = detail;     // (the coarse billows of big far clouds; not for the light)
        vec2 d = td_density_cell(p, deep_only, near_detail, w, l);
        td_far_detail = 0.0;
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

        // light from the sun through the cloud above, in growing steps (metres: 30, 66, 145, ...);
        // far away, where a pixel spans more than the first steps, they merge into fewer, longer
        // ones reaching about as far (each doubling of the distance from 6 km on drops one)
        float od = 0.0, seg = 30.0, along = 0.0;
        float saved_lod = td_lod;
        td_lod = max(td_lod, 1.0);
        // (and one more where little of what lies behind still shows through)
        int merge = min(int(clamp(log2(metres / 6000.0) + 1.0, 0.0, 3.0)) + (r.transmittance < 0.3 ? 1 : 0),
                        max(light_steps - 2, 0));
        seg *= pow(2.2, float(merge));
        int detail_steps = (light_steps >= 6 ? 3 : (light_steps >= 4 ? 2 : 1)) - merge;
        for (int j = 0; j < 8; j++) {
            if (j >= light_steps - merge) break;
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
            // (far away the nearest sample merges into the next)
            float o1 = metres < 12000.0 && r.transmittance > 0.3 ? td_density(p + vec3(o.x * 180.0, 180.0 / mpb, o.y * 180.0), deep_only, 0.0).x : -1.0;
            float o2 = td_density(p + vec3(-o.y * 600.0, 600.0 / mpb, o.x * 600.0), deep_only, 0.0).x;
            occ = (o1 < 0.0 ? o2 * 600.0 : o1 * 180.0 + o2 * 420.0)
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
    td_view_m = 0.0;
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
