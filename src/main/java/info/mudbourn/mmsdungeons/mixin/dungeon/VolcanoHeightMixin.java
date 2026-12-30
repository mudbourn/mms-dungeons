package info.mudbourn.mmsdungeons.mixin.dungeon;

import com.github.alexmodguy.alexscaves.server.level.structure.VolcanoStructure;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import info.mudbourn.mmsdungeons.dungeon.Caverns;
import info.mudbourn.mmsdungeons.dungeon.DungeonDimension;
import net.minecraft.world.level.levelgen.structure.Structure;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

// Raises the volcanoes with the cavern floor they stand on.
@Mixin(VolcanoStructure.class)
public abstract class VolcanoHeightMixin {

    @ModifyExpressionValue(
        method = {
            "findGenerationPoint",
            "generatePieces"
        },
        at = @At(
            value = "CONSTANT",
            args = "intValue=-34"
        )
    )
    private int mmsDungeons$move(
        int y,
        @Local(argsOnly = true) Structure.GenerationContext context
    ) {
        return DungeonDimension.isDungeon(context.biomeSource()) ? y + Caverns.VOLCANO_RISE : y;
    }
}
