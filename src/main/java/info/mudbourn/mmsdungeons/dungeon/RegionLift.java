package info.mudbourn.mmsdungeons.dungeon;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

final class RegionLift {

    private static final int SEARCH_RADIUS = 16;

    private RegionLift() {
    }

    static void lift(
        ServerPlayer player,
        int region
    ) {
        if (!(player.level() instanceof ServerLevel level) || !DungeonDimension.isDungeon(level)) {
            return;
        }

        Vec3 spot = region == 0
            ? null
            : spotNear(
                level,
                player.blockPosition(),
                region
            );
        player.resetFallDistance();

        if (spot == null) {
            DungeonPortals.sendToArrival(
                player,
                level,
                player.getBlockX(),
                player.getBlockZ(),
                player::resetFallDistance
            );
            return;
        }

        player.stopRiding();
        player.teleportTo(
            spot.x,
            spot.y,
            spot.z
        );
    }

    // Search, nearest column first and from the bottom of the region up //

        private static Vec3 spotNear(
            ServerLevel level,
            BlockPos origin,
            int region
        ) {
            for (int ring = 0; ring <= SEARCH_RADIUS; ring++) {
                for (int dx = -ring; dx <= ring; dx++) {
                    for (int dz = -ring; dz <= ring; dz++) {
                        if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) {
                            continue;
                        }

                        Vec3 spot = spotIn(
                            level,
                            origin.getX() + dx,
                            origin.getZ() + dz,
                            region
                        );

                        if (spot != null) {
                            return spot;
                        }
                    }
                }
            }

            return null;
        }

        private static Vec3 spotIn(
            ServerLevel level,
            int x,
            int z,
            int region
        ) {
            if (!level.hasChunk(x >> 4, z >> 4)) {
                return null;
            }

            for (int y = DungeonDimension.regionBottom(region) + 1; y < DungeonDimension.regionTop(region); y++) {
                BlockPos feet = new BlockPos(
                    x,
                    y,
                    z
                );

                if (standable(level, feet)) {
                    return Vec3.atBottomCenterOf(feet);
                }
            }

            return null;
        }

        private static boolean standable(
            ServerLevel level,
            BlockPos feet
        ) {
            BlockPos floor = feet.below();

            return level.getBlockState(feet).isAir()
                && level.getBlockState(feet.above()).isAir()
                && level.getFluidState(floor).isEmpty()
                && level.getBlockState(floor).isFaceSturdy(
                    level,
                    floor,
                    Direction.UP
                );
        }

    // END //
}
