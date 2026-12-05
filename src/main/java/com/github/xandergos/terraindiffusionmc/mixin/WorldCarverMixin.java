package com.github.xandergos.terraindiffusionmc.mixin;

import com.github.xandergos.terraindiffusionmc.world.CaveRoof;
import com.github.xandergos.terraindiffusionmc.world.SeaLevelShift;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.CarvingMask;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.carver.CarverConfiguration;
import net.minecraft.world.level.levelgen.carver.CarvingContext;
import net.minecraft.world.level.levelgen.carver.WorldCarver;
import org.apache.commons.lang3.mutable.MutableBoolean;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.Function;

/**
 * Caves and canyons stay underground in Terrain Diffusion worlds: no carver removes a block
 * within {@link CaveRoof#ROOF} blocks of the ground surface or the sea, lake and river floor,
 * except where the land really is riddled with openings (karst, lava tubes). See {@link CaveRoof}.
 */
@Mixin(WorldCarver.class)
public class WorldCarverMixin {
    @Inject(method = "carveBlock", at = @At("HEAD"), cancellable = true)
    private void terrainDiffusionMc$keepRoof(CarvingContext context, CarverConfiguration config, ChunkAccess chunk,
                                             Function<BlockPos, Holder<Biome>> biomeGetter, CarvingMask mask,
                                             BlockPos.MutableBlockPos pos, BlockPos.MutableBlockPos checkPos,
                                             Aquifer aquifer, MutableBoolean reachedSurface,
                                             CallbackInfoReturnable<Boolean> cir) {
        if (!((SeaLevelShift.Carrier) context).terrainDiffusionMc$isTerrainDiffusion()) return;
        int floor = chunk.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, pos.getX(), pos.getZ());
        if (pos.getY() < floor - CaveRoof.ROOF) return;
        if (CaveRoof.opensToSurface(biomeGetter.apply(pos))) return;
        cir.setReturnValue(false);
    }
}
