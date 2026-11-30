package info.mudbourn.mmsdungeons.dungeon.floors;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

// Reserved slots and fixed entry doorways shared by every floor.
public final class FloorSlots {

    public static final int SIZE = 192;
    public static final int HEIGHT = 24;
    public static final int TOP_MAX_Y = 28;
    public static final int LEVEL_B = 12;
    public static final int CORE_SIZE = 38;
    public static final int STAIR_SIZE = 9;

    private static final int CORE_MIN = (SIZE - CORE_SIZE) / 2;
    private static final int CORE_CENTER = SIZE / 2 - 1;
    private static final int CORE_MAX = CORE_MIN + CORE_SIZE - 1;
    private static final int STAIR_MIN = 24;
    private static final int STAIR_MAX = STAIR_MIN + STAIR_SIZE - 1;
    private static final int STAIR_CENTER = STAIR_MIN + STAIR_SIZE / 2;

    public record Entry(BlockPos pos, Direction facing) {
    }

    private FloorSlots() {
    }

    // The core column and the four stairwell columns, full height.
    public static List<BoundingBox> reserved() {
        List<BoundingBox> boxes = new ArrayList<>();
        boxes.add(core());
        BlockPos low = new BlockPos(STAIR_MIN, 0, STAIR_MIN);
        BlockPos high = new BlockPos(STAIR_MAX, TOP_MAX_Y, STAIR_MAX);
        for (int turn = 0; turn < 4; turn++) {
            boxes.add(BoundingBox.fromCorners(low, high));
            low = rotate(low);
            high = rotate(high);
        }
        return boxes;
    }

    public static BoundingBox core() {
        return new BoundingBox(CORE_MIN, 0, CORE_MIN, CORE_MAX, TOP_MAX_Y, CORE_MAX);
    }

    // Four core doorways at level A, then one stairwell doorway per corner at level B.
    public static List<Entry> entries() {
        List<Entry> entries = new ArrayList<>();
        BlockPos core = new BlockPos(CORE_MIN, 0, CORE_CENTER);
        Direction coreFacing = Direction.WEST;
        for (int turn = 0; turn < 4; turn++) {
            entries.add(new Entry(core, coreFacing));
            core = rotate(core);
            coreFacing = coreFacing.getClockWise();
        }
        BlockPos pos = new BlockPos(STAIR_MAX, LEVEL_B, STAIR_CENTER);
        Direction facing = Direction.EAST;
        for (int turn = 0; turn < 4; turn++) {
            entries.add(new Entry(pos, facing));
            pos = rotate(pos);
            facing = facing.getClockWise();
        }
        return entries;
    }

    private static BlockPos rotate(BlockPos pos) {
        return new BlockPos(SIZE - 1 - pos.getZ(), pos.getY(), pos.getX());
    }
}
