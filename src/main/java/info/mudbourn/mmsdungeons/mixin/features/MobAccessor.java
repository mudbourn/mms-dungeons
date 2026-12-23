package info.mudbourn.mmsdungeons.mixin.features;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Mob.class)
public interface MobAccessor {

    @Accessor("goalSelector")
    GoalSelector mmsDungeons$getGoalSelector();

    @Accessor("targetSelector")
    GoalSelector mmsDungeons$getTargetSelector();
}
