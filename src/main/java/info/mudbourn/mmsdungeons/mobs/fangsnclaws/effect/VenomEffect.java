package info.mudbourn.mmsdungeons.mobs.fangsnclaws.effect;

import info.mudbourn.mmsdungeons.mixin.features.MobEffectInstanceAccessor;
import info.mudbourn.mmsdungeons.mobs.fangsnclaws.FangsNClaws;
import info.mudbourn.mmsdungeons.mobs.fangsnclaws.FangsNClawsEffects;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeMap;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

// Slows by 15% and makes a venomed mob drop its target; each second spent moving adds half a second, 0.5 damage a second and half a level of Slowness, and crawling wears it off 1.15 times as fast.
public class VenomEffect extends MobEffect {

    private static final double SLOWDOWN = -0.15;
    private static final Identifier STRAIN = FangsNClaws.id("venom_strain");
    private static final int SECOND = 20;
    private static final int EXTEND_TICKS = 10;
    private static final float DAMAGE_PER_STACK = 0.5F;
    private static final double SLOW_PER_STACK = -0.075;
    private static final double MAX_SLOW = -0.9;
    private static final double CRAWL_RATE = 0.15;
    // Horizontal distance per second, squared, that counts as moving.
    private static final double MOVED_SQ = 0.25 * 0.25;

    private static final Map<LivingEntity, Strain> STRAINS = new WeakHashMap<>();

    private static final class Strain {
        int stacks;
        int ticks;
        double x;
        double z;
        double crawl;
    }

    public VenomEffect() {
        super(MobEffectCategory.HARMFUL, 0xFF9400D3);
        this.addAttributeModifier(
            Attributes.MOVEMENT_SPEED,
            FangsNClaws.id("venom_slowness"),
            SLOWDOWN,
            AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL
        );
    }

    @Override
    public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
        return true;
    }

    @Override
    public void onEffectStarted(LivingEntity entity, int amplifier) {
        Strain strain = new Strain();
        strain.x = entity.getX();
        strain.z = entity.getZ();
        STRAINS.put(entity, strain);
    }

    @Override
    public void removeAttributeModifiers(AttributeMap attributes) {
        super.removeAttributeModifiers(attributes);
        AttributeInstance speed = attributes.getInstance(Attributes.MOVEMENT_SPEED);
        if (speed != null) {
            speed.removeModifier(STRAIN);
        }
    }

    @Override
    public boolean applyEffectTick(ServerLevel level, LivingEntity entity, int amplifier) {
        if (entity instanceof Mob mob && mob.getTarget() != null) {
            mob.setTarget(null);
        }
        MobEffectInstance instance = entity.getEffect(FangsNClawsEffects.VENOM);
        if (instance == null || instance.isInfiniteDuration()) {
            return true;
        }
        Strain strain = STRAINS.computeIfAbsent(entity, key -> {
            Strain fresh = new Strain();
            fresh.x = key.getX();
            fresh.z = key.getZ();
            return fresh;
        });
        int shift = 0;
        if (entity.isVisuallyCrawling()) {
            strain.crawl += CRAWL_RATE;
            if (strain.crawl >= 1) {
                strain.crawl -= 1;
                shift--;
            }
        }
        if (++strain.ticks >= SECOND) {
            strain.ticks = 0;
            double dx = entity.getX() - strain.x;
            double dz = entity.getZ() - strain.z;
            strain.x = entity.getX();
            strain.z = entity.getZ();
            if (dx * dx + dz * dz > MOVED_SQ) {
                strain.stacks++;
                shift += EXTEND_TICKS;
                AttributeInstance speed = entity.getAttribute(Attributes.MOVEMENT_SPEED);
                if (speed != null) {
                    double slow = Math.max(MAX_SLOW, SLOW_PER_STACK * strain.stacks);
                    speed.addOrUpdateTransientModifier(new AttributeModifier(STRAIN, slow, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
                }
            }
            if (strain.stacks > 0) {
                entity.hurtServer(level, level.damageSources().magic(), DAMAGE_PER_STACK * strain.stacks);
            }
        }
        if (shift != 0) {
            ((MobEffectInstanceAccessor) instance).mmsDungeons$setDuration(Math.max(1, instance.getDuration() + shift));
            if (shift > 0 && entity instanceof ServerPlayer player) {
                player.connection.send(new ClientboundUpdateMobEffectPacket(player.getId(), instance, false));
            }
        }
        return true;
    }
}
