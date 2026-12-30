package info.mudbourn.mmsdungeons.mixin.dungeon;

import com.github.alexmodguy.alexscaves.server.level.structure.piece.CakeCaveStructurePiece;
import com.github.alexmodguy.alexscaves.server.level.structure.piece.DinoBowlStructurePiece;
import com.github.alexmodguy.alexscaves.server.level.structure.piece.ForlornCanyonStructurePiece;
import info.mudbourn.mmsdungeons.dungeon.Caverns;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Stops the forlorn canyon at the rock around its region.
@Mixin(ForlornCanyonStructurePiece.class)
public abstract class ForlornCanyonEdgeMixin {

    @Inject(
        method = "inCircle",
        at = @At("HEAD"),
        cancellable = true
    )
    private void mmsDungeons$stopAtRock(
        BlockPos.MutableBlockPos pos,
        CallbackInfoReturnable<Boolean> info
    ) {
        if (Caverns.blocks(pos)) {
            info.setReturnValue(false);
        }
    }
}
