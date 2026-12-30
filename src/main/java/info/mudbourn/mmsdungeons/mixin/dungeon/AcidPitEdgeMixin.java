package info.mudbourn.mmsdungeons.mixin.dungeon;

import com.github.alexmodguy.alexscaves.server.level.structure.piece.AcidPitStructurePiece;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import info.mudbourn.mmsdungeons.dungeon.Caverns;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

// Stops acid pits at the rock around their region and raises the acid with them.
@Mixin(AcidPitStructurePiece.class)
public abstract class AcidPitEdgeMixin {

    @WrapOperation(
        method = "postProcess",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/core/BlockPos$MutableBlockPos;distToLowCornerSqr(DDD)D"
        )
    )
    private double mmsDungeons$stopAtRock(
        BlockPos.MutableBlockPos pos,
        double x,
        double y,
        double z,
        Operation<Double> original
    ) {
        return Caverns.blocks(pos) ? Double.MAX_VALUE : original.call(
            pos,
            x,
            y,
            z
        );
    }

    @ModifyExpressionValue(
        method = "postProcess",
        at = @At(
            value = "CONSTANT",
            args = "intValue=-10"
        )
    )
    private int mmsDungeons$raiseAcid(int y) {
        return Caverns.placing() ? y + Caverns.ACID_RISE : y;
    }
}
