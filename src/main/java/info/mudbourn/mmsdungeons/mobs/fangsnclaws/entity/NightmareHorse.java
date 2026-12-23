package info.mudbourn.mmsdungeons.mobs.fangsnclaws.entity;

import info.mudbourn.mmsdungeons.MmsDungeons;
import info.mudbourn.mmsdungeons.mobs.fangsnclaws.FangsNClawsSounds;
import info.mudbourn.mmsrendercommon.trigger.GeoTriggers;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public class NightmareHorse extends TamableHorse {

    private static final EntityDataAccessor<Integer> VARIANT =
        SynchedEntityData.defineId(NightmareHorse.class, EntityDataSerializers.INT);

    private static final TagKey<DamageType> MAGIC = TagKey.create(
        Registries.DAMAGE_TYPE,
        MmsDungeons.id("magic_attacks")
    );

    private static final double CHARGE_SPEED = 0.55;
    private static final double BACKUP_SPEED = 0.12;
    private static final int CHARGE_COOLDOWN = 120;
    private static final int WINDUP_TICKS = 20;
    private static final int CHARGE_TICKS = 25;
    private static final double CHARGE_MIN_RANGE = 6.0;
    private static final double CHARGE_MAX_RANGE = 16.0;
    private static final double CHARGE_KNOCKBACK = 1.2;
    private static final float CHARGE_FIRE_SECONDS = 4.0f;
    private static final double HIT_MARGIN = 0.4;
    private static final float MAGIC_WEAKNESS = 2.0f;
    private static final double GALLOP_SPEED = 0.36;

    private final Set<UUID> struck = new HashSet<>();
    private int chargeCooldown;
    private int windup;
    private int charge;
    private Vec3 chargeDirection = Vec3.ZERO;

    public NightmareHorse(EntityType<? extends NightmareHorse> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
            .add(Attributes.MAX_HEALTH, 40.0)
            .add(Attributes.MOVEMENT_SPEED, 0.225)
            .add(Attributes.ATTACK_DAMAGE, 6.0)
            .add(Attributes.FOLLOW_RANGE, 24.0)
            .add(Attributes.ENTITY_INTERACTION_RANGE, 2.6);
    }

    public int getVariant() {
        return this.entityData.get(VARIANT);
    }

    public void setVariant(int variant) {
        this.entityData.set(VARIANT, variant == 0 ? 0 : 1);
    }

    @Override
    protected boolean isTreat(ItemStack stack) {
        return stack.is(Items.BLAZE_POWDER);
    }

    @Override
    protected double gallopSpeed() {
        return GALLOP_SPEED;
    }

    @Override
    public boolean isBusy() {
        return super.isBusy() || this.windup > 0 || this.charge > 0;
    }

    @Override
    public boolean isInvulnerableTo(ServerLevel level, DamageSource source) {
        return isArrow(source) || super.isInvulnerableTo(level, source);
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        return super.hurtServer(
            level,
            source,
            source.is(MAGIC) ? damage * MAGIC_WEAKNESS : damage
        );
    }

    private static boolean isArrow(DamageSource source) {
        if (source.is(MAGIC)) {
            return false;
        }

        Entity projectile = source.getDirectEntity();
        return source.is(DamageTypes.ARROW) || projectile != null && projectile.is(EntityTypeTags.ARROWS);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(VARIANT, 0);
    }

    @Override
    public void tick() {
        super.tick();
        if (!(this.level() instanceof ServerLevel level)) {
            return;
        }
        if (this.isTamed()) {
            this.windup = 0;
            this.charge = 0;
            return;
        }
        if (this.chargeCooldown > 0) {
            this.chargeCooldown--;
        }
        LivingEntity target = this.getTarget();
        boolean live = target != null && target.isAlive();
        if (this.windup > 0) {
            this.tickWindup(live ? target : null);
        } else if (this.charge > 0) {
            this.tickCharge(level);
        } else if (live && this.canStartCharge(target)) {
            this.windup = WINDUP_TICKS;
            this.getNavigation().stop();
            GeoTriggers.trigger(this, "rear");
        }
    }

    private boolean canStartCharge(LivingEntity target) {
        double distance = this.distanceTo(target);
        return this.chargeCooldown == 0
            && !this.isStriking()
            && distance >= CHARGE_MIN_RANGE
            && distance <= CHARGE_MAX_RANGE
            && this.hasLineOfSight(target);
    }

    private void tickWindup(@Nullable LivingEntity target) {
        if (target == null) {
            this.windup = 0;
            return;
        }
        Vec3 toward = new Vec3(target.getX() - this.getX(), 0.0, target.getZ() - this.getZ());
        if (toward.lengthSqr() > 1.0E-4) {
            this.chargeDirection = toward.normalize();
        }
        Steering.faceToward(this, target.position());
        Steering.walkToward(this, this.position().subtract(this.chargeDirection), BACKUP_SPEED, 0.3);
        if (--this.windup == 0) {
            this.charge = CHARGE_TICKS;
            this.struck.clear();
        }
    }

    private void tickCharge(ServerLevel level) {
        Vec3 motion = this.getDeltaMovement();
        this.setDeltaMovement(this.chargeDirection.x * CHARGE_SPEED, motion.y, this.chargeDirection.z * CHARGE_SPEED);
        level.sendParticles(ParticleTypes.FLAME, this.getX(), this.getY() + 0.3, this.getZ(), 4, 0.4, 0.1, 0.4, 0.02);
        float damage = (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE);
        Vec3 behind = this.position().subtract(this.chargeDirection);
        for (LivingEntity victim : level.getEntitiesOfClass(
            LivingEntity.class,
            this.getBoundingBox().inflate(HIT_MARGIN),
            entity -> entity != this && !this.hasPassenger(entity) && !this.struck.contains(entity.getUUID())
        )) {
            this.struck.add(victim.getUUID());
            victim.hurtServer(level, this.damageSources().mobAttack(this), damage);
            this.shove(victim, CHARGE_KNOCKBACK, behind.x, behind.z);
            victim.igniteForSeconds(CHARGE_FIRE_SECONDS);
        }
        if (--this.charge == 0 || this.horizontalCollision) {
            this.charge = 0;
            this.chargeCooldown = CHARGE_COOLDOWN;
        }
    }

    @Override
    public @Nullable SpawnGroupData finalizeSpawn(
        ServerLevelAccessor level,
        DifficultyInstance difficulty,
        EntitySpawnReason reason,
        @Nullable SpawnGroupData groupData
    ) {
        this.setVariant(this.random.nextInt(2));
        return super.finalizeSpawn(level, difficulty, reason, groupData);
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return FangsNClawsSounds.NIGHTMARE_HORSE_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return FangsNClawsSounds.NIGHTMARE_HORSE_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return FangsNClawsSounds.NIGHTMARE_HORSE_DEATH;
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("Variant", this.getVariant());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        this.setVariant(input.getIntOr("Variant", 0));
    }
}
