package info.mudbourn.mmsdungeons.dungeon;

import net.minecraft.util.Mth;

// How many hostile mobs the dungeon brings at a height, against a plain cave: 0.75 at the Sanctuary roof, rising
// evenly to 1.5 at the Periculum floor.
public final class DepthSpawns {

    private static final int ROOF_Y = 156;
    private static final int FLOOR_Y = -128;
    private static final float AT_ROOF = 0.75f;
    private static final float AT_FLOOR = 1.5f;

    private DepthSpawns() {
    }

    public static float multiplier(int y) {
        float depth = Mth.clamp((float) (ROOF_Y - y) / (ROOF_Y - FLOOR_Y), 0.0f, 1.0f);
        return Mth.lerp(depth, AT_ROOF, AT_FLOOR);
    }
}
