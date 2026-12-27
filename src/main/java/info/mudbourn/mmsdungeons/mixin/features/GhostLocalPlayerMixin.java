package info.mudbourn.mmsdungeons.mixin.features;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import info.mudbourn.mmsdungeons.ghost.Ghosts;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LocalPlayer.class)
public abstract class GhostLocalPlayerMixin {

    @ModifyExpressionValue(
        method = "aiStep",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;isSpectator()Z"
        )
    )
    private boolean mmsDungeons$ghostKeepsFlying(boolean spectator) {
        return spectator || Ghosts.isGhost((LocalPlayer) (Object) this);
    }
}
