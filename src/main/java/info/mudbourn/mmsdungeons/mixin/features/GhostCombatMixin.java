package info.mudbourn.mmsdungeons.mixin.features;

import com.llamalad7.mixinextras.sugar.Local;
import info.mudbourn.mmsdungeons.ghost.Ghosts;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "net.bettercombat.network.ServerNetwork")
public abstract class GhostCombatMixin {

    @Inject(
        method = {
            "handleAttackAnimation",
            "handleAttackRequest",
            "handleBlockHit"
        },
        at = @At("HEAD"),
        cancellable = true
    )
    private static void mmsDungeons$noSwings(
        CallbackInfo ci,
        @Local(argsOnly = true) ServerPlayer player
    ) {
        if (Ghosts.isGhost(player)) {
            ci.cancel();
        }
    }
}
