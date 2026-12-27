package info.mudbourn.mmsdungeons.mixin.features;

import info.mudbourn.mmsdungeons.ghost.Ghosts;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FirstPersonHandsAndItemsRenderer.class)
public abstract class GhostHandsMixin {

    @Inject(method = "submitHandsWithItems", at = @At("HEAD"), cancellable = true)
    private void mmsDungeons$noGhostHands(CallbackInfo ci) {
        if (Ghosts.isGhost(Minecraft.getInstance().player)) {
            ci.cancel();
        }
    }
}
