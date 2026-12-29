package info.mudbourn.mmsdungeons.mixin.features;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import info.mudbourn.mmsdungeons.expedition.HitLimits;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Player.class)
public abstract class PlayerHitCapMixin {

    @ModifyExpressionValue(
        method = "actuallyHurt",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;getDamageAfterMagicAbsorb(Lnet/minecraft/world/damagesource/DamageSource;F)F"
        )
    )
    private float mmsDungeons$capOrdinaryHit(
        float damage,
        @Local(argsOnly = true) DamageSource source
    ) {
        return (Object) this instanceof ServerPlayer player
            ? HitLimits.capped(
                player,
                source,
                damage
            )
            : damage;
    }
}
