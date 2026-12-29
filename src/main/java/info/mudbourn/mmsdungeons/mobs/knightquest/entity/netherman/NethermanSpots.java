package info.mudbourn.mmsdungeons.mobs.knightquest.entity.netherman;

import info.mudbourn.mmsdungeons.expedition.RunSpawns;
import info.mudbourn.mmsdungeons.mobs.knightquest.KnightQuestSounds;
import info.mudbourn.mmsdungeons.mobs.knightquest.entity.Netherman;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class NethermanSpots {

    private static final int RING_TRIES = 32;
    private static final int RING_DROP = 10;
    private static final int RING_RISE = 3;

    private NethermanSpots() {
    }

    public static Vec3 standingSpot(
        Netherman netherman,
        Entity entity,
        double x,
        double fromY,
        double z,
        int depth
    ) {
        Level level = netherman.level();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(
            Math.floor(x),
            Math.floor(fromY),
            Math.floor(z)
        );

        for (int i = 0; i < depth; i++) {
            if (stands(
                level,
                entity,
                pos
            )) {
                return RunSpawns.mayTeleport(
                    netherman,
                    pos
                ) ? Vec3.atBottomCenterOf(pos) : null;
            }

            pos.move(Direction.DOWN);
        }

        return null;
    }

    private static boolean stands(
        Level level,
        Entity entity,
        BlockPos pos
    ) {
        BlockPos below = pos.below();

        return !level.getBlockState(below).getCollisionShape(
            level,
            below
        ).isEmpty()
            && level.getFluidState(below).isEmpty()
            && level.getFluidState(pos).isEmpty()
            && level.noCollision(
                entity,
                entity.getDimensions(entity.getPose()).makeBoundingBox(Vec3.atBottomCenterOf(pos))
            );
    }

    public static Vec3 ringSpot(
        Netherman netherman,
        Entity entity,
        Entity center,
        double minRange,
        double maxRange
    ) {
        RandomSource random = netherman.getRandom();

        for (int i = 0; i < RING_TRIES; i++) {
            double angle = random.nextDouble() * 2.0 * Math.PI;
            double range = minRange + random.nextDouble() * (maxRange - minRange);
            Vec3 spot = standingSpot(
                netherman,
                entity,
                center.getX() + Math.cos(angle) * range,
                center.getY() + RING_RISE,
                center.getZ() + Math.sin(angle) * range,
                RING_DROP
            );

            if (spot != null) {
                return spot;
            }
        }

        return null;
    }

    public static void teleport(
        Entity entity,
        Vec3 spot
    ) {
        if (!(entity.level() instanceof ServerLevel level)) {
            return;
        }

        level.playSound(
            null,
            entity.getX(),
            entity.getY(),
            entity.getZ(),
            KnightQuestSounds.NETHERMAN_TELEPORT,
            SoundSource.HOSTILE,
            1.0f,
            1.0f
        );

        entity.teleportTo(
            spot.x,
            spot.y,
            spot.z
        );

        level.playSound(
            null,
            spot.x,
            spot.y,
            spot.z,
            KnightQuestSounds.NETHERMAN_TELEPORT,
            SoundSource.HOSTILE,
            1.0f,
            1.0f
        );
    }
}
