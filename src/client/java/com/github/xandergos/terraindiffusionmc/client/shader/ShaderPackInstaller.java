package com.github.xandergos.terraindiffusionmc.client.shader;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Puts the regional weather into shader packs, on this computer only:
 * <ul>
 *   <li>writes the mod's own pack, "Terrain Diffusion Weather (standalone).zip", into the
 *       shaderpacks folder: clouds, storms and rain shafts to the horizon, swaying plants, cloud
 *       shadows, with vanilla-like lighting;</li>
 *   <li>for every Photon pack in that folder (zip or folder), writes a patched copy next to it,
 *       "&lt;name&gt; + TD Weather.zip", that draws the regional weather. The original is not
 *       touched, and no part of Photon is shipped with the mod: the patch adds the mod's own
 *       include files and a few lines that call them, on the user's own copy.</li>
 * </ul>
 * A copy is rewritten when the original changes, or the mod's shaders or patch do. Pure Java (no game classes), so it
 * also runs from the command line: {@code java -cp terrain-diffusion-mc.jar
 * com.github.xandergos.terraindiffusionmc.client.shader.ShaderPackInstaller <shaderpacks folder>
 * [metres per block] [sea level]}.
 */
public final class ShaderPackInstaller {
    /**
     * Bumped when the way copies are written changes. A change to the bundled shaders or to the
     * patch's edits needs no bump: the marker also holds a fingerprint of them ({@link #stamp()}).
     */
    static final String VERSION = "4";
    static final String STANDALONE_NAME = "Terrain Diffusion Weather (standalone).zip";
    static final String SUFFIX = " + TD Weather.zip";
    private static final String MARKER = "shaders/td_weather_patch.txt";
    private static final String RESOURCES = "/td_shaders/";

    /** The files bundled with the mod: shared include, Photon glue, standalone pack. */
    private static final String[] INCLUDE = {"include/td/td_weather.glsl"};
    private static final String[] PHOTON_GLUE = {
            "photon/td_photon_coverage.glsl", "photon/td_photon_storms.glsl", "photon/td_photon_shadow.glsl",
            "photon/td_photon_puddles.glsl", "photon/td_photon_sky.glsl", "photon/td_photon_upscaling.glsl"};

    /** What happened to one pack. */
    public record Result(String pack, String output, String status, List<String> skipped) {
    }

    private ShaderPackInstaller() {
    }

    public static void main(String[] args) throws IOException {
        if (args.length < 1) {
            System.out.println("usage: ShaderPackInstaller <shaderpacks folder> [metres per block] [sea level]");
            return;
        }
        float mpb = args.length > 1 ? Float.parseFloat(args[1]) : 5f;
        int sea = args.length > 2 ? Integer.parseInt(args[2]) : 63;
        for (Result r : installAll(Path.of(args[0]), mpb, sea, System.out::println)) {
            System.out.println(r.pack() + ": " + r.status() + (r.output() == null ? "" : " -> " + r.output())
                    + (r.skipped().isEmpty() ? "" : " (not patched: " + String.join(", ", r.skipped()) + ")"));
        }
    }

    /**
     * Installs the standalone pack and patches every Photon pack in {@code shaderpacks}.
     *
     * @param metresPerBlock world scale, for Photon's cloud scale (its option keeps working)
     * @param seaLevel       sea level of the world, for Photon's sea level option
     */
    public static List<Result> installAll(Path shaderpacks, float metresPerBlock, int seaLevel, Consumer<String> log)
            throws IOException {
        Files.createDirectories(shaderpacks);
        List<Result> results = new ArrayList<>();
        results.add(installStandalone(shaderpacks));
        List<Path> packs;
        try (Stream<Path> s = Files.list(shaderpacks)) {
            packs = s.filter(ShaderPackInstaller::mayBePhoton).sorted().toList();
        }
        for (Path pack : packs) {
            try {
                Result r = patchPhoton(pack, metresPerBlock, seaLevel);
                if (r != null) results.add(r);
            } catch (IOException | RuntimeException e) {
                log.accept("Could not patch " + pack.getFileName() + ": " + e);
                results.add(new Result(pack.getFileName().toString(), null, "failed: " + e.getMessage(), List.of()));
            }
        }
        return results;
    }

    private static boolean mayBePhoton(Path p) {
        String name = p.getFileName().toString();
        String lower = name.toLowerCase(Locale.ROOT);
        if (!lower.contains("photon") || name.endsWith(SUFFIX)) return false;
        return Files.isDirectory(p) || lower.endsWith(".zip");
    }

    // --- the standalone pack --------------------------------------------------------------------

    static Result installStandalone(Path shaderpacks) throws IOException {
        Path out = shaderpacks.resolve(STANDALONE_NAME);
        if (upToDate(out, null)) return new Result(STANDALONE_NAME, STANDALONE_NAME, "up to date", List.of());
        Map<String, byte[]> files = new LinkedHashMap<>();
        for (String f : list("standalone/files.txt")) files.put(f, resource("standalone/" + f));
        files.put("shaders/include/td/td_weather.glsl", resource(INCLUDE[0]));
        files.put(MARKER, marker("standalone", List.of(), List.of()));
        writeZip(out, files);
        return new Result(STANDALONE_NAME, STANDALONE_NAME, "installed", List.of());
    }

    // --- Photon -----------------------------------------------------------------------------------

    /** One change to Photon: every edit must find its anchor, or none is made. */
    private record Edit(String file, String anchor, String replacement) {
    }

    private record Patch(String name, List<Edit> edits) {
    }

    private static List<Patch> photonPatches(float metresPerBlock, int seaLevel) {
        String tag = "// Terrain Diffusion: regional weather (added by the mod's patcher)\n";
        List<Patch> patches = new ArrayList<>();
        patches.add(new Patch("weather uniforms and functions", List.of(new Edit("shaders/include/global.glsl",
                "#include \"/settings.glsl\"\n",
                "#include \"/settings.glsl\"\n\n" + tag + "#include \"/include/td/td_weather.glsl\"\n"))));
        patches.add(new Patch("cloud coverage", List.of(
                new Edit("shaders/include/sky/clouds/coverage_map.glsl",
                        "float clouds_cumulus_local_coverage(vec2 pos) {\n",
                        "float td_photon_local_coverage(vec2 pos) {\n"),
                new Edit("shaders/include/sky/clouds/coverage_map.glsl",
                        "vec2 project_clouds_cumulus_coverage_map(vec3 pos) {\n",
                        tag + "#include \"/include/td/td_photon_coverage.glsl\"\n\n"
                                + "vec2 project_clouds_cumulus_coverage_map(vec3 pos) {\n"))));
        patches.add(new Patch("the weather's clouds (all of them, or the storms over Photon's own)", List.of(
                new Edit("shaders/include/sky/clouds.glsl", "CloudsResult draw_clouds(\n",
                        "CloudsResult td_photon_draw_clouds(\n"),
                new Edit("shaders/include/sky/clouds.glsl", "#endif // INCLUDE_SKY_CLOUDS\n",
                        tag + "#include \"/include/td/td_photon_storms.glsl\"\n\n#endif // INCLUDE_SKY_CLOUDS\n"))));
        patches.add(new Patch("cloud shadows", List.of(
                new Edit("shaders/include/lighting/cloud_shadows.glsl", "vec2 render_cloud_shadow_map(vec2 uv) {\n",
                        tag + "#include \"/include/td/td_photon_shadow.glsl\"\n\nvec2 render_cloud_shadow_map(vec2 uv) {\n"),
                new Edit("shaders/include/lighting/cloud_shadows.glsl", "    return vec2(shadow, shadow_cumulus_only);\n",
                        "    td_photon_shadow(shadow, shadow_cumulus_only, ray_origin); " + tag
                                + "    return vec2(shadow, shadow_cumulus_only);\n"))));
        // Photon's map of cloud shadows fades out on ground above its own cloud layer (1.2 to 2.4 km
        // above sea level), so it also faded on high plateaus under the weather's clouds, which start
        // at their own base. While the weather draws the clouds, ground fades out of the map over
        // the first 1.2 km above that base.
        patches.add(new Patch("cloud shadows up to the weather's cloud base", List.of(
                new Edit("shaders/include/lighting/cloud_shadows.glsl",
                        "    float altitude_fraction\n        = linear_step(clouds_cumulus_radius, clouds_cumulus_top_radius, r);\n",
                        "    float altitude_fraction\n        = linear_step(clouds_cumulus_radius, clouds_cumulus_top_radius, r);\n"
                                + "    " + tag
                                + "    if (td_replaces_clouds()) {\n"
                                + "        altitude_fraction = linear_step(uCloudBaseAltitudeY,\n"
                                + "            uCloudBaseAltitudeY + 1200.0 / td_mpb(), scene_pos.y + eyeAltitude);\n"
                                + "    }\n"))));
        // Photon draws its clouds a quarter of the resolution at a time, each 4x4 block for the
        // farthest depth in it, and carries the frames before along with its own cloud wind. The
        // weather's low clouds and rain lie in front of terrain: the sky's clouds were laid over
        // trees and cacti and dragged across them, piling up while the player stood still (a grey,
        // dithered veil). Under the weather each pixel is drawn for its own depth, and the
        // upscaling keeps the sky with the weather's drift and terrain with only what lies in
        // front of it (td_photon_upscaling.glsl).
        patches.add(new Patch("the weather's clouds and rain in front of terrain, without a veil", List.of(
                new Edit("shaders/program/d1_clouds.fsh",
                        "    // Get maximum depth from area covered by this fragment\n"
                                + "    float depth_max = depth_max_4x4(depthtex1, taau_render_scale);\n",
                        "    // Get maximum depth from area covered by this fragment\n"
                                + "    " + tag
                                + "    // (under the weather: the depth of the pixel drawn this frame)\n"
                                + "    float depth_max = td_active()\n"
                                + "        ? texelFetch(depthtex1, min(checkerboard_pos, ivec2(view_res) - 1), 0).x\n"
                                + "        : depth_max_4x4(depthtex1, taau_render_scale);\n"),
                new Edit("shaders/program/d1_clouds.fsh",
                        "    float depth_lod\n        = depth_max_4x4(lod_depth_tex_shading, lod_depth_tex_scale);\n",
                        "    float depth_lod = td_active() " + "/* " + "Terrain Diffusion */\n"
                                + "        ? texelFetch(lod_depth_tex_shading, min(checkerboard_pos, ivec2(view_res) - 1), 0).x\n"
                                + "        : depth_max_4x4(lod_depth_tex_shading, lod_depth_tex_scale);\n"),
                new Edit("shaders/program/d1_clouds.fsh",
                        "    clouds.xyz += draw_aurora(ray_dir, dither) * clouds.w;\n",
                        "    " + tag
                                + "    // (not on terrain: the weather lays this pixel over terrain whatever it holds)\n"
                                + "    if (!td_active() || distance_to_terrain < 0.0)\n"
                                + "    clouds.xyz += draw_aurora(ray_dir, dither) * clouds.w;\n"),
                new Edit("shaders/program/d2_clouds_upscaling.fsh",
                        "#include \"/include/utility/space_conversion.glsl\"\n",
                        "#include \"/include/utility/space_conversion.glsl\"\n\n" + tag
                                + "#include \"/include/td/td_photon_upscaling.glsl\"\n"),
                new Edit("shaders/program/d2_clouds_upscaling.fsh",
                        "#if !defined WORLD_OVERWORLD\n    return;\n#endif\n",
                        "#if !defined WORLD_OVERWORLD\n    return;\n#endif\n\n    " + tag
                                + "    if (td_active()) {\n"
                                + "        vec4 td_history;\n"
                                + "        vec3 td_data;\n"
                                + "        td_upscale_clouds(uv, dst_texel, src_texel, is_hand, td_history, td_data);\n"
                                + "        clouds_history = td_history;\n"
                                + "        clouds_data = td_data;\n"
                                + "        return;\n"
                                + "    }\n"))));
        // The sun's disc is about 260 times as bright as the sky around it, and the weather's clouds
        // leave up to 1 % of it (they stop marching there): a crisp sun showed through any deck.
        // Behind them, the discs of the sun and moon fade as behind Photon's own clouds.
        patches.add(new Patch("the sun and moon behind the weather's clouds", List.of(
                new Edit("shaders/include/sky/sky.glsl", "const float sun_luminance = rcp(\n",
                        tag + "#include \"/include/td/td_photon_sky.glsl\"\n\nconst float sun_luminance = rcp(\n"),
                new Edit("shaders/include/sky/sky.glsl", "    // Shader sun\n    sky += draw_sun(ray_dir);\n",
                        "    // Shader sun\n    sky += draw_sun(ray_dir) * td_photon_disc_visibility(clouds_and_aurora.a); " + tag),
                new Edit("shaders/include/sky/sky.glsl", "    sky += moon.rgb;\n",
                        "    sky += moon.rgb * td_photon_disc_visibility(clouds_and_aurora.a); " + tag))));
        // Photon's light shafts fill the air from the ground to the middle of its own cloud layer
        // (1.2 to 2.4 km), with the cloud shadow map, and its sky takes them as lying in front of
        // every cloud. The weather's clouds start lower (300 m above the ground in humid air), so
        // the shafts' haze lay over them and their shadows showed as flat dark copies of them on a
        // bright sky, while the clouds faded out behind. Their amount came from Photon's own
        // coverage, which with the weather's humidity is high in any humid climate however clear
        // the sky. While the weather draws the clouds: the shafts stop at its cloud base, and come
        // with its cover over the player (Photon's thresholds).
        patches.add(new Patch("light shafts below the weather's clouds", List.of(
                new Edit("shaders/include/sky/crepuscular_rays.glsl",
                        "    const float volume_outer_radius\n        = clouds_cumulus_radius + clouds_cumulus_thickness * 0.5;\n",
                        "    float volume_outer_radius\n        = clouds_cumulus_radius + clouds_cumulus_thickness * 0.5;\n"
                                + "    " + tag
                                + "    if (td_replaces_clouds()) {\n"
                                + "        volume_outer_radius = max(planet_radius + max(uCloudBaseAltitudeY, 0.0) * CLOUDS_SCALE,\n"
                                + "                                  volume_inner_radius + 1.0);\n"
                                + "    }\n"),
                new Edit("shaders/include/weather/clouds.glsl", "\n    return params;\n}\n",
                        "\n    " + tag
                                + "    if (td_replaces_clouds()) {\n"
                                + "        params.crepuscular_rays_amount = dampen(clamp01(2.0 * weather.humidity))\n"
                                + "            * linear_step(0.45, 0.7, uWeatherHere.x);\n"
                                + "    }\n"
                                + "\n    return params;\n}\n"))));
        // Photon's puddles follow Iris' wetness, which follows the rain level and dries in a fixed
        // way (and its puddles turn to mirrors at any wetness at all). Under the regional weather
        // they follow the water the mod keeps on the ground (uGroundWater), which dries with the
        // sun, the wind and the air; the gate before them in the deferred pass asks the same.
        patches.add(new Patch("wet ground and puddles that dry after the rain", List.of(
                new Edit("shaders/include/surface/rain_puddles.glsl", "bool get_rain_puddles(\n",
                        "bool td_photon_get_rain_puddles(\n"),
                new Edit("shaders/include/surface/rain_puddles.glsl", "#endif // INCLUDE_MISC_RAIN_PUDDLES\n",
                        tag + "#include \"/include/td/td_photon_puddles.glsl\"\n\n#endif // INCLUDE_MISC_RAIN_PUDDLES\n"),
                new Edit("shaders/program/d4_deferred_shading.fsh",
                        "        if (wetness > eps && biome_may_rain > eps) {\n",
                        "        if ((uWeatherActive > 0.5 ? max(uGroundWater.x, uGroundWater.y) : wetness) > eps\n"
                                + "            && biome_may_rain > eps) { " + tag))));
        patches.add(new Patch("darker sky light under storms", List.of(new Edit("shaders/program/d0_sky_map.vsh",
                "    ambient_color = get_ambient_color();\n",
                "    ambient_color = get_ambient_color();\n    ambient_color *= td_ambient_dim_here(); " + tag))));
        patches.add(new Patch("temperature, humidity and wind", List.of(new Edit("shaders/include/weather/core.glsl",
                "    weather.wind = weather_wind();\n",
                "    weather.wind = weather_wind();\n\n    " + tag
                        + "    if (uWeatherActive > 0.5) {\n"
                        + "        weather.temperature = clamp((uWeatherHere.z + 5.0) / 40.0, 0.0, 1.0);\n"
                        + "        weather.humidity = clamp(uWeatherHere.w, 0.0, 1.0);\n"
                        + "        weather.wind = clamp(length(uWindVector) / 14.0, 0.0, 1.0);\n"
                        + "    }\n"))));
        patches.add(new Patch("plants swaying with the wind", List.of(new Edit("shaders/include/vertex/displacement.glsl",
                "    const float wind_angle = 30.0 * degree;\n",
                "    " + tag
                        + "    if (uWeatherActive > 0.5) {\n"
                        + "        return td_wind_displacement(world_pos, wind_strength / (0.25 + 0.66 * rainStrength), is_tall_plant_top_vertex);\n"
                        + "    }\n\n"
                        + "    const float wind_angle = 30.0 * degree;\n"))));
        patches.add(new Patch("clouds to the edge of the drawn world", List.of(new Edit("shaders/include/sky/clouds/cumulus.glsl",
                "    const float max_ray_length = 2e4;\n",
                "    float max_ray_length = td_active() ? max(2e4, td_cloud_reach() * CLOUDS_SCALE) : 2e4; " + tag))));
        // the world's scale and sea level as Photon's defaults (both stay options in its menu)
        String scale = String.format(Locale.ROOT, "%.1f", Math.max(1f, Math.min(60f, metresPerBlock)));
        String sea = String.format(Locale.ROOT, "%.1f", (float) seaLevel);
        patches.add(new Patch("cloud scale " + scale + " m per block, sea level " + sea, List.of(
                new Edit("shaders/settings.glsl", "  #define CLOUDS_SCALE 10.0 // [",
                        "  #define CLOUDS_SCALE " + scale + " // [" + (" 1.0 2.0 3.0 4.0 5.0 6.0 7.0 8.0 9.0 10.0 11.0 12.0 13.0 14.0 15.0 ".contains(" " + scale + " ") ? "" : scale + " ")),
                new Edit("shaders/settings.glsl", "  #define SEA_LEVEL 63.0 // [",
                        "  #define SEA_LEVEL " + sea + " // [" + (" -60.0 4.0 63.0 ".contains(" " + sea + " ") ? "" : sea + " ")))));
        return patches;
    }

    static Result patchPhoton(Path pack, float metresPerBlock, int seaLevel) throws IOException {
        String name = pack.getFileName().toString();
        String base = name.toLowerCase(Locale.ROOT).endsWith(".zip") ? name.substring(0, name.length() - 4) : name;
        Path out = pack.resolveSibling(base + SUFFIX);
        String settings = metresPerBlock + "/" + seaLevel;
        if (upToDate(out, pack) && settings.equals(markerSettings(out))) {
            return new Result(name, out.getFileName().toString(), "up to date", List.of());
        }
        Map<String, byte[]> files = read(pack);
        if (!files.containsKey("shaders/include/sky/clouds/coverage_map.glsl")
                || !files.containsKey("shaders/include/global.glsl")) {
            return null;   // not Photon (or a version too different to patch)
        }
        List<String> applied = new ArrayList<>(), skipped = new ArrayList<>();
        for (Patch patch : photonPatches(metresPerBlock, seaLevel)) {
            Map<String, String> changed = new LinkedHashMap<>();
            boolean ok = true;
            for (Edit e : patch.edits()) {
                String text = changed.containsKey(e.file()) ? changed.get(e.file()) : text(files.get(e.file()));
                if (text == null) {
                    ok = false;
                    break;
                }
                text = text.replace("\r\n", "\n");
                int at = text.indexOf(e.anchor());
                if (at < 0 || text.indexOf(e.anchor(), at + 1) >= 0) {
                    ok = false;
                    break;
                }
                changed.put(e.file(), text.substring(0, at) + e.replacement() + text.substring(at + e.anchor().length()));
            }
            if (!ok) {
                skipped.add(patch.name());
                // without the shared include nothing else can work
                if (applied.isEmpty()) {
                    return new Result(name, null, "not patched: this Photon version is not supported", skipped);
                }
                continue;
            }
            changed.forEach((f, t) -> files.put(f, t.getBytes(StandardCharsets.UTF_8)));
            applied.add(patch.name());
        }
        files.put("shaders/include/td/td_weather.glsl", resource(INCLUDE[0]));
        for (String glue : PHOTON_GLUE) {
            files.put("shaders/include/td/" + glue.substring(glue.indexOf('/') + 1), resource(glue));
        }
        files.put(MARKER, marker(settings, applied, skipped));
        writeZip(out, files);
        return new Result(name, out.getFileName().toString(), "patched", skipped);
    }

    // --- files ----------------------------------------------------------------------------------

    private static volatile String stamp;

    /**
     * What a copy's marker must say to be current: {@link #VERSION} and a fingerprint of everything
     * the mod writes into a pack (the bundled shader files and the patch's edits), so a copy made by
     * any other build of the mod is rewritten.
     */
    static String stamp() throws IOException {
        String s = stamp;
        if (s != null) return s;
        MessageDigest md;
        try {
            md = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
        List<String> paths = new ArrayList<>(List.of(INCLUDE));
        paths.addAll(List.of(PHOTON_GLUE));
        paths.add("standalone/files.txt");
        for (String f : list("standalone/files.txt")) paths.add("standalone/" + f);
        for (String path : paths) {
            md.update(path.getBytes(StandardCharsets.UTF_8));
            md.update((byte) 0);
            md.update(resource(path));
            md.update((byte) 0);
        }
        md.update(photonPatches(1f, 63).toString().getBytes(StandardCharsets.UTF_8));
        s = VERSION + "-" + HexFormat.of().formatHex(md.digest(), 0, 8);
        stamp = s;
        return s;
    }

    /** Whether {@code out} was written by this version of the mod after {@code source} last changed. */
    private static boolean upToDate(Path out, Path source) throws IOException {
        if (!Files.isRegularFile(out)) return false;
        String marker = readMarker(out);
        if (marker == null || !marker.startsWith("version " + stamp() + "\n")) return false;
        return source == null || newest(source).compareTo(Files.getLastModifiedTime(out)) <= 0;
    }

    private static String markerSettings(Path out) throws IOException {
        String marker = readMarker(out);
        if (marker == null) return null;
        for (String line : marker.split("\n")) if (line.startsWith("settings ")) return line.substring(9);
        return null;
    }

    private static String readMarker(Path zip) throws IOException {
        try (ZipInputStream in = new ZipInputStream(Files.newInputStream(zip))) {
            for (ZipEntry e; (e = in.getNextEntry()) != null; ) {
                if (e.getName().equals(MARKER)) return new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
        } catch (IOException e) {
            return null;
        }
        return null;
    }

    private static byte[] marker(String settings, List<String> applied, List<String> skipped) throws IOException {
        StringBuilder b = new StringBuilder("version " + stamp() + "\nsettings " + settings + "\n");
        b.append("Written by the Terrain Diffusion mod for use on this computer only. Do not share it:\n");
        b.append("the shader pack's licence may not allow redistributing changed copies.\n");
        for (String a : applied) b.append("applied: ").append(a).append('\n');
        for (String s : skipped) b.append("not applied (anchor not found): ").append(s).append('\n');
        return b.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static FileTime newest(Path source) throws IOException {
        if (!Files.isDirectory(source)) return Files.getLastModifiedTime(source);
        try (Stream<Path> s = Files.walk(source)) {
            return s.map(p -> {
                try {
                    return Files.getLastModifiedTime(p);
                } catch (IOException e) {
                    return FileTime.fromMillis(0);
                }
            }).max(FileTime::compareTo).orElse(FileTime.fromMillis(0));
        }
    }

    /** Every file of a pack (zip or folder), paths with '/' relative to the pack's root. */
    private static Map<String, byte[]> read(Path pack) throws IOException {
        Map<String, byte[]> files = new LinkedHashMap<>();
        if (Files.isDirectory(pack)) {
            try (Stream<Path> s = Files.walk(pack)) {
                for (Path p : (Iterable<Path>) s.filter(Files::isRegularFile)::iterator) {
                    files.put(pack.relativize(p).toString().replace('\\', '/'), Files.readAllBytes(p));
                }
            }
        } else {
            try (ZipInputStream in = new ZipInputStream(Files.newInputStream(pack))) {
                for (ZipEntry e; (e = in.getNextEntry()) != null; ) {
                    if (!e.isDirectory()) files.put(e.getName(), in.readAllBytes());
                }
            }
        }
        // a zip with everything inside one folder: use that folder as the root
        if (!files.containsKey("shaders/include/global.glsl")) {
            String prefix = null;
            for (String f : files.keySet()) {
                int at = f.indexOf("shaders/include/global.glsl");
                if (at > 0) prefix = f.substring(0, at);
            }
            if (prefix != null) {
                Map<String, byte[]> rooted = new LinkedHashMap<>();
                for (Map.Entry<String, byte[]> e : files.entrySet()) {
                    if (e.getKey().startsWith(prefix)) rooted.put(e.getKey().substring(prefix.length()), e.getValue());
                }
                return rooted;
            }
        }
        return files;
    }

    private static String text(byte[] bytes) {
        return bytes == null ? null : new String(bytes, StandardCharsets.UTF_8);
    }

    private static void writeZip(Path out, Map<String, byte[]> files) throws IOException {
        Path tmp = out.resolveSibling(out.getFileName() + ".tmp");
        try (OutputStream o = Files.newOutputStream(tmp); ZipOutputStream zip = new ZipOutputStream(o)) {
            for (Map.Entry<String, byte[]> e : files.entrySet()) {
                zip.putNextEntry(new ZipEntry(e.getKey()));
                zip.write(e.getValue());
                zip.closeEntry();
            }
        }
        Files.move(tmp, out, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    }

    private static byte[] resource(String path) throws IOException {
        try (InputStream in = ShaderPackInstaller.class.getResourceAsStream(RESOURCES + path)) {
            if (in == null) throw new IOException("missing bundled file " + path);
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            in.transferTo(b);
            return b.toByteArray();
        }
    }

    /** The lines of a bundled list file, without blanks and comments. */
    private static List<String> list(String path) throws IOException {
        List<String> out = new ArrayList<>();
        for (String line : new String(resource(path), StandardCharsets.UTF_8).split("\n")) {
            line = line.trim();
            if (!line.isEmpty() && !line.startsWith("#")) out.add(line);
        }
        return out;
    }
}
