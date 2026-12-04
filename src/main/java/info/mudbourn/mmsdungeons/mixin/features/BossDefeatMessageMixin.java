package info.mudbourn.mmsdungeons.mixin.features;

import info.mudbourn.mmsdungeons.mobs.BossDefeats;
import net.minecraft.network.chat.Component;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Drops a boss defeat broadcast sent for a boss that did not fall to a player.
@Mixin(PlayerList.class)
public abstract class BossDefeatMessageMixin {

    @Inject(method = "broadcastSystemMessage(Lnet/minecraft/network/chat/Component;Z)V", at = @At("HEAD"), cancellable = true)
    private void mmsDungeons$dropUnearned(Component message, boolean overlay, CallbackInfo ci) {
        if (BossDefeats.silenced(message)) {
            ci.cancel();
        }
    }
}
