package info.mudbourn.mmsdungeons.mixin.dungeon;

import com.github.alexmodguy.alexscaves.server.level.structure.piece.CakeCaveStructurePiece;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import info.mudbourn.mmsdungeons.dungeon.Caverns;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

// Lowers the candy cavern floor, and the towns and towers built on it, to the bottom of its region.
@Mixin(CakeCaveStructurePiece.class)
public abstract class CandyFloorMixin {

    @ModifyReturnValue(
        method = "calculatePlateauHeight",
        at = @At("RETURN")
    )
    private static double mmsDungeons$lowerFloor(double height) {
        return Caverns.placing() ? height - Caverns.CANDY_DROP : height;
    }
}
