package info.mudbourn.mmsdungeons.mixin.dungeon;

import com.github.alexmodguy.alexscaves.server.level.structure.ForlornBridgeStructure;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import info.mudbourn.mmsdungeons.dungeon.Caverns;
import info.mudbourn.mmsdungeons.dungeon.DungeonDimension;
import net.minecraft.world.level.levelgen.structure.Structure;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

// Moves the bridges down with the canyon they cross.
@Mixin(ForlornBridgeStructure.class)
public abstract class ForlornBridgeHeightMixin {

    @ModifyExpressionValue(
        method = {
            "atYCaveBiomePoint",
            "generatePieces"
        },
        at = @At(
            value = "CONSTANT",
            args = "intValue=-10"
        )
    )
    private int mmsDungeons$move(
        int y,
        @Local(argsOnly = true) Structure.GenerationContext context
    ) {
        return DungeonDimension.isDungeon(context.biomeSource()) ? y - Caverns.FORLORN_DROP : y;
    }
}
