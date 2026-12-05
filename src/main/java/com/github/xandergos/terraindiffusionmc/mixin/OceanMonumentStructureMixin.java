package com.github.xandergos.terraindiffusionmc.mixin;

import com.github.xandergos.terraindiffusionmc.world.SeaLevelShift;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;
import net.minecraft.world.level.levelgen.structure.structures.OceanMonumentStructure;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Ocean monuments are built at the fixed height Y 39..61, just below a sea level of 63. With
 * a lowered sea level (scales 7 and 8) they are moved down by the same shift, and kept there
 * when the structure is rebuilt after loading.
 */
@Mixin(OceanMonumentStructure.class)
public class OceanMonumentStructureMixin {
    @Inject(method = "generatePieces", at = @At("TAIL"))
    private static void terrainDiffusionMc$lowerMonument(StructurePiecesBuilder builder,
                                                         Structure.GenerationContext context, CallbackInfo ci) {
        int shift = SeaLevelShift.forGenerator(context.chunkGenerator());
        if (shift != 0) {
            builder.offsetPiecesVertically(shift);
        }
    }

    @Inject(method = "regeneratePiecesAfterLoad", at = @At("RETURN"))
    private static void terrainDiffusionMc$keepLoweredMonument(ChunkPos pos, long seed, PiecesContainer original,
                                                               CallbackInfoReturnable<PiecesContainer> cir) {
        PiecesContainer rebuilt = cir.getReturnValue();
        if (original.isEmpty() || rebuilt == null || rebuilt == original || rebuilt.isEmpty()) {
            return;
        }
        int dy = original.pieces().get(0).getBoundingBox().minY() - rebuilt.pieces().get(0).getBoundingBox().minY();
        if (dy != 0) {
            for (StructurePiece piece : rebuilt.pieces()) {
                piece.move(0, dy, 0);
            }
        }
    }
}
