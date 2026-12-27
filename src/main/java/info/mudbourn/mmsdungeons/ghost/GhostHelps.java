package info.mudbourn.mmsdungeons.ghost;

import info.mudbourn.mmsdungeons.config.FeaturesConfig;
import info.mudbourn.mmsdungeons.expedition.Expeditions;
import info.mudbourn.mmsdungeons.net.GhostHelpPayload;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

final class GhostHelps {

    private static final double RANGE = 24.0;
    private static final double AIM = 0.95;
    private static final int GLOW_TICKS = 100;
    private static final int CHILL_TICKS = 60;
    private static final int BOSS_CHILL_TICKS = 20;
    private static final int CHILL_AMPLIFIER = 3;
    private static final int LIGHT_TICKS = 300;
    private static final int FLAME_INTERVAL_TICKS = 5;

    private static final Map<Integer, Glow> GLOWING = new HashMap<>();
    private static final Map<UUID, Long> CHILLED = new HashMap<>();

    private record Glow(
        UUID run,
        long until
    ) {
    }

    private GhostHelps() {
    }

    static int rechargeTicks() {
        return FeaturesConfig.get().ghostRechargeSeconds * 20;
    }

    static List<Integer> glowing(UUID run) {
        return GLOWING.entrySet()
            .stream()
            .filter(entry -> entry.getValue().run().equals(run))
            .map(Map.Entry::getKey)
            .toList();
    }

    static void clear() {
        GLOWING.clear();
        CHILLED.clear();
    }

    static void use(
        ServerPlayer player,
        int help
    ) {
        Expeditions.Haunt haunt = Expeditions.hauntOf(player.getUUID());

        if (haunt == null || haunt.finished() || !Ghosts.isGhost(player) || !player.isAlive()) {
            return;
        }

        Haunting.Ghost ghost = haunt.haunting().ghost(player.getUUID());
        long now = Ghosts.now(player.level().getServer());

        if (ghost == null) {
            return;
        }

        if (ghost.readyAt() > now) {
            say(
                player,
                "charging"
            );

            return;
        }

        boolean helped = switch (help) {
            case GhostHelpPayload.POINT_OUT -> pointOut(
                player,
                haunt
            );
            case GhostHelpPayload.CHILL -> chill(
                player,
                haunt
            );
            case GhostHelpPayload.SOUL_LIGHT -> soulLight(
                player,
                haunt
            );
            default -> false;
        };

        if (!helped) {
            return;
        }

        haunt.haunting().spend(
            player.getUUID(),
            now + rechargeTicks()
        );

        Expeditions.hauntChanged();

        Glimpses.show(player);
    }

    static void tick(MinecraftServer server) {
        long now = Ghosts.now(server);

        GLOWING.values().removeIf(glow -> glow.until() <= now);
        CHILLED.values().removeIf(until -> until <= now);

        ServerLevel level = Expeditions.dungeonLevel(server);

        for (Expeditions.Haunt haunt : Expeditions.haunts()) {
            for (Haunting.Light light : haunt.haunting().lights()) {
                burn(
                    level,
                    haunt,
                    light,
                    now
                );
            }
        }
    }

    private static void burn(
        ServerLevel level,
        Expeditions.Haunt haunt,
        Haunting.Light light,
        long now
    ) {
        BlockPos pos = light.pos();

        if (level.getChunkSource().getChunkNow(
            pos.getX() >> 4,
            pos.getZ() >> 4
        ) == null) {
            return;
        }

        if (now >= light.expires() || haunt.finished()) {
            if (level.getBlockState(pos).is(Blocks.LIGHT)) {
                level.removeBlock(
                    pos,
                    false
                );
            }

            haunt.haunting().douse(light);

            Expeditions.hauntChanged();
        } else if (now % FLAME_INTERVAL_TICKS == 0) {
            level.sendParticles(
                ParticleTypes.SOUL_FIRE_FLAME,
                pos.getX() + 0.5,
                pos.getY() + 0.5,
                pos.getZ() + 0.5,
                3,
                0.1,
                0.15,
                0.1,
                0.005
            );
        }
    }

    private static boolean pointOut(
        ServerPlayer player,
        Expeditions.Haunt haunt
    ) {
        Mob target = target(player);

        if (target == null) {
            say(
                player,
                "no_target"
            );

            return false;
        }

        GLOWING.put(
            target.getId(),
            new Glow(
                haunt.run(),
                Ghosts.now(player.level().getServer()) + GLOW_TICKS
            )
        );

        sound(
            target,
            GhostSounds.POINT
        );

        return true;
    }

    private static boolean chill(
        ServerPlayer player,
        Expeditions.Haunt haunt
    ) {
        Mob target = target(player);
        long now = Ghosts.now(player.level().getServer());

        if (target == null) {
            say(
                player,
                "no_target"
            );

            return false;
        }

        int ticks = BuiltInRegistries.ENTITY_TYPE.getKey(target.getType()).equals(haunt.boss())
            ? BOSS_CHILL_TICKS
            : CHILL_TICKS;
        boolean chilled = !CHILLED.containsKey(target.getUUID()) && target.addEffect(
            new MobEffectInstance(
                MobEffects.SLOWNESS,
                ticks,
                CHILL_AMPLIFIER
            ),
            player
        );

        if (!chilled) {
            say(
                player,
                "no_chill"
            );

            return false;
        }

        CHILLED.put(
            target.getUUID(),
            now + ticks
        );

        player.level().sendParticles(
            ParticleTypes.SNOWFLAKE,
            target.getX(),
            target.getY(0.5),
            target.getZ(),
            20,
            target.getBbWidth() / 2.0,
            target.getBbHeight() / 4.0,
            target.getBbWidth() / 2.0,
            0.01
        );

        sound(
            target,
            GhostSounds.CHILL
        );

        return true;
    }

    private static boolean soulLight(
        ServerPlayer player,
        Expeditions.Haunt haunt
    ) {
        ServerLevel level = player.level();
        BlockPos pos = BlockPos.containing(player.getEyePosition());

        if (!level.getBlockState(pos).isAir()) {
            say(
                player,
                "no_room"
            );

            return false;
        }

        level.setBlockAndUpdate(
            pos,
            Blocks.LIGHT.defaultBlockState()
        );
        haunt.haunting().light(new Haunting.Light(
            pos,
            Ghosts.now(level.getServer()) + LIGHT_TICKS
        ));

        sound(
            player,
            GhostSounds.SOUL_LIGHT
        );

        return true;
    }

    private static Mob target(ServerPlayer player) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        Mob best = null;
        double bestAim = AIM;

        List<Mob> mobs = player.level().getEntitiesOfClass(
            Mob.class,
            player.getBoundingBox().inflate(RANGE),
            mob -> mob.isAlive() && (mob instanceof Enemy || mob.getType().getCategory() == MobCategory.MONSTER)
        );

        for (Mob mob : mobs) {
            Vec3 toward = mob.getBoundingBox().getCenter().subtract(eye);
            double aim = toward.normalize().dot(look);

            if (aim >= bestAim && toward.length() <= RANGE && player.hasLineOfSight(mob)) {
                best = mob;
                bestAim = aim;
            }
        }

        return best;
    }

    private static void sound(
        Entity source,
        SoundEvent sound
    ) {
        source.level().playSound(
            null,
            source.getX(),
            source.getY(),
            source.getZ(),
            sound,
            SoundSource.PLAYERS,
            1.0F,
            1.0F
        );
    }

    private static void say(
        ServerPlayer player,
        String key
    ) {
        player.sendOverlayMessage(Component.translatable("gui.mms_dungeons.ghost." + key));
    }
}
