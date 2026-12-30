package info.mudbourn.mmsdungeons.mixin.dungeon;

import com.github.alexmodguy.alexscaves.server.level.structure.piece.CakeCaveStructurePiece;
import com.github.alexmodguy.alexscaves.server.level.structure.piece.DinoBowlStructurePiece;
import com.github.alexmodguy.alexscaves.server.level.structure.piece.FerrocaveStructurePiece;
import info.mudbourn.mmsdungeons.dungeon.Caverns;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Stops caverns at the rock around their region.
@Mixin({
    CakeCaveStructurePiece.class,
    DinoBowlStructurePiece.class,
    FerrocaveStructurePiece.class
})
public abstract class CavernEdgeMixin {

    @Inject(
        method = "inCircle",
        at = @At("HEAD"),
        cancellable = true
    )
    private void mmsDungeons$stopAtRock(
        BlockPos pos,
        CallbackInfoReturnable<Boolean> info
    ) {
        if (Caverns.blocks(pos)) {
            info.setReturnValue(false);
        }
    }
}
