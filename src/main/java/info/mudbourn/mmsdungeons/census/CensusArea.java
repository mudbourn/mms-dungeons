package info.mudbourn.mmsdungeons.census;

import info.mudbourn.mmsdungeons.dungeon.DungeonDimension;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;

public record CensusArea(
    ServerLevel level,
    int centerX,
    int centerZ,
    int size,
    int step
) {

    public record Band(
        String name,
        int minY,
        int maxY
    ) {}

    public static List<Band> bands(ServerLevel level) {
        if (!DungeonDimension.isDungeon(level)) {
            return List.of(new Band(
                "All heights",
                level.getMinY(),
                level.getMaxY()
            ));
        }

        return List.of(
            new Band(
                "Sanctuary",
                DungeonDimension.SANCTUARY_BOTTOM,
                level.getMaxY()
            ),
            new Band(
                "Deep",
                DungeonDimension.PERICULUM_TOP + 1,
                DungeonDimension.SANCTUARY_BOTTOM - 1
            ),
            new Band(
                "Periculum",
                DungeonDimension.MIDDLE_TOP + 1,
                DungeonDimension.PERICULUM_TOP
            ),
            new Band(
                "Zersetzung",
                DungeonDimension.LOWEST_TOP + 1,
                DungeonDimension.MIDDLE_TOP
            ),
            new Band(
                "Ifrit",
                level.getMinY(),
                DungeonDimension.LOWEST_TOP
            )
        );
    }

    static String name(Holder<?> holder) {
        return holder.unwrapKey()
            .map(key -> key.identifier().toString())
            .orElse("unregistered");
    }

    boolean hasOpenSurface() {
        return !level.dimensionType().hasCeiling() && !DungeonDimension.isDungeon(level);
    }

    int columns() {
        return size / step + 1;
    }

    int columnX(int index) {
        return centerX - size / 2 + index * step;
    }

    int columnZ(int index) {
        return centerZ - size / 2 + index * step;
    }

    int chunks() {
        return chunksAcross() * chunksAcross();
    }

    ChunkPos chunk(int index) {
        return new ChunkPos(
            ((centerX - size / 2) >> 4) + index / chunksAcross(),
            ((centerZ - size / 2) >> 4) + index % chunksAcross()
        );
    }

    private int chunksAcross() {
        return size >> 4;
    }

    String describe() {
        return level.dimension().identifier() + " around " + centerX + ", " + centerZ + ", size " + size + ", step " + step;
    }
}
