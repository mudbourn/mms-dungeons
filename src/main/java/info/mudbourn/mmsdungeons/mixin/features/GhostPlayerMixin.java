package info.mudbourn.mmsdungeons.mixin.features;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import info.mudbourn.mmsdungeons.ghost.Ghosts;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
public abstract class GhostPlayerMixin {

    @ModifyExpressionValue(
        method = {"tick", "updatePlayerPose"},
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;isSpectator()Z"
        )
    )
    private boolean mmsDungeons$passThrough(boolean spectator) {
        return spectator || Ghosts.isGhost((Player) (Object) this);
    }

    @Inject(method = "isPickable", at = @At("HEAD"), cancellable = true)
    private void mmsDungeons$unaimed(CallbackInfoReturnable<Boolean> cir) {
        if (Ghosts.isGhost((Player) (Object) this)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "touch", at = @At("HEAD"), cancellable = true)
    private void mmsDungeons$touchNothing(
        Entity entity,
        CallbackInfo ci
    ) {
        if (Ghosts.isGhost((Player) (Object) this)) {
            ci.cancel();
        }
    }
}
