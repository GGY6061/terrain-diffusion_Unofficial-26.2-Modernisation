package com.github.xandergos.terraindiffusionmc;

import com.github.xandergos.terraindiffusionmc.explorer.ExplorerServer;
import com.github.xandergos.terraindiffusionmc.pipeline.LocalTerrainProvider;
import com.github.xandergos.terraindiffusionmc.pipeline.ModelAssetManager;
import com.github.xandergos.terraindiffusionmc.pipeline.PipelineModels;
import com.github.xandergos.terraindiffusionmc.world.TerrainDiffusionBiomeSource;
import com.github.xandergos.terraindiffusionmc.world.TerrainDiffusionDensityFunction;
import com.github.xandergos.terraindiffusionmc.world.WorldScaleManager;
import com.github.xandergos.terraindiffusionmc.worldgen.ChannelsFeature;
import com.github.xandergos.terraindiffusionmc.worldgen.DunesFeature;
import com.github.xandergos.terraindiffusionmc.worldgen.IceShelfFeature;
import com.github.xandergos.terraindiffusionmc.worldgen.RiverbedFeature;
import com.github.xandergos.terraindiffusionmc.worldgen.SurfacePoolsFeature;
import com.github.xandergos.terraindiffusionmc.worldgen.TDBiomeMembership;
import com.mojang.brigadier.context.CommandContext;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLevelEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import com.github.xandergos.terraindiffusionmc.weather.WeatherGridPayload;
import com.github.xandergos.terraindiffusionmc.weather.WeatherGridRequest;
import com.github.xandergos.terraindiffusionmc.weather.WeatherGridService;
import com.github.xandergos.terraindiffusionmc.weather.WeatherPayload;
import com.github.xandergos.terraindiffusionmc.weather.WeatherService;
import com.github.xandergos.terraindiffusionmc.weather.WeatherSounds;
import com.github.xandergos.terraindiffusionmc.world.RiverWater;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;

import static net.minecraft.commands.Commands.literal;

public class TerrainDiffusionMc implements ModInitializer {
    public static final String MOD_ID = "terrain-diffusion-mc";
    private static final Logger LOG = LoggerFactory.getLogger(TerrainDiffusionMc.class);

    @Override
    public void onInitialize() {
        LOG.info("Initializing terrain-diffusion-mc");
        Registry.register(BuiltInRegistries.BIOME_SOURCE, Identifier.fromNamespaceAndPath(MOD_ID, "terrain_diffusion"), TerrainDiffusionBiomeSource.CODEC);
        Registry.register(BuiltInRegistries.DENSITY_FUNCTION_TYPE, Identifier.fromNamespaceAndPath(MOD_ID, "terrain_diffusion"), TerrainDiffusionDensityFunction.CODEC);
        Registry.register(BuiltInRegistries.MATERIAL_RULE, Identifier.fromNamespaceAndPath(MOD_ID, "slope"),
                com.github.xandergos.terraindiffusionmc.worldgen.TDSurfaceRules.SlopeRuleSource.CODEC);
        Registry.register(BuiltInRegistries.MATERIAL_RULE, Identifier.fromNamespaceAndPath(MOD_ID, "strata"),
                com.github.xandergos.terraindiffusionmc.worldgen.TDSurfaceRules.StrataRuleSource.CODEC);
        registerFeature("surface_pools", new SurfacePoolsFeature());
        registerFeature("dunes", new DunesFeature());
        registerFeature("channels", new ChannelsFeature());
        registerFeature("ice_shelf", new IceShelfFeature());
        registerFeature("riverbed", new RiverbedFeature());
        registerFeature("ground_decor", new com.github.xandergos.terraindiffusionmc.worldgen.GroundDecorFeature());
        registerFeature("palm", new com.github.xandergos.terraindiffusionmc.worldgen.PalmFeature());
        registerFeature("cypress", new com.github.xandergos.terraindiffusionmc.worldgen.CypressFeature());
        com.github.xandergos.terraindiffusionmc.worldgen.decor.DecorBlocks.register();
        // river beds and banks in every biome of the mod (the feature does nothing without rivers)
        BiomeModifications.addFeature(ctx -> MOD_ID.equals(ctx.getBiomeKey().identifier().getNamespace()),
                GenerationStep.Decoration.LOCAL_MODIFICATIONS,
                ResourceKey.create(Registries.PLACED_FEATURE, Identifier.fromNamespaceAndPath(MOD_ID, "riverbed")));
        TDBiomeMembership.register();

        ModelAssetManager.ensureAssetsReady();
        PipelineModels.load();

        ServerLifecycleEvents.SERVER_STARTING.register(server -> {
            LocalTerrainProvider.clearCache();
            ExplorerServer.setGameServer(server);
            WorldScaleManager.prepareForServer(server);
        });

        PayloadTypeRegistry.clientboundPlay().register(WeatherPayload.TYPE, WeatherPayload.CODEC);
        // the weather grid around a player, for shader packs (only to clients that ask)
        PayloadTypeRegistry.clientboundPlay().register(WeatherGridPayload.TYPE, WeatherGridPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(WeatherGridRequest.TYPE, WeatherGridRequest.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(WeatherGridRequest.TYPE,
                (payload, context) -> WeatherGridService.request(context.player(), payload.radiusBlocks()));
        // the world's calendar (start month, /td-date) to each player as they join
        PayloadTypeRegistry.clientboundPlay().register(com.github.xandergos.terraindiffusionmc.weather.CalendarPayload.TYPE,
                com.github.xandergos.terraindiffusionmc.weather.CalendarPayload.CODEC);
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
                com.github.xandergos.terraindiffusionmc.world.WorldCalendar.sendTo(handler.getPlayer()));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> WeatherGridService.forget(handler.getPlayer().getUUID()));
        WeatherSounds.register();

        ServerLevelEvents.LOAD.register((server, world) -> {
            if (world.dimension() == Level.OVERWORLD) {
                WorldScaleManager.initializeForWorld(world);
                LocalTerrainProvider.init(world.getSeed());
                WeatherService.setServer(server);
                if (RiverWater.isActive()) WeatherService.start(world.getSeed());
                else WeatherService.stop();
            }
        });
        ServerTickEvents.END_SERVER_TICK.register(WeatherService::tick);
        ServerTickEvents.END_SERVER_TICK.register(WeatherGridService::tick);

        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            ExplorerServer.stop();
            ExplorerServer.setGameServer(null);
        });

        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            WorldScaleManager.resetAfterServer();
            WeatherService.stop();
            WeatherService.setServer(null);
            WeatherGridService.clear();
        });

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
        {
                dispatcher.register(literal("td-explore").executes(TerrainDiffusionMc::executeExplore));
                dispatcher.register(literal("td-weather").executes(TerrainDiffusionMc::executeWeather));
                com.github.xandergos.terraindiffusionmc.world.WorldCalendar.registerCommands(dispatcher);
        });
        com.github.xandergos.terraindiffusionmc.weather.WeatherBootstrap.init();
    }

    private static void registerFeature(String name, Feature<?> feature) {
        Registry.register(BuiltInRegistries.FEATURE, Identifier.fromNamespaceAndPath(MOD_ID, name), feature);
    }

    /** Reports the regional weather where the command is run. */
    private static int executeWeather(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack src = ctx.getSource();
        if (!WeatherService.governs(src.getLevel())) {
            src.sendFailure(Component.literal("Regional weather is not running here (Terrain Diffusion overworld only; "
                    + "see weather.regional in the config)."));
            return 0;
        }
        double eyeY = src.getEntity() != null ? src.getEntity().getEyeY() : src.getPosition().y;
        var l = WeatherService.local(src.getLevel(), src.getPosition().x, eyeY, src.getPosition().z);
        var s = l.weather();
        double mpb = WeatherService.metresPerBlock();
        float season = WeatherService.seasonOffset(src.getPosition().x * mpb, src.getPosition().z * mpb);
        String date = com.github.xandergos.terraindiffusionmc.weather.Season.format(
                com.github.xandergos.terraindiffusionmc.weather.Season.dayIndex(src.getLevel().getOverworldClockTime()));
        String msg = String.format("%s: %.1f °C (%+.1f against the annual mean, of which season %+.1f), humidity %d%%, "
                        + "rain %d%%, thunder %d%%, cloud %d%%; "
                        + "wind here %.1f m/s from the %s, gustiness %.2f%s; regional wind %.1f m/s from the %s",
                date, l.temperature(), s.tempAnomaly(), season, Math.round(l.humidity() * 100), Math.round(s.rain() * 100),
                Math.round(s.thunder() * 100), Math.round(s.cloud() * 100),
                Math.hypot(l.wind().u(), l.wind().v()), compassFrom(l.wind().u(), l.wind().v()), l.wind().gustiness(),
                l.wind().enclosed() ? " (enclosed)" : l.wind().roofed() ? " (under cover)" : "",
                Math.hypot(s.windU(), s.windV()), compassFrom(s.windU(), s.windV()));
        src.sendSuccess(() -> Component.literal(msg), false);
        return 1;
    }

    /** Compass direction a wind (x east, z south) blows from. */
    private static String compassFrom(double u, double v) {
        String[] names = {"east", "south-east", "south", "south-west", "west", "north-west", "north", "north-east"};
        double from = Math.atan2(-v, -u);
        return names[Math.floorMod((int) Math.round(from / (Math.PI / 4)), 8)];
    }

    private static int executeExplore(CommandContext<CommandSourceStack> ctx) {
        try {
            int port = ExplorerServer.startIfNotRunning();
            String url = "http://localhost:" + port;
            MutableComponent link = Component.literal(url)
                    .withStyle(s -> s.withClickEvent(new ClickEvent.OpenUrl(URI.create(url)))
                                  .withUnderlined(true));
            ctx.getSource().sendSuccess(
                    () -> Component.literal("Terrain Explorer: ").append(link),
                    false);
        } catch (Exception e) {
            LOG.error("Failed to start terrain explorer", e);
            ctx.getSource().sendFailure(Component.literal("Failed to start terrain explorer: " + e.getMessage()));
        }
        return 1;
    }
}
