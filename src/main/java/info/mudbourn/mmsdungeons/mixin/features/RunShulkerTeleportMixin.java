package info.mudbourn.mmsdungeons.mixin.features;

import info.mudbourn.mmsdungeons.expedition.RunSpawns;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.monster.Shulker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Shulker.class)
public abstract class RunShulkerTeleportMixin {

    @Inject(
        method = "findAttachableSurface",
        at = @At("HEAD"),
        cancellable = true
    )
    private void mmsDungeons$stayInRoom(
        BlockPos pos,
        CallbackInfoReturnable<Direction> result
    ) {
        if (!RunSpawns.mayAttach(
            (Shulker) (Object) this,
            pos
        )) {
            result.setReturnValue(null);
        }
    }
}
