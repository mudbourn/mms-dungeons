package info.mudbourn.mmsdungeons.mobs.fangsnclaws.entity;

import info.mudbourn.mmsdungeons.mobs.fangsnclaws.FangsNClawsSounds;
import java.util.EnumSet;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalItemTags;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public class HorseBat extends TamableHorse {

    private static final EntityDataAccessor<Boolean> FLYING =
        SynchedEntityData.defineId(HorseBat.class, EntityDataSerializers.BOOLEAN);

    private static final double FLY_SPEED = 0.3;
    private static final double FLY_BLEND = 0.15;
    private static final double GALLOP_SPEED = 0.806;
    private static final double RIDDEN_FLIGHT = 1.5;
    private static final double RIDDEN_BLEND = 0.25;
    private static final float CLIMB = 0.6f;
    private static final float SLOW_SHARE = 0.5f;

    public HorseBat(EntityType<? extends HorseBat> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
            .add(Attributes.MAX_HEALTH, 30.0)
            .add(Attributes.MOVEMENT_SPEED, 0.225)
            .add(Attributes.FLYING_SPEED, 0.25)
            .add(Attributes.ATTACK_DAMAGE, 5.0)
            .add(Attributes.FOLLOW_RANGE, 24.0)
            .add(Attributes.ENTITY_INTERACTION_RANGE, 2.6);
    }

    public boolean isFlying() {
        return this.entityData.get(FLYING);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(FLYING, false);
    }

    @Override
    protected void registerAttackGoals() {
        this.goalSelector.addGoal(2, new AirStrikeGoal());
    }

    @Override
    protected boolean isTreat(ItemStack stack) {
        return stack.is(ConventionalItemTags.RAW_MEAT_FOODS);
    }

    @Override
    protected double gallopSpeed() {
        return GALLOP_SPEED;
    }

    @Override
    protected void updateWalkAnimation(float distance) {
        super.updateWalkAnimation(this.isFlying() ? 0.0f : distance);
    }

    // Ridden flight //
        @Override
        protected void tickTamed(@Nullable ServerPlayer rider) {
            super.tickTamed(rider);

            boolean climbing = rider != null && rider.getLastClientInput().jump();
            boolean flying = rider != null && (climbing || this.isFlying() && !this.onGround());
            if (flying != this.isFlying()) {
                this.entityData.set(FLYING, flying);
                this.setNoGravity(flying);
            }
        }

        @Override
        public boolean canJump() {
            return false;
        }

        @Override
        public boolean isFlyingVehicle() {
            return this.isFlying();
        }

        @Override
        protected Vec3 getRiddenInput(Player controller, Vec3 selfInput) {
            if (!this.isFlying()) {
                return super.getRiddenInput(controller, selfInput);
            }

            float drive = controller.zza < 0.0f ? controller.zza * SLOW_SHARE : controller.zza;
            float pitch = controller.getXRot() * Mth.DEG_TO_RAD;
            float lift = controller.isJumping() ? CLIMB : 0.0f;

            return new Vec3(
                controller.xxa * SLOW_SHARE,
                lift - drive * Mth.sin(pitch),
                drive * Mth.cos(pitch)
            );
        }

        @Override
        public void travel(Vec3 input) {
            if (this.isFlying() && this.getControllingPassenger() instanceof Player) {
                this.glide(input);
                return;
            }

            super.travel(input);
        }

        private void glide(Vec3 input) {
            Vec3 heading = input.z > 0.0 || input.lengthSqr() > 1.0 ? input.normalize() : input;
            Vec3 target = heading
                .yRot(-this.getYRot() * Mth.DEG_TO_RAD)
                .scale(RIDDEN_FLIGHT);

            this.setDeltaMovement(this.getDeltaMovement().lerp(target, RIDDEN_BLEND));
            this.move(MoverType.SELF, this.getDeltaMovement());
        }
    // END Ridden flight //

    @Override
    protected SoundEvent getAmbientSound() {
        return FangsNClawsSounds.HORSE_BAT_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return FangsNClawsSounds.HORSE_BAT_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return FangsNClawsSounds.HORSE_BAT_DEATH;
    }

    private class AirStrikeGoal extends Goal {

        AirStrikeGoal() {
            this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity target = HorseBat.this.getTarget();
            return target != null && target.isAlive();
        }

        @Override
        public void start() {
            HorseBat.this.entityData.set(FLYING, true);
            HorseBat.this.setNoGravity(true);
            HorseBat.this.getNavigation().stop();
        }

        @Override
        public void stop() {
            HorseBat.this.entityData.set(FLYING, false);
            HorseBat.this.setNoGravity(false);
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            HorseBat bat = HorseBat.this;
            LivingEntity target = bat.getTarget();
            if (target == null) {
                return;
            }
            bat.resetFallDistance();
            bat.getLookControl().setLookAt(target, 30.0f, 30.0f);
            Steering.faceToward(bat, target.position());
            if (!bat.isStriking()) {
                Vec3 chest = target.position().add(0.0, target.getBbHeight() * 0.5, 0.0);
                Steering.flyToward(bat, chest, FLY_SPEED, FLY_BLEND);
            }
            if (bat.isReadyToStrike() && bat.distanceTo(target) <= bat.reach() && bat.hasLineOfSight(target)) {
                bat.startAttack(target);
            }
        }
    }
}
