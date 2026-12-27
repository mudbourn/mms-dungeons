package info.mudbourn.mmsdungeons.mixin.features;

import info.mudbourn.mmsdungeons.ghost.Ghosts;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public abstract class GhostEntityMixin {

    @Inject(method = {"isIgnoringBlockTriggers", "dampensVibrations"}, at = @At("HEAD"), cancellable = true)
    private void mmsDungeons$silentStep(CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof Player player && Ghosts.isGhost(player)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "canSpawnSprintParticle", at = @At("HEAD"), cancellable = true)
    private void mmsDungeons$noDust(CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof Player player && Ghosts.isGhost(player)) {
            cir.setReturnValue(false);
        }
    }
}
