package info.mudbourn.mmsdungeons.mixin.features;

import info.mudbourn.mmsdungeons.ghost.Ghosts;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
public abstract class GhostInputMixin {

    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void mmsDungeons$ghostAttacksNothing(CallbackInfoReturnable<Boolean> cir) {
        if (this.mmsDungeons$isGhost()) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = {"continueAttack", "startUseItem", "pickBlockOrEntity"}, at = @At("HEAD"), cancellable = true)
    private void mmsDungeons$ghostTouchesNothing(CallbackInfo ci) {
        if (this.mmsDungeons$isGhost()) {
            ci.cancel();
        }
    }

    private boolean mmsDungeons$isGhost() {
        Minecraft minecraft = (Minecraft) (Object) this;

        return minecraft.player != null && Ghosts.isGhost(minecraft.player);
    }
}
