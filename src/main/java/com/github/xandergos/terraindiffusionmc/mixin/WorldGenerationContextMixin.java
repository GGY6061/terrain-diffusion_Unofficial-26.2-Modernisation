package com.github.xandergos.terraindiffusionmc.mixin;

import com.github.xandergos.terraindiffusionmc.world.SeaLevelShift;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.WorldGenerationContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Records the sea-level shift of the generator on every generation context (placement,
 * carving, surface rules, structure starts), see {@link SeaLevelShift}.
 */
@Mixin(WorldGenerationContext.class)
public class WorldGenerationContextMixin implements SeaLevelShift.Carrier {
    @Unique
    private int terrainDiffusionMc$shift;
    @Unique
    private boolean terrainDiffusionMc$ours;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void terrainDiffusionMc$captureShift(ChunkGenerator generator, LevelHeightAccessor level, CallbackInfo ci) {
        this.terrainDiffusionMc$shift = SeaLevelShift.forGenerator(generator);
        this.terrainDiffusionMc$ours = SeaLevelShift.isOurs(generator);
    }

    @Override
    public int terrainDiffusionMc$anchorShift() {
        return terrainDiffusionMc$shift;
    }

    @Override
    public boolean terrainDiffusionMc$isTerrainDiffusion() {
        return terrainDiffusionMc$ours;
    }
}
