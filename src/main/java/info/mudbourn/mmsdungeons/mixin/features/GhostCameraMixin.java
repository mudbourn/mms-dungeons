package info.mudbourn.mmsdungeons.mixin.features;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import info.mudbourn.mmsdungeons.ghost.Ghosts;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Camera.class)
public abstract class GhostCameraMixin {

    @ModifyExpressionValue(
        method = "extractRenderState",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;isSpectator()Z"
        )
    )
    private boolean mmsDungeons$ghostSeesFromWalls(boolean spectator) {
        return spectator || Ghosts.isGhost(Minecraft.getInstance().player);
    }
}
