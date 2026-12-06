package info.mudbourn.mmsdungeons.dungeon;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;

public final class LabyrinthLights {

    private static final int GRID = 7;
    private static final int LEVEL = 5;
    private static final int HEAD = 2;
    private static final BlockState LIGHT = Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, LEVEL);

    private LabyrinthLights() {
    }

    public static void light(WorldGenLevel level, BoundingBox chunk, List<StructurePiece> pieces) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (StructurePiece piece : pieces) {
            if (piece instanceof DddEntranceTunnel) {
                continue;
            }
            BoundingBox box = piece.getBoundingBox();
            if (!box.intersects(chunk)) {
                continue;
            }
            int minX = Math.max(box.minX(), chunk.minX());
            int maxX = Math.min(box.maxX(), chunk.maxX());
            int minZ = Math.max(box.minZ(), chunk.minZ());
            int maxZ = Math.min(box.maxZ(), chunk.maxZ());
            int minY = Math.max(box.minY(), level.getMinY());
            int maxY = Math.min(box.maxY(), level.getMaxY() - 1) - HEAD;
            for (int x = minX; x <= maxX; x++) {
                if (Math.floorMod(x, GRID) != 0) {
                    continue;
                }
                for (int z = minZ; z <= maxZ; z++) {
                    if (Math.floorMod(z, GRID) != 0) {
                        continue;
                    }
                    for (int y = minY; y <= maxY; y++) {
                        if (level.getBlockState(pos.set(x, y, z)).isAir()
                            || !level.getBlockState(pos.set(x, y + 1, z)).isAir()
                            || !level.getBlockState(pos.set(x, y + HEAD, z)).isAir()) {
                            continue;
                        }
                        level.setBlock(pos, LIGHT, 2);
                        y += HEAD;
                    }
                }
            }
        }
    }
}
