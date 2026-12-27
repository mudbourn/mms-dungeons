package info.mudbourn.mmsdungeons.mixin.features;

import com.llamalad7.mixinextras.sugar.Local;
import info.mudbourn.mmsdungeons.ghost.Ghosts;
import net.minecraft.server.level.ServerPlayer;
import net.spell_engine.network.ServerNetwork;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerNetwork.class)
public abstract class GhostSpellMixin {

    @Inject(
        method = {
            "handleAttackFxBroadcast",
            "handleAttackPerform",
            "handleCastInput",
            "handleCastRequest",
            "handleTargetStream"
        },
        at = @At("HEAD"),
        cancellable = true
    )
    private static void mmsDungeons$noSpells(
        CallbackInfo ci,
        @Local(argsOnly = true) ServerPlayer player
    ) {
        if (Ghosts.isGhost(player)) {
            ci.cancel();
        }
    }
}
