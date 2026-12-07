package info.mudbourn.mmsdungeons.mixin.features;

import info.mudbourn.mmsdungeons.dungeon.DungeonDimension;
import net.minecraft.core.BlockPos;
import net.minecraft.world.attribute.BedRule;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractBedBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractBedBlock.class)
public abstract class DeepBedMixin {

    @Inject(method = "getBedRule", at = @At("HEAD"), cancellable = true)
    private void mmsDungeons$explodeBelowSanctuary(Level level, BlockPos pos, CallbackInfoReturnable<BedRule> cir) {
        if (DungeonDimension.isDungeon(level) && pos.getY() < DungeonDimension.SANCTUARY_BOTTOM) {
            cir.setReturnValue(BedRule.DESTROY_ON_USE);
        }
    }
}
