package info.mudbourn.mmsdungeons.mixin.features;

import info.mudbourn.mmsdungeons.expedition.HitLimits;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerPlayer.class)
public abstract class PlayerHitLimitMixin {

    @Inject(
        method = "hurtServer",
        at = @At("HEAD"),
        cancellable = true
    )
    private void mmsDungeons$spaceCrowdHits(
        ServerLevel level,
        DamageSource source,
        float amount,
        CallbackInfoReturnable<Boolean> result
    ) {
        if (HitLimits.tooSoon(
            (ServerPlayer) (Object) this,
            source
        )) {
            result.setReturnValue(false);
        }
    }

    @Inject(
        method = "hurtServer",
        at = @At("RETURN")
    )
    private void mmsDungeons$noteCrowdHit(
        ServerLevel level,
        DamageSource source,
        float amount,
        CallbackInfoReturnable<Boolean> result
    ) {
        if (result.getReturnValueZ()) {
            HitLimits.landed(
                (ServerPlayer) (Object) this,
                source
            );
        }
    }
}
