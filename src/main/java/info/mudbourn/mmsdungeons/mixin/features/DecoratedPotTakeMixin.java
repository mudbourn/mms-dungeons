package info.mudbourn.mmsdungeons.mixin.features;

import info.mudbourn.mmsdungeons.dungeon.PotTaking;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DecoratedPotBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(DecoratedPotBlock.class)
public abstract class DecoratedPotTakeMixin {

    @Inject(
        method = "useWithoutItem",
        at = @At("HEAD"),
        cancellable = true
    )
    private void mmsDungeons$take(
        BlockState state,
        Level level,
        BlockPos pos,
        Player player,
        BlockHitResult hit,
        CallbackInfoReturnable<InteractionResult> cir
    ) {
        if (PotTaking.take(
            level,
            pos,
            player
        )) {
            cir.setReturnValue(InteractionResult.SUCCESS);
        }
    }
}
