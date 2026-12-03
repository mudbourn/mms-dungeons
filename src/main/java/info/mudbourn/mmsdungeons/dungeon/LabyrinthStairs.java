package info.mudbourn.mmsdungeons.dungeon;

import info.mudbourn.mmsdungeons.MmsDungeons;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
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
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;

// A 3 wide, 4 tall stairwell walled, floored and roofed in the labyrinth palettes, from a doorway of the upper Periculum labyrinth down to one of the lower, built by the structure that owns both ends. Each doorway is cut to the stairwell's full width.
public final class LabyrinthStairs extends StructurePiece {

    public static StructurePieceType TYPE;

    private static final int HEIGHT = 4;
    private static final int LANTERN_EVERY = 10;

    private final long[] path;
    private final int[] territory;
    private final int[] ruinBoxes;
    private final int upperPalette;
    private final int lowerPalette;
    private final int splitY;

    public LabyrinthStairs(List<BlockPos> path, BoundingBox territory, List<BoundingBox> ruins, int upperPalette, int lowerPalette, int splitY) {
        super(TYPE, 0, boundsOf(path, territory));
        this.upperPalette = upperPalette;
        this.lowerPalette = lowerPalette;
        this.splitY = splitY;
        this.path = path.stream().mapToLong(BlockPos::asLong).toArray();
        this.territory = pack(List.of(territory));
        this.ruinBoxes = pack(ruins.stream().filter(box -> box.intersects(this.boundingBox)).toList());
    }

    public LabyrinthStairs(CompoundTag tag) {
        super(TYPE, tag);
        this.path = tag.getLongArray("Path").orElse(new long[0]);
        this.territory = tag.getIntArray("Territory").orElse(new int[6]);
        this.ruinBoxes = tag.getIntArray("Ruins").orElse(new int[0]);
        this.upperPalette = tag.getIntOr("UpperPalette", 0);
        this.lowerPalette = tag.getIntOr("LowerPalette", 0);
        this.splitY = tag.getIntOr("SplitY", 0);
    }

    public static void register() {
        TYPE = Registry.register(
            BuiltInRegistries.STRUCTURE_PIECE,
            MmsDungeons.id("labyrinth_corridor"),
            (StructurePieceType.ContextlessType) LabyrinthStairs::new
        );
    }

    private static BoundingBox boundsOf(List<BlockPos> path, BoundingBox territory) {
        BoundingBox box = BoundingBox.encapsulatingPositions(path).orElseThrow();
        BoundingBox grown = new BoundingBox(box.minX() - 2, box.minY() - 1, box.minZ() - 2, box.maxX() + 2, box.maxY() + HEIGHT, box.maxZ() + 2);
        return new BoundingBox(
            Math.max(grown.minX(), territory.minX()),
            Math.max(grown.minY(), territory.minY()),
            Math.max(grown.minZ(), territory.minZ()),
            Math.min(grown.maxX(), territory.maxX()),
            Math.min(grown.maxY(), territory.maxY()),
            Math.min(grown.maxZ(), territory.maxZ())
        );
    }

    private static int[] pack(List<BoundingBox> boxes) {
        int[] out = new int[boxes.size() * 6];
        for (int i = 0; i < boxes.size(); i++) {
            BoundingBox box = boxes.get(i);
            int[] values = {box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ()};
            System.arraycopy(values, 0, out, i * 6, 6);
        }
        return out;
    }

    private static List<BoundingBox> unpack(int[] values) {
        List<BoundingBox> boxes = new ArrayList<>();
        for (int i = 0; i + 5 < values.length; i += 6) {
            boxes.add(new BoundingBox(values[i], values[i + 1], values[i + 2], values[i + 3], values[i + 4], values[i + 5]));
        }
        return boxes;
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putLongArray("Path", this.path);
        tag.putIntArray("Territory", this.territory);
        tag.putIntArray("Ruins", this.ruinBoxes);
        tag.putInt("UpperPalette", this.upperPalette);
        tag.putInt("LowerPalette", this.lowerPalette);
        tag.putInt("SplitY", this.splitY);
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
        BoundingBox own = unpack(this.territory).get(0);
        BoxIndex ruins = new BoxIndex(unpack(this.ruinBoxes));
        DddMaterial upper = LabyrinthPalette.material(this.upperPalette, true);
        DddMaterial lower = LabyrinthPalette.material(this.lowerPalette, true);

        LongOpenHashSet interior = new LongOpenHashSet();
        // The doorway cells at both ends, opened to the stairwell's full width even through the ruin's own wall.
        LongOpenHashSet openings = new LongOpenHashSet();
        // Only path cells whose 3 by 3 cross section, plus its wall, reaches into this chunk.
        BoundingBox near = chunkBB.inflatedBy(2);
        for (int i = 0; i < this.path.length; i++) {
            BlockPos center = BlockPos.of(this.path[i]);
            if (center.getX() < near.minX() || center.getX() > near.maxX() || center.getZ() < near.minZ() || center.getZ() > near.maxZ()) {
                continue;
            }
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    for (int dy = 0; dy < HEIGHT; dy++) {
                        long cell = BlockPos.asLong(center.getX() + dx, center.getY() + dy, center.getZ() + dz);
                        interior.add(cell);
                        if (i == 0 || i == this.path.length - 1) {
                            openings.add(cell);
                        }
                    }
                }
            }
        }

        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (long packed : interior) {
            pos.set(packed);
            boolean opening = openings.contains(packed) && chunkBB.isInside(pos) && own.isInside(pos);
            if (opening || writable(pos, chunkBB, own, ruins)) {
                level.setBlock(pos, Blocks.CAVE_AIR.defaultBlockState(), 2);
            }
            for (Direction side : Direction.values()) {
                BlockPos next = pos.relative(side);
                if (!interior.contains(next.asLong()) && writable(next, chunkBB, own, ruins)) {
                    level.setBlock(next, materialAt(next.getY(), upper, lower).apply(Blocks.STONE_BRICKS.defaultBlockState()), 2);
                }
            }
        }

        for (int i = 1; i < this.path.length; i++) {
            BlockPos from = BlockPos.of(this.path[i - 1]);
            BlockPos to = BlockPos.of(this.path[i]);
            if (from.getY() != to.getY()) {
                stairs(level, from, to, materialAt(Math.min(from.getY(), to.getY()), upper, lower), chunkBB, own, ruins);
            }
        }

        for (int i = LANTERN_EVERY / 2; i + 1 < this.path.length; i += LANTERN_EVERY) {
            BlockPos center = BlockPos.of(this.path[i]);
            if (center.getY() != BlockPos.of(this.path[i + 1]).getY() || center.getY() != BlockPos.of(this.path[i - 1]).getY()) {
                continue;
            }
            BlockPos lamp = center.above(HEIGHT - 1);
            if (writable(lamp, chunkBB, own, ruins) && level.getBlockState(lamp).isAir()) {
                BlockState lantern = Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true);
                level.setBlock(lamp, materialAt(lamp.getY(), upper, lower).apply(lantern), 2);
            }
        }
    }

    private DddMaterial materialAt(int y, DddMaterial upper, DddMaterial lower) {
        return y >= this.splitY ? upper : lower;
    }

    private static boolean writable(BlockPos pos, BoundingBox chunkBB, BoundingBox own, BoxIndex ruins) {
        return chunkBB.isInside(pos) && own.isInside(pos) && !ruins.contains(pos.getX(), pos.getY(), pos.getZ());
    }

    // A row of stairs across the stairwell on the upper step's floor, climbing toward it.
    private static void stairs(
        WorldGenLevel level,
        BlockPos from,
        BlockPos to,
        DddMaterial material,
        BoundingBox chunkBB,
        BoundingBox own,
        BoxIndex ruins
    ) {
        BlockPos low = from.getY() < to.getY() ? from : to;
        BlockPos high = low == from ? to : from;
        Direction climb = Direction.getApproximateNearest(high.getX() - low.getX(), 0, high.getZ() - low.getZ());
        BlockState step = material.apply(Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, climb));
        Direction across = climb.getClockWise();
        for (int offset = -1; offset <= 1; offset++) {
            BlockPos pos = new BlockPos(high.getX(), low.getY(), high.getZ()).relative(across, offset);
            if (writable(pos, chunkBB, own, ruins)) {
                level.setBlock(pos, step, 2);
            }
        }
    }
}
