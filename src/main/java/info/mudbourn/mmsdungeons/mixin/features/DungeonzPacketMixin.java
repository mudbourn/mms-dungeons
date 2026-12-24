package info.mudbourn.mmsdungeons.mixin.features;

import net.dungeonz.network.DungeonServerPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DungeonServerPacket.class)
public abstract class DungeonzPacketMixin {

    @Inject(
        method = {
            "handleDifficulty",
            "handleTeleport",
            "handleGroup",
            "handleType",
            "handleCompass"
        },
        at = @At("HEAD"),
        cancellable = true
    )
    private static void mms$ignorePacket(CallbackInfo ci) {
        ci.cancel();
    }
}
