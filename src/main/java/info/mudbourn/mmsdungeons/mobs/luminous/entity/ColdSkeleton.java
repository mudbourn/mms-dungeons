package info.mudbourn.mmsdungeons.mobs.luminous.entity;

import info.mudbourn.mmsdungeons.mobs.luminous.LuminousSounds;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.skeleton.Skeleton;
import net.minecraft.world.level.Level;

public class ColdSkeleton extends Skeleton {

    public ColdSkeleton(EntityType<? extends ColdSkeleton> type, Level level) {
        super(type, level);
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return LuminousSounds.COLD_SKELETON_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return LuminousSounds.COLD_SKELETON_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return LuminousSounds.COLD_SKELETON_DEATH;
    }

    @Override
    protected SoundEvent getStepSound() {
        return SoundEvents.STRAY_STEP;
    }
}
