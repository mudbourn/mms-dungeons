package info.mudbourn.mmsdungeons.mixin.dungeon;

import com.github.alexmodguy.alexscaves.server.level.structure.AbstractCaveGenerationStructure;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import info.mudbourn.mmsdungeons.dungeon.Caverns;
import net.minecraft.world.level.levelgen.structure.Structure;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

// Centers each cavern in the middle of its own region in the dungeon.
@Mixin(AbstractCaveGenerationStructure.class)
public abstract class CavernCenterMixin {

    @ModifyExpressionValue(
        method = {
            "atYCaveBiomePoint",
            "generatePieces"
        },
        at = @At(
            value = "INVOKE",
            target = "Lcom/github/alexmodguy/alexscaves/server/level/structure/AbstractCaveGenerationStructure;getGenerateYHeight(Lnet/minecraft/world/level/levelgen/WorldgenRandom;II)I"
        )
    )
    private int mmsDungeons$center(
        int y,
        @Local(argsOnly = true) Structure.GenerationContext context
    ) {
        return Caverns.center(
            (AbstractCaveGenerationStructure) (Object) this,
            context.biomeSource(),
            y
        );
    }
}
