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

    public static boolean contains(Biome biome) {
        return BIOMES.contains(biome);
    }

    public static void register() {
        DynamicRegistrySetupCallback.EVENT.register(view ->
                view.registerEntryAdded(Registries.BIOME, (rawId, id, biome) -> {
                    if (TerrainDiffusionMc.MOD_ID.equals(id.getNamespace())) BIOMES.add(biome);
                }));
    }

    private TDBiomeMembership() {}
}
