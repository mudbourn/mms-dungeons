package info.mudbourn.mmsdungeons.mixin.features;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import info.mudbourn.mmsdungeons.mobs.BossDefeats;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;

// Marks a death not caused by a player while its death effects run, mob AI tweaks' announcement among them.
@Mixin(LivingEntity.class)
public abstract class BossDeathMixin {

    @WrapMethod(method = "triggerOnDeathMobEffects")
    private void mmsDungeons$silenceUnearned(ServerLevel level, Entity.RemovalReason reason, Operation<Void> original) {
        BossDefeats.silence(!BossDefeats.byPlayer((LivingEntity) (Object) this, reason));
        try {
            original.call(level, reason);
        } finally {
            BossDefeats.silence(false);
        }
    }
}
