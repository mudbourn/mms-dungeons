package info.mudbourn.mmsdungeons.dungeon.rigs;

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
    public static final int CORE_SIZE = 35;
    public static final int STAIR_SIZE = 9;
    public static final int CORE_CENTER = SIZE / 2 - 1;
    public static final int TOWER = 6;
    public static final int RESERVED_TOWER = 7;
    public static final int CORE_MIN = CORE_CENTER - CORE_SIZE / 2;
    public static final int STAIR_MIN = 24;
    public static final int STAIR_CENTER = STAIR_MIN + STAIR_SIZE / 2;

    private static final int CORE_MAX = CORE_MIN + CORE_SIZE - 1;
    private static final int STAIR_MAX = STAIR_MIN + STAIR_SIZE - 1;

    public record Entry(BlockPos pos, Direction facing) {
    }

    private FloorSlots() {
    }

    // The core column and the four stairwell columns, full height; only the tower above the ground floor.
    public static List<BoundingBox> reserved(boolean ground) {
        List<BoundingBox> boxes = new ArrayList<>();
        boxes.add(ground ? core() : tower());
        BlockPos low = new BlockPos(STAIR_MIN, 0, STAIR_MIN);
        BlockPos high = new BlockPos(STAIR_MAX, TOP_MAX_Y, STAIR_MAX);
        for (int turn = 0; turn < 4; turn++) {
            boxes.add(BoundingBox.fromCorners(low, high));
            low = rotate(low);
            high = rotate(high);
        }
        return boxes;
    }

    public static BoundingBox tower() {
        return new BoundingBox(
            CORE_CENTER - RESERVED_TOWER,
            0,
            CORE_CENTER - RESERVED_TOWER,
            CORE_CENTER + RESERVED_TOWER,
            TOP_MAX_Y,
            CORE_CENTER + RESERVED_TOWER
        );
    }

    public static BoundingBox core() {
        return new BoundingBox(CORE_MIN, 0, CORE_MIN, CORE_MAX, TOP_MAX_Y, CORE_MAX);
    }

    // The doorways a floor grows from: core and stairwell level B on the ground floor, stairwells and landing above.
    public static List<Entry> entries(boolean ground) {
        List<Entry> entries = new ArrayList<>();
        if (ground) {
            entries.addAll(coreEntries());
        }
        entries.addAll(stairEntries(!ground));
        if (!ground) {
            entries.addAll(landingEntries());
        }
        return entries;
    }

    // The stairwell doorways every floor must connect to.
    public static List<Entry> required(boolean ground) {
        return stairEntries(!ground);
    }

    // The four doorways on the core tower's faces at a floor's level A above the ground floor.
    public static List<Entry> landingEntries() {
        return List.of(
            new Entry(new BlockPos(CORE_CENTER - RESERVED_TOWER, 0, CORE_CENTER), Direction.WEST),
            new Entry(new BlockPos(CORE_CENTER, 0, CORE_CENTER - RESERVED_TOWER), Direction.NORTH),
            new Entry(new BlockPos(CORE_CENTER + RESERVED_TOWER, 0, CORE_CENTER), Direction.EAST),
            new Entry(new BlockPos(CORE_CENTER, 0, CORE_CENTER + RESERVED_TOWER), Direction.SOUTH)
        );
    }

    // The four stairwell doorways at level B, and at level A when asked.
    public static List<Entry> stairEntries(boolean levelA) {
        List<Entry> entries = new ArrayList<>();
        for (int y : levelA ? new int[] {0, LEVEL_B} : new int[] {LEVEL_B}) {
            BlockPos pos = new BlockPos(STAIR_MAX, y, STAIR_CENTER);
            Direction facing = Direction.EAST;
            for (int turn = 0; turn < 4; turn++) {
                entries.add(new Entry(pos, facing));
                pos = rotate(pos);
                facing = facing.getClockWise();
            }
        }
        return entries;
    }

    // The four core doorways at level A, on the arm tips.
    public static List<Entry> coreEntries() {
        return List.of(
            new Entry(new BlockPos(CORE_MIN, 0, CORE_CENTER), Direction.WEST),
            new Entry(new BlockPos(CORE_CENTER, 0, CORE_MIN), Direction.NORTH),
            new Entry(new BlockPos(CORE_MAX, 0, CORE_CENTER), Direction.EAST),
            new Entry(new BlockPos(CORE_CENTER, 0, CORE_MAX), Direction.SOUTH)
        );
    }

    public static BlockPos rotate(BlockPos pos) {
        return new BlockPos(SIZE - 1 - pos.getZ(), pos.getY(), pos.getX());
    }
}
