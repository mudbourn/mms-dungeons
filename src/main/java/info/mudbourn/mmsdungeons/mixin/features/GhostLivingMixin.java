package info.mudbourn.mmsdungeons.mixin.features;

import info.mudbourn.mmsdungeons.ghost.Ghosts;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class GhostLivingMixin {

    @Inject(method = {"isPushable", "canBeSeenByAnyone"}, at = @At("HEAD"), cancellable = true)
    private void mmsDungeons$untouched(CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof Player player && Ghosts.isGhost(player)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "canBeAffected", at = @At("HEAD"), cancellable = true)
    private void mmsDungeons$unaffected(
        MobEffectInstance effect,
        CallbackInfoReturnable<Boolean> cir
    ) {
        if ((Object) this instanceof Player player && Ghosts.isGhost(player)) {
            cir.setReturnValue(false);
        }
    }
}
