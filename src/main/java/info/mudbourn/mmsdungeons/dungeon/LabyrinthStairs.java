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

// A 3 wide, 4 tall stairwell walled two blocks thick, floored and roofed in the labyrinth palettes, from a doorway of the upper Periculum labyrinth down to one of the lower, built by the structure that owns both ends. Its whole passage is carved through anything in the way.
public final class LabyrinthStairs extends StructurePiece {

    public static StructurePieceType TYPE;

    private static final int HEIGHT = 4;
    private static final int LANTERN_EVERY = 8;
    // How many blocks thick the stairwell's walls, floor and roof are.
    private static final int WALL = 2;

    private final long[] path;
    // The cells of a flight that joins this one, whose passage this one's walls leave open.
    private final long[] neighbour;
    private final int[] territory;
    private final int[] ruinBoxes;
    private final int upperPalette;
    private final int lowerPalette;
    // Whether each end's palette is a Periculum one, whose default block set is deepslate rather than stone.
    private final boolean upperPericulum;
    private final boolean lowerPericulum;
    private final int splitY;

    public LabyrinthStairs(
        List<BlockPos> path,
        List<BlockPos> neighbour,
        BoundingBox territory,
        List<BoundingBox> ruins,
        DddRuin.Level upperLevel,
        int upperPalette,
        DddRuin.Level lowerLevel,
        int lowerPalette,
        int splitY
    ) {
        super(TYPE, 0, boundsOf(path, territory));
        this.upperPalette = upperPalette;
        this.lowerPalette = lowerPalette;
        this.upperPericulum = upperLevel.periculum();
        this.lowerPericulum = lowerLevel.periculum();
        this.splitY = splitY;
        this.path = path.stream().mapToLong(BlockPos::asLong).toArray();
        this.neighbour = neighbour.stream().mapToLong(BlockPos::asLong).toArray();
        this.territory = pack(List.of(territory));
        this.ruinBoxes = pack(ruins.stream().filter(box -> box.intersects(this.boundingBox)).toList());
    }

    public LabyrinthStairs(CompoundTag tag) {
        super(TYPE, tag);
        this.path = tag.getLongArray("Path").orElse(new long[0]);
        this.neighbour = tag.getLongArray("Neighbour").orElse(new long[0]);
        this.territory = tag.getIntArray("Territory").orElse(new int[6]);
        this.ruinBoxes = tag.getIntArray("Ruins").orElse(new int[0]);
        this.upperPalette = tag.getIntOr("UpperPalette", 0);
        this.lowerPalette = tag.getIntOr("LowerPalette", 0);
        this.upperPericulum = tag.getBooleanOr("UpperPericulum", true);
        this.lowerPericulum = tag.getBooleanOr("LowerPericulum", true);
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
        BoundingBox grown = new BoundingBox(
            box.minX() - 1 - WALL,
            box.minY() - WALL,
            box.minZ() - 1 - WALL,
            box.maxX() + 1 + WALL,
            box.maxY() + HEIGHT - 1 + WALL,
            box.maxZ() + 1 + WALL
        );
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
        tag.putLongArray("Neighbour", this.neighbour);
        tag.putIntArray("Territory", this.territory);
        tag.putIntArray("Ruins", this.ruinBoxes);
        tag.putInt("UpperPalette", this.upperPalette);
        tag.putInt("LowerPalette", this.lowerPalette);
        tag.putBoolean("UpperPericulum", this.upperPericulum);
        tag.putBoolean("LowerPericulum", this.lowerPericulum);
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
        DddMaterial upper = LabyrinthPalette.material(this.upperPalette, this.upperPericulum);
        DddMaterial lower = LabyrinthPalette.material(this.lowerPalette, this.lowerPericulum);

        // Only path cells whose 3 by 3 cross section, plus its walls, reaches into this chunk.
        BoundingBox near = chunkBB.inflatedBy(1 + WALL);
        LongOpenHashSet interior = passage(this.path, near);
        LongOpenHashSet open = passage(this.neighbour, near);

        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (long packed : interior) {
            pos.set(packed);
            // The passage is carved through anything in its way, ruin walls included, so nothing seals it.
            if (chunkBB.isInside(pos) && own.isInside(pos)) {
                level.setBlock(pos, Blocks.CAVE_AIR.defaultBlockState(), 2);
            }
        }

        // Each wall layer is every block touching the layer inside it.
        LongOpenHashSet taken = new LongOpenHashSet(interior);
        LongOpenHashSet layer = interior;
        for (int depth = 0; depth < WALL; depth++) {
            LongOpenHashSet next = new LongOpenHashSet();
            for (long packed : layer) {
                pos.set(packed);
                for (Direction side : Direction.values()) {
                    long cell = pos.relative(side).asLong();
                    if (taken.add(cell)) {
                        next.add(cell);
                    }
                }
            }
            for (long packed : next) {
                pos.set(packed);
                if (!open.contains(packed) && writable(pos, chunkBB, own, ruins)) {
                    level.setBlock(pos, rubble(random, materialAt(pos.getY(), upper, lower)), 2);
                }
            }
            layer = next;
        }

        for (int i = 1; i < this.path.length; i++) {
            BlockPos from = BlockPos.of(this.path[i - 1]);
            BlockPos to = BlockPos.of(this.path[i]);
            if (from.getY() != to.getY()) {
                stairs(level, from, to, materialAt(Math.min(from.getY(), to.getY()), upper, lower), chunkBB, own, ruins);
            }
        }

        for (int i = LANTERN_EVERY / 2; i < this.path.length; i += LANTERN_EVERY) {
            BlockPos center = BlockPos.of(this.path[i]);
            BlockPos lamp = center.above(HEIGHT - 1);
            if (writable(lamp, chunkBB, own, ruins) && level.getBlockState(lamp).isAir()) {
                BlockState lantern = Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true);
                level.setBlock(lamp, materialAt(lamp.getY(), upper, lower).apply(lantern), 2);
            }
        }
    }

    // The 3 wide, 4 tall cells around each path cell near a chunk.
    private static LongOpenHashSet passage(long[] cells, BoundingBox near) {
        LongOpenHashSet out = new LongOpenHashSet();
        for (long packed : cells) {
            BlockPos center = BlockPos.of(packed);
            if (center.getX() < near.minX() || center.getX() > near.maxX() || center.getZ() < near.minZ() || center.getZ() > near.maxZ()) {
                continue;
            }
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    for (int dy = 0; dy < HEIGHT; dy++) {
                        out.add(BlockPos.asLong(center.getX() + dx, center.getY() + dy, center.getZ() + dz));
                    }
                }
            }
        }
        return out;
    }

    private DddMaterial materialAt(int y, DddMaterial upper, DddMaterial lower) {
        return y >= this.splitY ? upper : lower;
    }

    // A wall block worn harder than the entrance tunnels: cracked, mossy and patched with cobble.
    private static BlockState rubble(RandomSource random, DddMaterial material) {
        int roll = random.nextInt(100);
        if (roll < 30) {
            return material.apply(Blocks.CRACKED_STONE_BRICKS.defaultBlockState());
        }
        if (roll < 45) {
            return material.apply(Blocks.MOSSY_STONE_BRICKS.defaultBlockState());
        }
        if (roll < 55) {
            return material.apply(Blocks.COBBLESTONE.defaultBlockState());
        }
        if (roll < 60) {
            return material.apply(Blocks.MOSSY_COBBLESTONE.defaultBlockState());
        }
        return material.apply(Blocks.STONE_BRICKS.defaultBlockState());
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
