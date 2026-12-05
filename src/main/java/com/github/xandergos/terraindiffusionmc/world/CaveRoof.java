package com.github.xandergos.terraindiffusionmc.world;

import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;

import java.util.Set;

/**
 * Where caves may break through to the surface.
 *
 * <p>Vanilla's cave and canyon carvers cut into the ground surface wherever they pass, which on
 * Terrain Diffusion's high, steep relief leaves holes and gashes all over hillsides, river beds
 * and sea floors. Real caves seldom open to the surface: mostly in karst, where limestone is
 * dissolved from above (sinkholes, shafts, pavements), and in young lava fields, where lava tube
 * roofs collapse into skylights. Elsewhere carvers keep a rock roof of {@link #ROOF} blocks.
 */
public final class CaveRoof {
    /** Rock kept above every cave and canyon, in blocks. */
    public static final int ROOF = 8;

    private static final Set<String> OPEN = Set.of(
            "karst_stone_forest", "limestone_pavement", "lava_tubes");

    private CaveRoof() {
    }

    /** True for a biome whose caves may open to the surface. */
    public static boolean opensToSurface(Holder<Biome> biome) {
        return biome.unwrapKey()
                .map(k -> SeaLevelShift.MOD_ID.equals(k.identifier().getNamespace())
                        && OPEN.contains(k.identifier().getPath()))
                .orElse(false);
    }
}
