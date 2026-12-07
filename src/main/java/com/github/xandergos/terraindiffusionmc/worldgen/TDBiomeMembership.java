package com.github.xandergos.terraindiffusionmc.worldgen;

import com.github.xandergos.terraindiffusionmc.TerrainDiffusionMc;
import net.fabricmc.fabric.api.event.registry.DynamicRegistrySetupCallback;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.biome.Biome;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Remembers which {@link Biome} instances belong to this mod, on the server
 * (loaded from the data pack) and on the client (received from the server),
 * so biome mixins can single them out without a registry lookup.
 * {@code Biome} does not override equals/hashCode, so membership is by identity.
 */
public final class TDBiomeMembership {
    private static final Set<Biome> BIOMES = ConcurrentHashMap.newKeySet();
    /** The mod's sea-ice biomes: those with vanilla's {@code frozen} temperature modifier (frozen-sea patches). */
    private static final Set<Biome> SEA_ICE = ConcurrentHashMap.newKeySet();
    private static final Set<String> SEA_ICE_IDS = Set.of("ice_shelf", "ridged_multiyear_ice", "melt_pond_ice_shelf",
            "pack_ice", "polar_sea");

    public static boolean contains(Biome biome) {
        return BIOMES.contains(biome);
    }

    /** Whether a biome is one of the mod's sea-ice biomes (the {@code frozen} modifier; no public getter for it). */
    public static boolean isSeaIce(Biome biome) {
        return SEA_ICE.contains(biome);
    }

    public static void register() {
        DynamicRegistrySetupCallback.EVENT.register(view ->
                view.registerEntryAdded(Registries.BIOME, (rawId, id, biome) -> {
                    if (TerrainDiffusionMc.MOD_ID.equals(id.getNamespace())) {
                        BIOMES.add(biome);
                        if (SEA_ICE_IDS.contains(id.getPath())) SEA_ICE.add(biome);
                    }
                }));
    }

    private TDBiomeMembership() {}
}
