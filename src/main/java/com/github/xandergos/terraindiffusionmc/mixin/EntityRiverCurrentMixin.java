package com.github.xandergos.terraindiffusionmc.mixin;

import com.github.xandergos.terraindiffusionmc.world.RiverWater;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Rivers carry what floats or swims in them downstream (see {@link RiverWater}). */
@Mixin(Entity.class)
public abstract class EntityRiverCurrentMixin {
    @Inject(method = "updateFluidInteraction", at = @At("RETURN"))
    private void terrainDiffusionMc$riverCurrent(CallbackInfoReturnable<Boolean> cir) {
        Entity self = (Entity) (Object) this;
        if (self.isPushedByFluid() && self.isInWater()) RiverWater.applyCurrent(self);
    }
}
