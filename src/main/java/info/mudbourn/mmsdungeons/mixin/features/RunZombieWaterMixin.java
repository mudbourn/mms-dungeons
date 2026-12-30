package info.mudbourn.mmsdungeons.mixin.features;

import info.mudbourn.mmsdungeons.expedition.RunSpawns;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.zombie.Zombie;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Zombie.class)
public abstract class RunZombieWaterMixin {

    @Inject(
        method = "convertsInWater",
        at = @At("HEAD"),
        cancellable = true
    )
    private void mmsDungeons$stayInTheme(CallbackInfoReturnable<Boolean> result) {
        if (RunSpawns.inDungeon((Entity) (Object) this)) {
            result.setReturnValue(false);
        }
    }
}
