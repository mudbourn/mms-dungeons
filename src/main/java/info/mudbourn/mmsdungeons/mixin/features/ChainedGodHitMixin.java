package info.mudbourn.mmsdungeons.mixin.features;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import fr.factionbedrock.aerialhell.Entity.Bosses.AbstractBossEntity;
import info.mudbourn.mmsdungeons.aerialhell.ChainedGodCredit;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(AbstractBossEntity.class)
public abstract class ChainedGodHitMixin {

    @WrapMethod(method = "hurtServer")
    private boolean mmsDungeons$remember(
        ServerLevel level,
        DamageSource source,
        float amount,
        Operation<Boolean> original
    ) {
        LivingEntity boss = (LivingEntity) (Object) this;
        float before = boss.getHealth() + boss.getAbsorptionAmount();
        boolean hurt = original.call(
            level,
            source,
            amount
        );

        if (hurt && boss.getHealth() + boss.getAbsorptionAmount() < before) {
            ChainedGodCredit.hit(
                boss,
                source
            );
        }

        return hurt;
    }
}
