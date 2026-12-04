package info.mudbourn.mmsdungeons.dungeon;

import info.mudbourn.mmsdungeons.MmsDungeons;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;

// A palette-built hallway from a ruin doorway out through its stone shell, with flat runs and flights of stairs.
public final class DddEntranceTunnel extends StructurePiece {

    public static StructurePieceType TYPE;

    // Blocks from the floor to the ceiling, which is one more.
    private static final int HEIGHT = 4;
    private static final int LANTERN_EVERY = 8;
    private static final int PILLAR_EVERY = 6;
    // Columns at the doorway end and the mouth that stay plain.
    private static final int PLAIN_ENDS = 2;

    private final long[] path;
    private final Direction facing;
    private final int[] ruinBoxes;
    private final int palette;
    private final boolean periculum;

    public DddEntranceTunnel(List<BlockPos> path, Direction facing, List<BoundingBox> ruinBoxes, int palette, boolean periculum) {
        super(TYPE, 0, boundsOf(path));
        this.path = path.stream().mapToLong(BlockPos::asLong).toArray();
        this.facing = facing;
        this.palette = palette;
        this.periculum = periculum;
        List<BoundingBox> near = ruinBoxes.stream().filter(box -> box.intersects(this.boundingBox)).toList();
        this.ruinBoxes = new int[near.size() * 6];
        for (int i = 0; i < near.size(); i++) {
            BoundingBox box = near.get(i);
            int[] values = {box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ()};
            System.arraycopy(values, 0, this.ruinBoxes, i * 6, 6);
        }
    }

    public DddEntranceTunnel(CompoundTag tag) {
        super(TYPE, tag);
        this.path = tag.getLongArray("Path").orElse(new long[0]);
        this.facing = tag.getInt("Facing").map(Direction::from2DDataValue).orElseGet(() -> facingOf(this.path));
        this.ruinBoxes = tag.getIntArray("Ruins").orElse(new int[0]);
        this.palette = tag.getIntOr("Palette", 0);
        this.periculum = tag.getBooleanOr("Periculum", false);
    }

    public static void register() {
        TYPE = Registry.register(
            BuiltInRegistries.STRUCTURE_PIECE,
            MmsDungeons.id("ddd_entrance_tunnel"),
            (StructurePieceType.ContextlessType) DddEntranceTunnel::new
        );
    }

    private static Direction facingOf(long[] path) {
        if (path.length < 2) {
            return Direction.SOUTH;
        }
        BlockPos first = BlockPos.of(path[0]);
        BlockPos second = BlockPos.of(path[1]);
        return Direction.getApproximateNearest(second.getX() - first.getX(), 0, second.getZ() - first.getZ());
    }

    private static BoundingBox boundsOf(List<BlockPos> path) {
        BoundingBox box = BoundingBox.encapsulatingPositions(path).orElseThrow();
        return new BoundingBox(box.minX() - 2, box.minY(), box.minZ() - 2, box.maxX() + 2, box.maxY() + HEIGHT + 1, box.maxZ() + 2);
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putLongArray("Path", this.path);
        tag.putInt("Facing", this.facing.get2DDataValue());
        tag.putIntArray("Ruins", this.ruinBoxes);
        tag.putInt("Palette", this.palette);
        tag.putBoolean("Periculum", this.periculum);
    }

    @Override
    public void postProcess(
        WorldGenLevel level,
        StructureManager structureManager,
        ChunkGenerator generator,
        RandomSource random,
        BoundingBox chunkBB,
        ChunkPos chunkPos,
        BlockPos referencePos
    ) {
        List<BoundingBox> boxes = new ArrayList<>();
        for (int i = 0; i + 5 < this.ruinBoxes.length; i += 6) {
            boxes.add(new BoundingBox(
                this.ruinBoxes[i],
                this.ruinBoxes[i + 1],
                this.ruinBoxes[i + 2],
                this.ruinBoxes[i + 3],
                this.ruinBoxes[i + 4],
                this.ruinBoxes[i + 5]
            ));
        }
        BoxIndex ruins = new BoxIndex(boxes);
        DddMaterial material = LabyrinthPalette.material(this.palette, this.periculum);
        Direction across = this.facing.getClockWise();
        for (int i = 0; i < this.path.length; i++) {
            BlockPos floor = BlockPos.of(this.path[i]);
            if (!chunkBB.intersects(floor.getX() - 2, floor.getZ() - 2, floor.getX() + 2, floor.getZ() + 2)) {
                continue;
            }
            boolean flight = i + 1 < this.path.length && BlockPos.of(this.path[i + 1]).getY() < floor.getY();
            boolean plain = i < PLAIN_ENDS || i >= this.path.length - PLAIN_ENDS;
            for (int side = -2; side <= 2; side++) {
                BlockPos base = floor.relative(across, side);
                boolean wall = Math.abs(side) == 2;
                BlockPos ceiling = base.above(HEIGHT + 1);
                boolean roofed = writable(ceiling, chunkBB, ruins) && !level.getBlockState(ceiling).isAir();
                boolean cave = false;
                for (int dy = 1; dy <= HEIGHT; dy++) {
                    cave |= level.getBlockState(base.above(dy)).isAir();
                }
                column(level, random, material, base, wall, flight && !wall, chunkBB, ruins);
                if (roofed && !plain && !cave) {
                    feature(level, material, base, side, i, flight, across, chunkBB, ruins);
                }
            }
        }
    }

    // One cross-section cell column: floor, the wall or the carved interior, and the ceiling.
    private void column(
        WorldGenLevel level,
        RandomSource random,
        DddMaterial material,
        BlockPos base,
        boolean wall,
        boolean stairs,
        BoundingBox chunkBB,
        BoxIndex ruins
    ) {
        BlockState step = material.apply(Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, this.facing.getOpposite()));
        replace(level, base, stairs ? step : brick(random, material), chunkBB, ruins);
        for (int dy = 1; dy <= HEIGHT; dy++) {
            replace(level, base.above(dy), wall ? brick(random, material) : Blocks.CAVE_AIR.defaultBlockState(), chunkBB, ruins);
        }
        replace(level, base.above(HEIGHT + 1), brick(random, material), chunkBB, ruins);
    }

    // The trim course, wall columns and hanging lanterns of a roofed flat column.
    private void feature(
        WorldGenLevel level,
        DddMaterial material,
        BlockPos base,
        int side,
        int index,
        boolean flight,
        Direction across,
        BoundingBox chunkBB,
        BoxIndex ruins
    ) {
        if (flight) {
            return;
        }
        BlockPos top = base.above(HEIGHT);
        if (side == 0 && index % LANTERN_EVERY == LANTERN_EVERY / 2) {
            BlockState lantern = material.apply(Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
            put(level, top, lantern, chunkBB, ruins);
        } else if (Math.abs(side) == 1 && index % PILLAR_EVERY == 0 && (index / PILLAR_EVERY % 2 == 0) == (side < 0)) {
            for (int dy = 1; dy < HEIGHT; dy++) {
                put(level, base.above(dy), material.apply(Blocks.STONE_BRICK_WALL.defaultBlockState()), chunkBB, ruins);
            }
            put(level, top, material.apply(Blocks.STONE_BRICKS.defaultBlockState()), chunkBB, ruins);
        } else if (Math.abs(side) == 1 && index % 2 == 0) {
            Direction toWall = side < 0 ? across.getOpposite() : across;
            BlockState trim = material.apply(Blocks.STONE_BRICK_STAIRS.defaultBlockState())
                .setValue(StairBlock.FACING, toWall)
                .setValue(StairBlock.HALF, Half.TOP);
            put(level, top, trim, chunkBB, ruins);
        }
    }

    private static BlockState brick(RandomSource random, DddMaterial material) {
        int roll = random.nextInt(100);
        if (roll < 8) {
            return material.apply(Blocks.CRACKED_STONE_BRICKS.defaultBlockState());
        }
        return material.apply((roll < 14 ? Blocks.MOSSY_STONE_BRICKS : Blocks.STONE_BRICKS).defaultBlockState());
    }

    private static boolean writable(BlockPos pos, BoundingBox chunkBB, BoxIndex ruins) {
        return chunkBB.isInside(pos) && !ruins.contains(pos.getX(), pos.getY(), pos.getZ());
    }

    // Writes over rock only, leaving air as it is.
    private static void replace(WorldGenLevel level, BlockPos pos, BlockState state, BoundingBox chunkBB, BoxIndex ruins) {
        if (writable(pos, chunkBB, ruins) && !level.getBlockState(pos).isAir()) {
            level.setBlock(pos, state, 2);
        }
    }

    private static void put(WorldGenLevel level, BlockPos pos, BlockState state, BoundingBox chunkBB, BoxIndex ruins) {
        if (writable(pos, chunkBB, ruins)) {
            level.setBlock(pos, state, 2);
        }
    }
}
