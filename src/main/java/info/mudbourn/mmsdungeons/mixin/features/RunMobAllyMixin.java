package info.mudbourn.mmsdungeons.mixin.features;

import info.mudbourn.mmsdungeons.expedition.RunSpawns;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public abstract class RunMobAllyMixin {

    @Inject(
        method = "isAlliedTo(Lnet/minecraft/world/entity/Entity;)Z",
        at = @At("HEAD"),
        cancellable = true
    )
    private void mmsDungeons$sameSide(
        Entity other,
        CallbackInfoReturnable<Boolean> result
    ) {
        if (RunSpawns.sameSide(
            (Entity) (Object) this,
            other
        )) {
            result.setReturnValue(true);
        }
    }
}
