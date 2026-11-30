package info.mudbourn.mmsdungeons.dungeon.rigs;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;

// The four corner stairwells: one continuous spiral from the bottom floor to the top floor's level B.
public final class RigStairwells {

    private static final BlockState WALL = Blocks.STONE_BRICKS.defaultBlockState();
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final BlockState STEP = Blocks.STONE_BRICK_STAIRS.defaultBlockState();
    private static final int[][] RING = {
        {29, 28}, {29, 29}, {28, 29}, {27, 29}, {26, 29}, {26, 28},
        {26, 27}, {26, 26}, {27, 26}, {28, 26}, {29, 26}, {29, 27}
    };
    private static final int MIN = FloorSlots.STAIR_MIN;
    private static final int MAX = FloorSlots.STAIR_MIN + FloorSlots.STAIR_SIZE - 1;
    private static final int RING_MIN = MIN + 2;
    private static final int RING_MAX = MAX - 3;
    private static final int DOOR_X = MAX;
    private static final int DOOR_Z = FloorSlots.STAIR_CENTER;
    private static final int HEADROOM = 4;

    private RigStairwells() {
    }

    // Height of the rig's top stairwell landing.
    public static int top(int floors) {
        return (floors - 1) * FloorSlots.HEIGHT + FloorSlots.LEVEL_B;
    }

    // Height of the cap over the stairwell.
    public static int ceiling(int floors) {
        return top(floors) + HEADROOM + 1;
    }

    public static void build(ServerLevel level, BlockPos origin, int floors) {
        for (int turn = 0; turn < 4; turn++) {
            shell(level, origin, turn, ceiling(floors));
            fill(level, origin, turn, top(floors));
            for (int t = 0; t <= top(floors); t++) {
                int[] cell = RING[t % RING.length];
                int[] next = RING[(t + 1) % RING.length];
                Direction facing = Direction.getApproximateNearest(next[0] - cell[0], 0, next[1] - cell[1]);
                put(level, origin, turn, cell[0], t, cell[1], STEP.setValue(StairBlock.FACING, facing));
            }
            for (int t = FloorSlots.LEVEL_B; t <= top(floors); t += FloorSlots.LEVEL_B) {
                doorway(level, origin, turn, t);
            }
        }
    }

    private static void shell(ServerLevel level, BlockPos origin, int turn, int ceiling) {
        for (int x = MIN; x <= MAX; x++) {
            for (int z = MIN; z <= MAX; z++) {
                boolean edge = x == MIN || x == MAX || z == MIN || z == MAX;
                for (int y = 0; y <= ceiling; y++) {
                    if (edge || y == 0 || y == ceiling) {
                        put(level, origin, turn, x, y, z, WALL);
                    }
                }
            }
        }
    }

    private static void fill(ServerLevel level, BlockPos origin, int turn, int top) {
        for (int x = MIN + 1; x < MAX; x++) {
            for (int z = MIN + 1; z < MAX; z++) {
                boolean ring = x >= RING_MIN && x <= RING_MAX && z >= RING_MIN && z <= RING_MAX
                    && (x == RING_MIN || x == RING_MAX || z == RING_MIN || z == RING_MAX);
                for (int y = 0; y <= top && !ring; y++) {
                    put(level, origin, turn, x, y, z, WALL);
                }
            }
        }
    }

    private static void doorway(ServerLevel level, BlockPos origin, int turn, int y) {
        for (int z = DOOR_Z - 1; z <= DOOR_Z + 1; z++) {
            for (int x = DOOR_X - 2; x < DOOR_X; x++) {
                put(level, origin, turn, x, y, z, WALL);
            }
            for (int dy = 1; dy <= HEADROOM; dy++) {
                put(level, origin, turn, DOOR_X, y + dy, z, AIR);
                for (int x = DOOR_X - 2; x < DOOR_X; x++) {
                    put(level, origin, turn, x, y + dy, z, AIR);
                }
            }
        }
    }

    private static void put(
        ServerLevel level,
        BlockPos origin,
        int turn,
        int x,
        int y,
        int z,
        BlockState state
    ) {
        BlockPos pos = new BlockPos(x, y, z);
        for (int i = 0; i < turn; i++) {
            pos = FloorSlots.rotate(pos);
        }
        level.setBlock(origin.offset(pos), state.rotate(Rotation.values()[turn]), RigPlacer.FLAGS);
    }
}
