package info.mudbourn.mmsdungeons.mobs.fangsnclaws.entity;

import info.mudbourn.mmsdungeons.MmsDungeons;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.PlayerRideableJumping;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public abstract class TamableHorse extends HorseMob implements OwnableEntity, PlayerRideableJumping {

    private static final EntityDataAccessor<Boolean> TAMED = SynchedEntityData.defineId(
        TamableHorse.class,
        EntityDataSerializers.BOOLEAN
    );

    private static final Identifier COASTING = MmsDungeons.id("horse_coasting");

    private static final int TAME_ODDS = 3;

    private static final float HEALING = 4.0f;

    private static final double COAST_SPEED = 0.115;

    private static final double LOOSE_SPEED = 0.225;

    private static final double JUMP_STRENGTH = 0.6;

    private static final double STEP_HEIGHT = 1.0;

    private static final double SAFE_FALL = 6.0;

    private static final double FALL_DAMAGE = 0.5;

    private static final float STRAFE_SHARE = 0.5f;

    private static final float BACKWARD_SHARE = 0.25f;

    private static final float LEAP_PUSH = 0.4f;

    private static final double FRONT_SEAT = 0.25;

    private static final double BACK_SEAT = -0.45;

    private @Nullable EntityReference<LivingEntity> owner;

    private float pendingJump;

    protected TamableHorse(EntityType<? extends TamableHorse> type, Level level) {
        super(type, level);
    }

    protected abstract boolean isTreat(ItemStack stack);

    protected abstract double gallopSpeed();

    public boolean isTamed() {
        return this.entityData.get(TAMED);
    }

    @Override
    public @Nullable EntityReference<LivingEntity> getOwnerReference() {
        return this.owner;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);

        builder.define(TAMED, false);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);

        output.putBoolean("Tame", this.isTamed());

        EntityReference.store(
            this.owner,
            output,
            "Owner"
        );
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);

        this.entityData.set(TAMED, input.getBooleanOr("Tame", false));

        this.owner = EntityReference.readWithOldOwnerConversion(
            input,
            "Owner",
            this.level()
        );
    }

    // Taming //
        @Override
        protected InteractionResult mobInteract(Player player, InteractionHand hand) {
            if (this.isVehicle()) {
                return this.seatBehind(player, hand);
            }

            ItemStack stack = player.getItemInHand(hand);
            boolean hungry = !this.isTamed() || this.getHealth() < this.getMaxHealth();
            if (hungry && this.isTreat(stack)) {
                if (this.level() instanceof ServerLevel level) {
                    this.eat(
                        level,
                        player,
                        stack
                    );
                }

                return InteractionResult.SUCCESS;
            }

            if (!this.isTamed() || player.isSecondaryUseActive()) {
                return super.mobInteract(player, hand);
            }

            if (!this.level().isClientSide()) {
                player.setYRot(this.getYRot());
                player.setXRot(this.getXRot());
                player.startRiding(this);
            }

            return InteractionResult.SUCCESS;
        }

        private void eat(
            ServerLevel level,
            Player player,
            ItemStack stack
        ) {
            stack.consume(1, player);
            this.playSound(SoundEvents.HORSE_EAT);

            if (this.isTamed()) {
                this.heal(HEALING);
                return;
            }

            boolean won = this.random.nextInt(TAME_ODDS) == 0;
            if (won) {
                this.tame(player);
            }

            this.puff(level, won ? ParticleTypes.HEART : ParticleTypes.SMOKE);
        }

        private void tame(Player player) {
            this.owner = EntityReference.of(player);
            this.entityData.set(TAMED, true);

            this.setTarget(null);
            this.setLastHurtByMob(null);
            this.getNavigation().stop();

            this.setBase(Attributes.MOVEMENT_SPEED, this.gallopSpeed());
            this.setBase(Attributes.JUMP_STRENGTH, JUMP_STRENGTH);
            this.setBase(Attributes.STEP_HEIGHT, STEP_HEIGHT);
            this.setBase(Attributes.SAFE_FALL_DISTANCE, SAFE_FALL);
            this.setBase(Attributes.FALL_DAMAGE_MULTIPLIER, FALL_DAMAGE);
        }

        private void setBase(Holder<Attribute> attribute, double value) {
            AttributeInstance instance = this.getAttribute(attribute);
            if (instance != null) {
                instance.setBaseValue(value);
            }
        }

        private void puff(ServerLevel level, ParticleOptions particle) {
            level.sendParticles(
                particle,
                this.getX(),
                this.getY(0.8),
                this.getZ(),
                7,
                0.6,
                0.4,
                0.6,
                0.02
            );
        }
    // END Taming //

    // Peace //
        @Override
        public boolean canAttack(LivingEntity target) {
            return !this.isTamed() && super.canAttack(target);
        }

        @Override
        public void setTarget(@Nullable LivingEntity target) {
            super.setTarget(this.isTamed() ? null : target);
        }

        @Override
        protected void landStrike(ServerLevel level, LivingEntity target) {
            if (!this.isTamed()) {
                super.landStrike(level, target);
            }
        }

        @Override
        public boolean canBeSeenAsEnemy() {
            return !this.isTamed() && super.canBeSeenAsEnemy();
        }

        @Override
        public boolean isPreventingPlayerRest(ServerLevel level, Player player) {
            return !this.isTamed() && super.isPreventingPlayerRest(level, player);
        }

        @Override
        public boolean canBeLeashed() {
            return this.isTamed();
        }

        @Override
        public boolean requiresCustomPersistence() {
            return this.isTamed() || super.requiresCustomPersistence();
        }

        @Override
        public void checkDespawn() {
            if (this.isTamed()) {
                this.noActionTime = 0;
                return;
            }

            super.checkDespawn();
        }
    // END Peace //

    // Second seat //
        @Override
        protected boolean canAddPassenger(Entity passenger) {
            return super.canAddPassenger(passenger) || this.hasFreeSeat(passenger);
        }

        private boolean hasFreeSeat(Entity passenger) {
            return passenger instanceof Player
                && this.getPassengers().size() == 1
                && this.getControllingPassenger() instanceof Player driver
                && driver != passenger;
        }

        private InteractionResult seatBehind(Player player, InteractionHand hand) {
            if (player.isSecondaryUseActive() || !this.hasFreeSeat(player)) {
                return super.mobInteract(player, hand);
            }

            if (!this.level().isClientSide()) {
                player.startRiding(this);
            }

            return InteractionResult.SUCCESS;
        }

        @Override
        protected Vec3 getPassengerAttachmentPoint(
            Entity passenger,
            EntityDimensions dimensions,
            float scale
        ) {
            Vec3 seat = super.getPassengerAttachmentPoint(
                passenger,
                dimensions,
                scale
            );

            if (this.getPassengers().size() < 2) {
                return seat;
            }

            double along = this.getPassengers().indexOf(passenger) == 0 ? FRONT_SEAT : BACK_SEAT;

            return seat.add(new Vec3(
                0.0,
                0.0,
                along * scale
            ).yRot(-this.getYRot() * Mth.DEG_TO_RAD));
        }
    // END Second seat //

    // Riding //
        @Override
        public @Nullable LivingEntity getControllingPassenger() {
            return this.isTamed() && this.getFirstPassenger() instanceof Player player
                ? player
                : super.getControllingPassenger();
        }

        @Override
        public void tick() {
            super.tick();

            if (!this.level().isClientSide() && this.isTamed()) {
                this.tickTamed(this.getControllingPassenger() instanceof ServerPlayer rider ? rider : null);
            }
        }

        protected void tickTamed(@Nullable ServerPlayer rider) {
            AttributeInstance speed = this.getAttribute(Attributes.MOVEMENT_SPEED);
            if (speed == null) {
                return;
            }

            if (rider != null && rider.getLastClientInput().sprint()) {
                speed.removeModifier(COASTING);
                return;
            }

            double amount = (rider == null ? LOOSE_SPEED : COAST_SPEED) - speed.getBaseValue();
            AttributeModifier current = speed.getModifier(COASTING);
            if (current != null && current.amount() == amount) {
                return;
            }

            speed.addOrUpdateTransientModifier(new AttributeModifier(
                COASTING,
                amount,
                AttributeModifier.Operation.ADD_VALUE
            ));
        }

        @Override
        protected void tickRidden(Player controller, Vec3 riddenInput) {
            super.tickRidden(controller, riddenInput);

            this.setRot(controller.getYRot(), controller.getXRot() * 0.5f);
            this.yHeadRot = this.getYRot();
            this.yBodyRot = this.yHeadRot;
            this.yRotO = this.yBodyRot;

            if (this.isLocalInstanceAuthoritative() && this.onGround()) {
                if (this.pendingJump > 0.0f) {
                    this.leap(this.pendingJump, riddenInput.z > 0.0);
                }

                this.pendingJump = 0.0f;
            }
        }

        private void leap(float power, boolean forward) {
            Vec3 motion = this.getDeltaMovement();
            float push = forward ? LEAP_PUSH * power : 0.0f;
            float yaw = this.getYRot() * Mth.DEG_TO_RAD;

            this.setDeltaMovement(
                motion.x - push * Mth.sin(yaw),
                this.getJumpPower(power),
                motion.z + push * Mth.cos(yaw)
            );

            this.needsSync = true;
        }

        @Override
        protected Vec3 getRiddenInput(Player controller, Vec3 selfInput) {
            float forward = controller.zza;

            return new Vec3(
                controller.xxa * STRAFE_SHARE,
                0.0,
                forward <= 0.0f ? forward * BACKWARD_SHARE : forward
            );
        }

        @Override
        protected float getRiddenSpeed(Player controller) {
            return (float) this.getAttributeValue(Attributes.MOVEMENT_SPEED);
        }

        @Override
        public boolean canJump() {
            return this.isTamed();
        }

        @Override
        public void onPlayerJump(int jumpAmount) {
            this.pendingJump = this.getPlayerJumpPendingScale(Math.max(jumpAmount, 0));
        }

        @Override
        public void handleStartJump(int jumpScale) {
            this.playSound(SoundEvents.HORSE_JUMP);
        }

        @Override
        public void handleStopJump() {}
    // END Riding //
}
