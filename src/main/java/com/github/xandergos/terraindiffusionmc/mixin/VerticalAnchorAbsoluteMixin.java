package com.github.xandergos.terraindiffusionmc.mixin;

import com.github.xandergos.terraindiffusionmc.world.SeaLevelShift;
import net.minecraft.world.level.levelgen.VerticalAnchor;
import net.minecraft.world.level.levelgen.WorldGenerationContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Moves absolute height anchors with a lowered sea level (scales 7 and 8), so ores, caves,
 * deepslate and deep structures keep their usual depth below sea level.
 */
@Mixin(VerticalAnchor.Absolute.class)
public class VerticalAnchorAbsoluteMixin {
    @Inject(method = "resolveY", at = @At("RETURN"), cancellable = true)
    private void terrainDiffusionMc$shift(WorldGenerationContext context, CallbackInfoReturnable<Integer> cir) {
        int shift = ((SeaLevelShift.Carrier) context).terrainDiffusionMc$anchorShift();
        if (shift != 0) {
            cir.setReturnValue(cir.getReturnValueI() + shift);
        }
    }
}
