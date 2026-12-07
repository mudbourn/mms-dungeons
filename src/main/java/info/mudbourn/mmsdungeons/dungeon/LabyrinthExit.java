package info.mudbourn.mmsdungeons.dungeon;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jspecify.annotations.Nullable;

public final class LabyrinthExit {

    private static final int SEARCH_DISTANCE = LabyrinthSites.SPACING * 2;
    private static final int MAX_DISTANCE = LabyrinthSites.SPACING * 2;
    private static final int INTERIOR_MARGIN = 32;
    private static final int OPENING = 3;
    private static final int EXIT_CLEARANCE = 16;
    private static final int READ_MARGIN = 8;

    private LabyrinthExit() {
    }

    public record Plan(LabyrinthSites.Site site, ChunkPos chunk, int portalX, int portalZ) {
    }

    private record Spot(BlockPos feet, double distance) {
    }

    public static @Nullable Plan plan(int x, int z) {
        long seed = LabyrinthSites.seed();
        LabyrinthSites.Site nearest = LabyrinthSites.nearest(seed, x, z);
        List<LabyrinthSites.Site> candidates = new ArrayList<>(LabyrinthSites.within(seed, nearest, SEARCH_DISTANCE));
        candidates.add(nearest);
        LabyrinthSites.Site best = null;
        double bestDistance = Double.MAX_VALUE;
        for (LabyrinthSites.Site candidate : candidates) {
            double distance = Math.hypot(candidate.centerX() - x, candidate.centerZ() - z);
            if (distance < bestDistance && LabyrinthSites.present(candidate, DddRuin.Level.SANCTUARY)) {
                best = candidate;
                bestDistance = distance;
            }
        }
        if (best == null || bestDistance > MAX_DISTANCE) {
            return null;
        }
        int targetX = Math.clamp(x, best.minX() + INTERIOR_MARGIN, best.maxX() - INTERIOR_MARGIN);
        int targetZ = Math.clamp(z, best.minZ() + INTERIOR_MARGIN, best.maxZ() - INTERIOR_MARGIN);
        return new Plan(best, new ChunkPos(targetX >> 4, targetZ >> 4), x, z);
    }

    public static @Nullable BlockPos find(ServerLevel dungeon, Plan plan, Collection<BlockPos> exits) {
        int radius = DungeonPortals.EXIT_LOAD_RADIUS;
        LabyrinthSites.Site site = plan.site();
        int minX = Math.max((plan.chunk().x() - radius) * 16 + READ_MARGIN, site.minX() + INTERIOR_MARGIN);
        int maxX = Math.min((plan.chunk().x() + radius) * 16 + 15 - READ_MARGIN, site.maxX() - INTERIOR_MARGIN);
        int minZ = Math.max((plan.chunk().z() - radius) * 16 + READ_MARGIN, site.minZ() + INTERIOR_MARGIN);
        int maxZ = Math.min((plan.chunk().z() + radius) * 16 + 15 - READ_MARGIN, site.maxZ() - INTERIOR_MARGIN);
        int minY = DddRuin.Level.SANCTUARY.minY() + 1;
        int maxY = DddRuin.Level.SANCTUARY.maxY() - OPENING - 1;
        Spot best = null;
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                LevelChunk chunk = dungeon.getChunkSource().getChunkNow(x >> 4, z >> 4);
                if (chunk == null) {
                    continue;
                }
                double distance = Math.hypot(x + 1 - plan.portalX(), z - plan.portalZ());
                int bottom = best == null ? minY : Math.max(minY, best.feet().getY());
                for (int y = maxY; y >= bottom; y--) {
                    if (best != null && y == best.feet().getY() && distance >= best.distance()) {
                        break;
                    }
                    BlockPos feet = new BlockPos(x, y, z);
                    if (fits(dungeon, feet) && !crowded(feet, exits)) {
                        best = new Spot(feet, distance);
                        break;
                    }
                }
            }
        }
        return best == null ? null : best.feet();
    }

    // The labyrinth wall already frames the portal, so only the frame and opening change.
    public static BlockPos build(ServerLevel dungeon, BlockPos feet) {
        DungeonPortals.placePortal(dungeon, feet.getX(), feet.getY(), feet.getZ());
        return feet;
    }

    private static boolean crowded(BlockPos feet, Collection<BlockPos> exits) {
        for (BlockPos exit : exits) {
            boolean near = Math.abs(exit.getX() - feet.getX()) <= EXIT_CLEARANCE
                && Math.abs(exit.getZ() - feet.getZ()) <= EXIT_CLEARANCE
                && Math.abs(exit.getY() - feet.getY()) <= EXIT_CLEARANCE;
            if (near) {
                return true;
            }
        }
        return false;
    }

    // A spot in a wall at least two blocks thick, with a walkable 3 by 3 by 2 space in front on one side.
    private static boolean fits(ServerLevel dungeon, BlockPos feet) {
        for (int side : new int[] {-1, 1}) {
            if (open(dungeon, feet, side) && solid(dungeon, feet, 0) && solid(dungeon, feet, -side)) {
                return frameIsPlain(dungeon, feet);
            }
        }
        return false;
    }

    private static boolean open(ServerLevel dungeon, BlockPos feet, int side) {
        for (int depth = 1; depth <= 2; depth++) {
            for (int dx = 0; dx < OPENING; dx++) {
                BlockPos column = feet.offset(dx, 0, side * depth);
                BlockPos floor = column.below();
                BlockState under = dungeon.getBlockState(floor);
                if (!under.isFaceSturdy(dungeon, floor, Direction.UP) || !under.getFluidState().isEmpty()) {
                    return false;
                }
                for (int dy = 0; dy < OPENING; dy++) {
                    BlockState state = dungeon.getBlockState(column.above(dy));
                    if (!state.isAir() || !state.getFluidState().isEmpty()) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    private static boolean solid(ServerLevel dungeon, BlockPos feet, int dz) {
        for (int dx = -1; dx <= OPENING; dx++) {
            for (int dy = -1; dy <= OPENING; dy++) {
                BlockPos pos = feet.offset(dx, dy, dz);
                if (!dungeon.getBlockState(pos).isCollisionShapeFullBlock(dungeon, pos)) {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean frameIsPlain(ServerLevel dungeon, BlockPos feet) {
        for (int dx = -1; dx <= OPENING; dx++) {
            for (int dy = -1; dy <= OPENING; dy++) {
                BlockState state = dungeon.getBlockState(feet.offset(dx, dy, 0));
                if (state.hasBlockEntity() || state.is(Blocks.BEDROCK) || !state.getFluidState().isEmpty()) {
                    return false;
                }
            }
        }
        return true;
    }
}
