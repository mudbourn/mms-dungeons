package info.mudbourn.mmsdungeons.skyisland;

import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

public final class SkyIslands {

    private static final int PORTAL_REACH = 2;

    private SkyIslands() {
    }

    public static void register() {
        SkyBlocks.register();

        SkyIslandPiece.register();

        SkyIslandStructure.register();

        SkyIslandPlacement.register();
    }

    public static boolean isPortal(MinecraftServer server, GlobalPos portal) {
        if (!Level.OVERWORLD.equals(portal.dimension())) {
            return false;
        }

        ServerLevel level = server.getLevel(Level.OVERWORLD);

        if (level == null) {
            return false;
        }

        BlockPos pos = portal.pos();

        if (pos.getY() < IslandMap.CYLINDER_BOTTOM || pos.getY() > IslandMap.CYLINDER_TOP) {
            return false;
        }

        Optional<BlockPos> centre = IslandMap.forStructures(level.getChunkSource().randomState()).centreAt(pos.getX(), pos.getZ());

        return centre.isPresent()
            && Math.abs(centre.get().getX() - pos.getX()) <= PORTAL_REACH
            && Math.abs(centre.get().getZ() - pos.getZ()) <= PORTAL_REACH;
    }
}
