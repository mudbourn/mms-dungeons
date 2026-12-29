package info.mudbourn.mmsdungeons.dungeon;

import net.minecraft.util.Mth;

public final class DepthSpawns {

    private static final int ROOF_Y = DungeonDimension.TOP;
    private static final int FLOOR_Y = DungeonDimension.BOTTOM;
    private static final float AT_ROOF = 0.75F;
    private static final float AT_FLOOR = 1.5F;

    private DepthSpawns() {
    }

    public static float multiplier(int y) {
        if (y <= DungeonDimension.LOWEST_TOP) {
            return AT_FLOOR;
        }

        float depth = Mth.clamp(
            (float) (ROOF_Y - y) / (ROOF_Y - FLOOR_Y),
            0.0F,
            1.0F
        );

        return Mth.lerp(
            depth,
            AT_ROOF,
            AT_FLOOR
        );
    }
}
