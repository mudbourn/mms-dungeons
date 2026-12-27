package info.mudbourn.mmsdungeons.mixin.features;

import info.mudbourn.mmsdungeons.ghost.GhostPayloads;
import info.mudbourn.mmsdungeons.ghost.Ghosts;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.impl.networking.server.ServerPlayNetworkAddon;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayNetworkAddon.class)
public abstract class GhostPayloadMixin {

    @Shadow
    @Final
    private ServerGamePacketListenerImpl listener;

    @Inject(
        method = "receive(Lnet/fabricmc/fabric/api/networking/v1/ServerPlayNetworking$PlayPayloadHandler;Lnet/minecraft/network/protocol/common/custom/CustomPacketPayload;)V",
        at = @At("HEAD"),
        cancellable = true
    )
    private void mmsDungeons$ghostActsNowhere(
        ServerPlayNetworking.PlayPayloadHandler<?> handler,
        CustomPacketPayload payload,
        CallbackInfo ci
    ) {
        if (GhostPayloads.refused(payload.type().id()) && Ghosts.isGhost(listener.player)) {
            ci.cancel();
        }
    }
}
