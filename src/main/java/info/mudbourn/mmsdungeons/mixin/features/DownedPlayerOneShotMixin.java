package info.mudbourn.mmsdungeons.mixin.features;

import info.mudbourn.mmsdungeons.downed.Downed;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerPlayer.class)
public abstract class DownedPlayerOneShotMixin {

    @Inject(method = "hurtServer", at = @At("HEAD"), cancellable = true)
    private void mmsDungeons$downedOneShot(
        ServerLevel level,
        DamageSource source,
        float amount,
        CallbackInfoReturnable<Boolean> cir
    ) {
        ServerPlayer player = (ServerPlayer) (Object) this;

        if (amount <= 0.0F
            || source.getEntity() == null
            || player.isCreative()
            || player.isSpectator()
            || !player.isAlive()
            || !Downed.clear(player)) {
            return;
        }

        player.setHealth(0.0F);

        player.die(source);

        cir.setReturnValue(true);
    }
}
