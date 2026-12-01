package info.mudbourn.mmsdungeons.dungeon.rigs;

import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

// The DDD core at the center of a rig and the generated landings on the floors above its doorways.
public final class RigCore {

    public static final Identifier TEMPLATE = Identifier.fromNamespaceAndPath(
        "ddd",
        "dungeon/plains/cores/dungeon_core_plains_1"
    );

    private static final BlockState WALL = Blocks.STONE_BRICKS.defaultBlockState();
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final int TOWER = FloorSlots.TOWER;
    private static final int SHAFT = 2;
    private static final int PASSAGE = 1;
    private static final int HEADROOM = 4;
    private static final int[] FLOORS = {-2, -1, 0, 0, 0};
    private static final int ROOF = 46;

    private RigCore() {
    }

    // The levels above the core's own doorways that get a landing.
    public static List<Integer> landings(int floors) {
        return floors == 3 ? List.of(FloorSlots.HEIGHT, 2 * FloorSlots.HEIGHT) : List.of(FloorSlots.HEIGHT);
    }

    // Places the core with its base at the rig's bottom and swaps its jigsaw blocks for their final state.
    public static void place(ServerLevel level, BlockPos origin) {
        StructureTemplate template = level.getServer().getStructureTemplateManager().get(TEMPLATE).orElseThrow();
        BlockPos at = origin.offset(FloorSlots.CORE_MIN, 0, FloorSlots.CORE_MIN);
        StructurePlaceSettings settings = new StructurePlaceSettings().setIgnoreEntities(true);
        template.placeInWorld(level, at, at, settings, RandomSource.create(0), RigPlacer.FLAGS);
        List<BlockPos> jigsaws = template.getJigsaws(BlockPos.ZERO, Rotation.NONE).stream()
            .map(jigsaw -> jigsaw.pos())
            .toList();
        RigPlacer.resolveJoins(level, at, jigsaws);
    }

    // The core's footprint when placed at the rig's bottom.
    public static BoundingBox box(ServerLevel level) {
        Vec3i size = level.getServer().getStructureTemplateManager().get(TEMPLATE).orElseThrow().getSize();
        return new BoundingBox(
            FloorSlots.CORE_MIN,
            0,
            FloorSlots.CORE_MIN,
            FloorSlots.CORE_MIN + size.getX() - 1,
            size.getY() - 1,
            FloorSlots.CORE_MIN + size.getZ() - 1
        );
    }

    // The tower around a landing at the given level.
    public static BoundingBox landingBox(int y) {
        int center = FloorSlots.CORE_CENTER;
        int reach = FloorSlots.RESERVED_TOWER;
        return new BoundingBox(center - reach, y - 2, center - reach, center + reach, y + HEADROOM + 1, center + reach);
    }

    // A chamber over the shaft at the given level with a stepped doorway on every face.
    public static void landing(ServerLevel level, BlockPos origin, int y, Set<Direction> walled) {
        int center = FloorSlots.CORE_CENTER;
        for (int x = center - TOWER; x <= center + TOWER; x++) {
            for (int z = center - TOWER; z <= center + TOWER; z++) {
                for (int dy = -2; dy <= HEADROOM + 1; dy++) {
                    BlockPos pos = origin.offset(x, y + dy, z);
                    if (level.getBlockState(pos).isAir()) {
                        level.setBlock(pos, WALL, RigPlacer.FLAGS);
                    }
                }
            }
        }
        for (int x = center - SHAFT; x <= center + SHAFT; x++) {
            for (int z = center - SHAFT; z <= center + SHAFT; z++) {
                set(level, origin.offset(x, y - 2, z), WALL);
                for (int dy = -1; dy <= HEADROOM; dy++) {
                    set(level, origin.offset(x, y + dy, z), AIR);
                }
                set(level, origin.offset(x, y + HEADROOM + 1, z), WALL);
            }
        }
        for (Direction face : Direction.Plane.HORIZONTAL) {
            doorway(level, origin.offset(center, y, center), face, walled.contains(face));
        }
    }

    // Fills each arm tip doorway the floor leaves unconnected.
    public static void wallTips(ServerLevel level, BlockPos origin, List<FloorSlots.Entry> entries) {
        for (FloorSlots.Entry entry : entries) {
            for (int dy = 1; dy <= 3; dy++) {
                set(level, origin.offset(entry.pos()).above(dy), WALL);
            }
        }
    }

    // Seals the core's top doorway and roof opening when no floor joins them.
    public static void sealRoof(ServerLevel level, BlockPos origin) {
        int center = FloorSlots.CORE_CENTER;
        for (int x = center - FloorSlots.RESERVED_TOWER; x <= center + FloorSlots.RESERVED_TOWER; x++) {
            for (int z = center - FloorSlots.RESERVED_TOWER; z <= center + FloorSlots.RESERVED_TOWER; z++) {
                for (int dy = 0; dy <= 1; dy++) {
                    BlockPos pos = origin.offset(x, ROOF + dy, z);
                    if (level.getBlockState(pos).isAir()) {
                        set(level, pos, WALL);
                    }
                }
            }
        }
    }

    private static void doorway(ServerLevel level, BlockPos middle, Direction face, boolean walled) {
        if (walled) {
            return;
        }
        BlockState step = Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, face);
        Direction side = face.getClockWise();
        for (int lateral = -PASSAGE; lateral <= PASSAGE; lateral++) {
            for (int i = 0; i < FLOORS.length; i++) {
                BlockPos column = middle.relative(face, SHAFT + 1 + i).relative(side, lateral);
                for (int dy = FLOORS[i] + 1; dy <= HEADROOM; dy++) {
                    set(level, column.above(dy), AIR);
                }
                set(level, column.above(FLOORS[i]), i == 1 || i == 2 ? step : WALL);
            }
        }
    }

    private static void set(ServerLevel level, BlockPos pos, BlockState state) {
        level.setBlock(pos, state, RigPlacer.FLAGS);
    }
}
