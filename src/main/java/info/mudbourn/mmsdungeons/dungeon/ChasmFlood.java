package info.mudbourn.mmsdungeons.dungeon;

import info.mudbourn.mmsdungeons.MmsDungeons;
import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;

public final class ChasmFlood {

    // Constants //
        private static final ResourceKey<Biome> CHASM = ResourceKey.create(
            Registries.BIOME,
            Identifier.fromNamespaceAndPath(
                "alexscaves",
                "abyssal_chasm"
            )
        );

        private static final Identifier WALL = Identifier.fromNamespaceAndPath(
            "alexscaves",
            "abyssmarine"
        );

        private static final Direction[] SIDES = {
            Direction.NORTH,
            Direction.SOUTH,
            Direction.WEST,
            Direction.EAST,
            Direction.DOWN
        };

        private static final int RIM = 8;

        private static final int RIM_DIAGONAL = 6;

        private static final int RIM_VERTICAL = 6;

        private static final int FLOOR_MARGIN = 14;

        private static final double JITTER = 3.0;

        private static final double JITTER_SCALE = 0.06;
    // END Constants //

    private ChasmFlood() {
    }

    // Generation //
        public static void flood(WorldGenLevel level, ChunkAccess chunk, StructureManager structures) {
            LevelChunkSection[] sections = chunk.getSections();

            Shape shape = null;

            int baseX = chunk.getPos().getMinBlockX();

            int baseZ = chunk.getPos().getMinBlockZ();

            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

            BlockPos.MutableBlockPos next = new BlockPos.MutableBlockPos();

            for (int index = 0; index < sections.length; index++) {
                if (!sections[index].getBiomes().maybeHas(biome -> biome.is(CHASM))) {
                    continue;
                }

                if (shape == null) {
                    shape = new Shape(
                        level,
                        chunk,
                        ours(level, chunk, structures)
                    );
                }

                int minY = chunk.getSectionYFromSectionIndex(index) << 4;

                carve(shape, chunk, baseX, baseZ, minY, pos);

                line(shape, chunk, baseX, baseZ, minY, pos, next);

                fill(shape, chunk, baseX, baseZ, minY, pos, next);
            }
        }

        private static void carve(Shape shape, ChunkAccess chunk, int baseX, int baseZ, int minY, BlockPos.MutableBlockPos pos) {
            for (int y = minY; y < minY + 16; y++) {
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        pos.set(baseX + x, y, baseZ + z);

                        if (shape.carves(pos) && carvable(chunk.getBlockState(pos))) {
                            chunk.setBlockState(pos, Blocks.AIR.defaultBlockState(), 0);
                        }
                    }
                }
            }
        }

        private static void line(Shape shape, ChunkAccess chunk, int baseX, int baseZ, int minY, BlockPos.MutableBlockPos pos, BlockPos.MutableBlockPos next) {
            BlockState wall = shape.wall();

            for (int y = minY; y < minY + 16; y++) {
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        pos.set(baseX + x, y, baseZ + z);

                        if (shape.carves(pos) || !carvable(chunk.getBlockState(pos)) || !shape.chasm(pos)) {
                            continue;
                        }

                        for (Direction side : Direction.values()) {
                            next.setWithOffset(pos, side);

                            if (shape.carves(next)) {
                                chunk.setBlockState(pos, wall, 0);

                                break;
                            }
                        }
                    }
                }
            }
        }

        private static void fill(Shape shape, ChunkAccess chunk, int baseX, int baseZ, int minY, BlockPos.MutableBlockPos pos, BlockPos.MutableBlockPos next) {
            for (int y = minY; y < minY + 16; y++) {
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        pos.set(baseX + x, y, baseZ + z);

                        if (!shape.floods(pos)) {
                            continue;
                        }

                        boolean edge = false;

                        for (Direction side : SIDES) {
                            next.setWithOffset(pos, side);

                            if (shape.open(next) && !shape.floods(next)) {
                                edge = true;

                                break;
                            }
                        }

                        chunk.setBlockState(pos, Blocks.WATER.defaultBlockState(), 0);

                        if (edge) {
                            chunk.markPosForPostProcessing(pos);
                        }
                    }
                }
            }
        }

        private static boolean carvable(BlockState state) {
            return !state.isAir()
                && !state.is(Blocks.BEDROCK)
                && !state.hasBlockEntity()
                && state.getFluidState().isEmpty();
        }
    // END Generation //

    // Structures //
        private static BoxIndex ours(WorldGenLevel level, ChunkAccess chunk, StructureManager structures) {
            Registry<Structure> registry = level.registryAccess().lookupOrThrow(Registries.STRUCTURE);

            List<BoundingBox> boxes = new ArrayList<>();

            structures.startsForStructure(
                chunk.getPos().x(),
                chunk.getPos().z(),
                structure -> {
                    Identifier key = registry.getKey(structure);

                    return key != null && key.getNamespace().equals(MmsDungeons.MOD_ID);
                }
            ).forEach(start -> start.getPieces().forEach(piece -> boxes.add(piece.getBoundingBox().inflatedBy(1))));

            return new BoxIndex(boxes);
        }
    // END Structures //

    private static final class Shape {

        private final WorldGenLevel level;

        private final ChunkAccess chunk;

        private final BoxIndex ours;

        private final SimplexNoise noise;

        private final Long2ByteOpenHashMap interior = new Long2ByteOpenHashMap();

        private final BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();

        private Shape(WorldGenLevel level, ChunkAccess chunk, BoxIndex ours) {
            this.level = level;

            this.chunk = chunk;

            this.ours = ours;

            this.noise = new SimplexNoise(new LegacyRandomSource(level.getSeed()));
        }

        private BlockState wall() {
            Block block = BuiltInRegistries.BLOCK.getValue(WALL);

            return (block == Blocks.AIR ? Blocks.DEEPSLATE : block).defaultBlockState();
        }

        private boolean carves(BlockPos pos) {
            if (!inside(pos)
                || pos.getY() < level.getMinY() + FLOOR_MARGIN
                || RegionFloor.blocksCarving(pos.getX(), pos.getY(), pos.getZ())
                || ours.contains(pos.getX(), pos.getY(), pos.getZ())) {
                return false;
            }

            int x = (int) Math.floor(pos.getX() + JITTER * noise.get(
                pos.getX() * JITTER_SCALE,
                pos.getY() * JITTER_SCALE,
                pos.getZ() * JITTER_SCALE
            ));

            int y = (int) Math.floor(pos.getY() + JITTER * noise.get(
                pos.getX() * JITTER_SCALE + 100.0,
                pos.getY() * JITTER_SCALE,
                pos.getZ() * JITTER_SCALE
            ));

            int z = (int) Math.floor(pos.getZ() + JITTER * noise.get(
                pos.getX() * JITTER_SCALE,
                pos.getY() * JITTER_SCALE + 100.0,
                pos.getZ() * JITTER_SCALE
            ));

            return interior(x, y, z);
        }

        private boolean interior(int x, int y, int z) {
            long key = BlockPos.asLong(
                QuartPos.fromBlock(x),
                QuartPos.fromBlock(y),
                QuartPos.fromBlock(z)
            );

            byte known = interior.getOrDefault(key, (byte) -1);

            if (known >= 0) {
                return known == 1;
            }

            boolean result = chasmAt(x, y, z)
                && chasmAt(x + RIM, y, z)
                && chasmAt(x - RIM, y, z)
                && chasmAt(x, y, z + RIM)
                && chasmAt(x, y, z - RIM)
                && chasmAt(x + RIM_DIAGONAL, y, z + RIM_DIAGONAL)
                && chasmAt(x + RIM_DIAGONAL, y, z - RIM_DIAGONAL)
                && chasmAt(x - RIM_DIAGONAL, y, z + RIM_DIAGONAL)
                && chasmAt(x - RIM_DIAGONAL, y, z - RIM_DIAGONAL)
                && chasmAt(x, y + RIM_VERTICAL, z)
                && chasmAt(x, y - RIM_VERTICAL, z);

            interior.put(key, (byte) (result ? 1 : 0));

            return result;
        }

        private boolean chasmAt(int x, int y, int z) {
            probe.set(x, y, z);

            return chasm(probe);
        }

        private boolean floods(BlockPos pos) {
            BlockState state = state(pos);

            return (state.isAir() || state.getFluidState().is(FluidTags.LAVA))
                && chasm(pos)
                && !ours.contains(pos.getX(), pos.getY(), pos.getZ());
        }

        private boolean open(BlockPos pos) {
            BlockState state = state(pos);

            return state.isAir() || state.canBeReplaced() && state.getFluidState().isEmpty();
        }

        private BlockState state(BlockPos pos) {
            return inside(pos) ? chunk.getBlockState(pos) : level.getBlockState(pos);
        }

        private boolean chasm(BlockPos pos) {
            if (level.isOutsideBuildHeight(pos.getY())) {
                return false;
            }

            Holder<Biome> biome = inside(pos)
                ? chunk.getNoiseBiome(
                    QuartPos.fromBlock(pos.getX()),
                    QuartPos.fromBlock(pos.getY()),
                    QuartPos.fromBlock(pos.getZ())
                )
                : level.getBiome(pos);

            return biome.is(CHASM);
        }

        private boolean inside(BlockPos pos) {
            return pos.getX() >> 4 == chunk.getPos().x() && pos.getZ() >> 4 == chunk.getPos().z();
        }
    }
}
