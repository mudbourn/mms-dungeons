package info.mudbourn.mmsdungeons.mixin.features;

import info.mudbourn.mmsdungeons.ghost.Ghosts;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
public abstract class GhostPacketMixin {

    @Shadow
    public ServerPlayer player;

    @Inject(
        method = {
            "handleAttack",
            "handleBundleItemSelectedPacket",
            "handleContainerButtonClick",
            "handleContainerClick",
            "handleContainerSlotStateChanged",
            "handleInteract",
            "handlePaddleBoat",
            "handlePickItemFromBlock",
            "handlePickItemFromEntity",
            "handlePlaceRecipe",
            "handlePlayerAction",
            "handlePunch",
            "handleRenameItem",
            "handleSelectTrade",
            "handleSetBeaconPacket",
            "handleSetCarriedItem",
            "handleSetCreativeModeSlot",
            "handleUseItem",
            "handleUseItemOn"
        },
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread",
            shift = At.Shift.AFTER
        ),
        cancellable = true
    )
    private void mmsDungeons$ghostHandsOff(CallbackInfo ci) {
        if (Ghosts.isGhost(player)) {
            ci.cancel();
        }
    }

    @Inject(
        method = {"updateBookContents", "signBook", "updateSignText"},
        at = @At("HEAD"),
        cancellable = true
    )
    private void mmsDungeons$ghostWritesNothing(CallbackInfo ci) {
        if (Ghosts.isGhost(player)) {
            ci.cancel();
        }
    }
}
