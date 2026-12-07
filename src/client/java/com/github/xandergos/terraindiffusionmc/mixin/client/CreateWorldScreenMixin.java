package com.github.xandergos.terraindiffusionmc.mixin.client;

import com.github.xandergos.terraindiffusionmc.world.AzonalBiomeToggles;
import com.github.xandergos.terraindiffusionmc.world.ContinentSize;
import com.github.xandergos.terraindiffusionmc.world.WorldCalendar;
import com.github.xandergos.terraindiffusionmc.world.WorldRivers;
import com.github.xandergos.terraindiffusionmc.world.WorldScaleSelectionState;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A new world-creation screen starts from the defaults: the Terrain Diffusion choices of an
 * earlier, cancelled creation (scale, rivers, biome switches, continent size, start month) are forgotten,
 * so they cannot slip silently into the next world.
 */
@Mixin(CreateWorldScreen.class)
public abstract class CreateWorldScreenMixin {
    @Inject(method = "<init>", at = @At("TAIL"))
    private void terrainDiffusionMc$clearPendingChoices(CallbackInfo ci) {
        WorldScaleSelectionState.consumePendingScale();
        AzonalBiomeToggles.consumePending();
        WorldRivers.consumePending();
        ContinentSize.clearPending();
        WorldCalendar.clearPending();
    }
}
