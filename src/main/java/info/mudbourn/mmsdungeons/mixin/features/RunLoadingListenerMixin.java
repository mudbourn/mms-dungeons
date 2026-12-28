package info.mudbourn.mmsdungeons.mixin.features;

import info.mudbourn.mmsdungeons.expedition.RunLoading;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerGamePacketListenerImpl.class)
public abstract class RunLoadingListenerMixin {

    @Shadow
    public ServerPlayer player;

    @Inject(method = "hasClientLoaded", at = @At("HEAD"), cancellable = true)
    private void mmsDungeons$stillLoading(CallbackInfoReturnable<Boolean> cir) {
        if (RunLoading.waiting(player)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "handleAcceptPlayerLoad", at = @At("TAIL"))
    private void mmsDungeons$loaded(
        ServerboundPlayerLoadedPacket packet,
        CallbackInfo ci
    ) {
        RunLoading.loaded(player);
    }
}
