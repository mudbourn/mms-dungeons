package info.mudbourn.mmsdungeons.mixin.features;

import net.minecraft.world.effect.MobEffectInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

// Lets Venom lengthen and shorten its own remaining time.
@Mixin(MobEffectInstance.class)
public interface MobEffectInstanceAccessor {

    @Accessor("duration")
    void mmsDungeons$setDuration(int duration);
}
