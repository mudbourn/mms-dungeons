package info.mudbourn.mmsdungeons.dungeon;

import info.mudbourn.mmsdungeons.mixin.dungeon.GrowingPlantAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.GrowingPlantBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;

// Drops the faces of a chunk's vines that hang on air, and the vines left with no face. Growing plants such as cave
// vines and glowshroom vines that have lost what holds them are removed, top down, so a whole loose strand goes.
public final class LooseVines {

    private LooseVines() {
    }

    public static void clear(WorldGenLevel level, ChunkAccess chunk) {
        int baseX = chunk.getPos().getMinBlockX();
        int baseZ = chunk.getPos().getMinBlockZ();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        LevelChunkSection[] sections = chunk.getSections();
        for (int index = sections.length - 1; index >= 0; index--) {
            if (!sections[index].maybeHas(LooseVines::loose)) {
                continue;
            }
            int minY = chunk.getSectionYFromSectionIndex(index) << 4;
            for (int y = minY + 15; y >= minY; y--) {
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        pos.set(baseX + x, y, baseZ + z);
                        BlockState state = chunk.getBlockState(pos);
                        if (state.is(Blocks.VINE)) {
                            settle(level, pos.immutable(), state);
                        } else if (state.getBlock() instanceof GrowingPlantBlock && !state.canSurvive(level, pos)) {
                            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
                        }
                    }
                }
            }
        }
    }

    // The same check on a chunk alone, for a rebuilt chunk once its stashed Sanctuary is put back over new terrain.
    // A neighbour outside the chunk cannot be read, so it counts as holding.
    public static void clearAlone(ChunkAccess chunk) {
        int baseX = chunk.getPos().getMinBlockX();
        int baseZ = chunk.getPos().getMinBlockZ();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        LevelChunkSection[] sections = chunk.getSections();
        for (int index = sections.length - 1; index >= 0; index--) {
            if (!sections[index].maybeHas(LooseVines::loose)) {
                continue;
            }
            int minY = chunk.getSectionYFromSectionIndex(index) << 4;
            for (int y = minY + 15; y >= minY; y--) {
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        pos.set(baseX + x, y, baseZ + z);
                        BlockState state = chunk.getBlockState(pos);
                        if (state.is(Blocks.VINE)) {
                            settleAlone(chunk, pos.immutable(), state);
                        } else if (state.getBlock() instanceof GrowingPlantBlock && !heldAlone(chunk, pos.immutable(), state)) {
                            chunk.setBlockState(pos, Blocks.AIR.defaultBlockState(), 0);
                        }
                    }
                }
            }
        }
    }

    private static void settleAlone(ChunkAccess chunk, BlockPos pos, BlockState state) {
        BlockState above = chunk.getBlockState(pos.above());
        BlockState kept = state;
        boolean any = false;
        for (Direction face : VineBlock.PROPERTY_BY_DIRECTION.keySet()) {
            BooleanProperty property = VineBlock.getPropertyForFace(face);
            if (!state.getValue(property)) {
                continue;
            }
            BlockPos next = pos.relative(face);
            boolean held = !inside(chunk, next)
                || VineBlock.isAcceptableNeighbour(chunk, next, face)
                || face != Direction.UP && above.is(Blocks.VINE) && above.getValue(property);
            kept = kept.setValue(property, held);
            any |= held;
        }
        if (!any) {
            chunk.setBlockState(pos, Blocks.AIR.defaultBlockState(), 0);
        } else if (kept != state) {
            chunk.setBlockState(pos, kept, 0);
        }
    }

    private static boolean heldAlone(ChunkAccess chunk, BlockPos pos, BlockState state) {
        Direction growth = ((GrowingPlantAccessor) state.getBlock()).mmsDungeons$growthDirection();
        BlockPos base = pos.relative(growth.getOpposite());
        if (chunk.isOutsideBuildHeight(base.getY())) {
            return true;
        }
        BlockState support = chunk.getBlockState(base);
        return support.getBlock() instanceof GrowingPlantBlock || support.isFaceSturdy(chunk, base, growth);
    }

    private static boolean inside(ChunkAccess chunk, BlockPos pos) {
        return pos.getX() >> 4 == chunk.getPos().x() && pos.getZ() >> 4 == chunk.getPos().z()
            && !chunk.isOutsideBuildHeight(pos.getY());
    }

    private static boolean loose(BlockState state) {
        return state.is(Blocks.VINE) || state.getBlock() instanceof GrowingPlantBlock;
    }

    private static void settle(WorldGenLevel level, BlockPos pos, BlockState state) {
        BlockState above = level.getBlockState(pos.above());
        BlockState kept = state;
        boolean any = false;
        for (Direction face : VineBlock.PROPERTY_BY_DIRECTION.keySet()) {
            BooleanProperty property = VineBlock.getPropertyForFace(face);
            if (!state.getValue(property)) {
                continue;
            }
            boolean held = VineBlock.isAcceptableNeighbour(level, pos.relative(face), face)
                || face != Direction.UP && above.is(Blocks.VINE) && above.getValue(property);
            kept = kept.setValue(property, held);
            any |= held;
        }
        if (!any) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
        } else if (kept != state) {
            level.setBlock(pos, kept, 2);
        }
    }
}
