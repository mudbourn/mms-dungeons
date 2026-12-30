package info.mudbourn.mmsdungeons.mixin.dungeon;

import com.github.alexmodguy.alexscaves.server.level.structure.DonutArchStructure;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import info.mudbourn.mmsdungeons.dungeon.Caverns;
import info.mudbourn.mmsdungeons.dungeon.DungeonDimension;
import net.minecraft.world.level.levelgen.structure.Structure;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

// Moves the arches down with the candy cavern floor.
@Mixin(DonutArchStructure.class)
public abstract class DonutArchHeightMixin {

    @ModifyExpressionValue(
        method = {
            "atYCaveBiomePoint",
            "generatePieces"
        },
        at = @At(
            value = "CONSTANT",
            args = "intValue=-30"
        )
    )
    private int mmsDungeons$move(
        int y,
        @Local(argsOnly = true) Structure.GenerationContext context
    ) {
        return DungeonDimension.isDungeon(context.biomeSource()) ? y - Caverns.CANDY_DROP : y;
    }
}
