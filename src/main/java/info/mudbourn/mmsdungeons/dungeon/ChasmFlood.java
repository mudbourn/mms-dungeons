package info.mudbourn.mmsdungeons.dungeon;

import info.mudbourn.mmsdungeons.MmsDungeons;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;

// Fills the open space of a chunk's Abyssal Chasm with water, sealing it in stone where it meets open space outside the chasm or a labyrinth.
public final class ChasmFlood {

    private static final ResourceKey<Biome> CHASM = ResourceKey.create(Registries.BIOME, Identifier.fromNamespaceAndPath("alexscaves", "abyssal_chasm"));
    private static final Direction[] SIDES = {Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST, Direction.DOWN};

    private ChasmFlood() {
    }

    public static void flood(WorldGenLevel level, ChunkAccess chunk, StructureManager structures) {
        LevelChunkSection[] sections = chunk.getSections();
        BoxIndex ours = null;
        int baseX = chunk.getPos().getMinBlockX();
        int baseZ = chunk.getPos().getMinBlockZ();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos next = new BlockPos.MutableBlockPos();
        for (int index = 0; index < sections.length; index++) {
            if (!sections[index].getBiomes().maybeHas(biome -> biome.is(CHASM))) {
                continue;
            }
            if (ours == null) {
                ours = ours(level, chunk, structures);
            }
            int minY = chunk.getSectionYFromSectionIndex(index) << 4;
            for (int y = minY; y < minY + 16; y++) {
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        pos.set(baseX + x, y, baseZ + z);
                        if (!floods(level, chunk, ours, pos)) {
                            continue;
                        }
                        boolean sealed = false;
                        for (Direction side : SIDES) {
                            next.setWithOffset(pos, side);
                            if (open(level, chunk, next) && !floods(level, chunk, ours, next)) {
                                sealed = true;
                                break;
                            }
                        }
                        chunk.setBlockState(pos, (sealed ? Blocks.STONE : Blocks.WATER).defaultBlockState(), 0);
                    }
                }
            }
        }
    }

    // Open space in the chasm and outside our structures.
    private static boolean floods(WorldGenLevel level, ChunkAccess chunk, BoxIndex ours, BlockPos pos) {
        return state(level, chunk, pos).isAir() && chasm(level, chunk, pos) && !ours.contains(pos.getX(), pos.getY(), pos.getZ());
    }

    // Space water would run into.
    private static boolean open(WorldGenLevel level, ChunkAccess chunk, BlockPos pos) {
        BlockState state = state(level, chunk, pos);
        return state.isAir() || state.canBeReplaced() && state.getFluidState().isEmpty();
    }

    private static BlockState state(WorldGenLevel level, ChunkAccess chunk, BlockPos pos) {
        return inside(chunk, pos) ? chunk.getBlockState(pos) : level.getBlockState(pos);
    }

    private static boolean chasm(WorldGenLevel level, ChunkAccess chunk, BlockPos pos) {
        if (level.isOutsideBuildHeight(pos.getY())) {
            return false;
        }
        Holder<Biome> biome = inside(chunk, pos)
            ? chunk.getNoiseBiome(QuartPos.fromBlock(pos.getX()), QuartPos.fromBlock(pos.getY()), QuartPos.fromBlock(pos.getZ()))
            : level.getBiome(pos);
        return biome.is(CHASM);
    }

    private static boolean inside(ChunkAccess chunk, BlockPos pos) {
        return pos.getX() >> 4 == chunk.getPos().x() && pos.getZ() >> 4 == chunk.getPos().z();
    }

    // The piece boxes of this mod's structures that reach the chunk.
    private static BoxIndex ours(WorldGenLevel level, ChunkAccess chunk, StructureManager structures) {
        Registry<Structure> registry = level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
        List<BoundingBox> boxes = new ArrayList<>();
        structures.startsForStructure(chunk.getPos().x(), chunk.getPos().z(), structure -> {
            Identifier key = registry.getKey(structure);
            return key != null && key.getNamespace().equals(MmsDungeons.MOD_ID);
        }).forEach(start -> start.getPieces().forEach(piece -> boxes.add(piece.getBoundingBox().inflatedBy(1))));
        return new BoxIndex(boxes);
    }
}
