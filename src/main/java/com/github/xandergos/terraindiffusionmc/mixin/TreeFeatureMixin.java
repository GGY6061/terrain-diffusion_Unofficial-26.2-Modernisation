package com.github.xandergos.terraindiffusionmc.mixin;

import com.github.xandergos.terraindiffusionmc.worldgen.TreeSite;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.TreeFeature;
import net.minecraft.world.level.levelgen.feature.configurations.TreeConfiguration;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * No trees on steep, rocky ground in Terrain Diffusion worlds, nor in river channels and on
 * their bars ({@link TreeSite}, shared with the hand-built palms and cypresses).
 */
@Mixin(TreeFeature.class)
public class TreeFeatureMixin {
    @Inject(method = "place", at = @At("HEAD"), cancellable = true)
    private void terrainDiffusionMc$notOnRock(FeaturePlaceContext<TreeConfiguration> context,
                                              CallbackInfoReturnable<Boolean> cir) {
        if (TreeSite.blocked(context.level(), context.chunkGenerator(), context.origin())) cir.setReturnValue(false);
    }
}
