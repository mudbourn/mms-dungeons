package info.mudbourn.mmsdungeons.mixin.features;

import info.mudbourn.mmsdungeons.expedition.RunLoading;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class RunLoadingPlayerMixin {

    @Inject(method = {"isPushable", "canBeSeenByAnyone"}, at = @At("HEAD"), cancellable = true)
    private void mmsDungeons$notThereYet(CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof ServerPlayer player && RunLoading.waiting(player)) {
            cir.setReturnValue(false);
        }
    }
}
