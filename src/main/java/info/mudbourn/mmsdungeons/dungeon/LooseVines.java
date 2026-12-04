package info.mudbourn.mmsdungeons.dungeon;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;

// Drops the faces of a chunk's vines that hang on air, and the vines left with no face.
public final class LooseVines {

    private LooseVines() {
    }

    public static void clear(WorldGenLevel level, ChunkAccess chunk) {
        int baseX = chunk.getPos().getMinBlockX();
        int baseZ = chunk.getPos().getMinBlockZ();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        LevelChunkSection[] sections = chunk.getSections();
        for (int index = sections.length - 1; index >= 0; index--) {
            if (!sections[index].maybeHas(state -> state.is(Blocks.VINE))) {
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
                        }
                    }
                }
            }
        }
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
