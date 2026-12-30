package info.mudbourn.mmsdungeons.dungeon;

import info.mudbourn.mmsdungeons.config.FeaturesConfig;
import java.util.OptionalLong;
import net.minecraft.util.Mth;

public final class NetherPatches {

    public static final int CELL = 32;
    public static final int MARGIN = 4;
    private static final int WARP_GRID = 8;
    private static final float WARP = 3.0f;
    private static final int SHARE_STEPS = 1 << 20;

    private NetherPatches() {
    }

    public static OptionalLong cell(
        int quartX,
        int quartZ,
        int leaders,
        int spacing
    ) {
        float x = quartX + warp(quartX, quartZ, 0x5F3759DFL) * WARP;
        float z = quartZ + warp(quartX, quartZ, 0x1B873593L) * WARP;
        int cellX = Mth.floor(x / CELL);
        int cellZ = Mth.floor(z / CELL);
        float inX = x - cellX * CELL;
        float inZ = z - cellZ * CELL;
        if (inX < MARGIN || inZ < MARGIN || inX >= CELL - MARGIN || inZ >= CELL - MARGIN) {
            return OptionalLong.empty();
        }
        long hash = hash(cellX, cellZ);
        if (!kept(hash) || yields(
            cellX,
            cellZ,
            hash,
            leaders,
            spacing
        )) {
            return OptionalLong.empty();
        }
        return OptionalLong.of(hash);
    }

    public static int leader(long hash, int leaders) {
        return (int) Math.floorMod(hash, (long) leaders);
    }

    private static boolean yields(
        int cellX,
        int cellZ,
        long hash,
        int leaders,
        int spacing
    ) {
        int leader = leader(hash, leaders);
        int reach = Mth.ceil((float) spacing / CELL);
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dz = -reach; dz <= reach; dz++) {
                if (dx == 0 && dz == 0 || (dx * dx + dz * dz) * CELL * CELL >= spacing * spacing) {
                    continue;
                }
                long other = hash(cellX + dx, cellZ + dz);
                if (kept(other) && leader(other, leaders) == leader && (other < hash || other == hash && (dx < 0 || dx == 0 && dz < 0))) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean kept(long hash) {
        return Math.floorMod(hash >>> 20, (long) SHARE_STEPS) < FeaturesConfig.get().netherPatchShare * SHARE_STEPS;
    }

    private static long hash(int cellX, int cellZ) {
        return mix(cellX * 0x9E3779B97F4A7C15L ^ cellZ * 0xC2B2AE3D27D4EB4FL ^ DungeonGeneration.current() * 0xD1B54A32D192ED03L);
    }

    private static float warp(int quartX, int quartZ, long salt) {
        int gx = Math.floorDiv(quartX, WARP_GRID);
        int gz = Math.floorDiv(quartZ, WARP_GRID);
        float fx = smooth((float) Math.floorMod(quartX, WARP_GRID) / WARP_GRID);
        float fz = smooth((float) Math.floorMod(quartZ, WARP_GRID) / WARP_GRID);
        float top = Mth.lerp(fx, lattice(gx, gz, salt), lattice(gx + 1, gz, salt));
        float bottom = Mth.lerp(fx, lattice(gx, gz + 1, salt), lattice(gx + 1, gz + 1, salt));
        return Mth.lerp(fz, top, bottom);
    }

    private static float lattice(int gx, int gz, long salt) {
        long hash = mix(gx * 0x9E3779B97F4A7C15L ^ gz * 0xC2B2AE3D27D4EB4FL ^ salt);
        return (hash >>> 40) / (float) (1 << 23) - 1.0f;
    }

    private static float smooth(float t) {
        return t * t * (3.0f - 2.0f * t);
    }

    private static long mix(long value) {
        value ^= value >>> 33;
        value *= 0xFF51AFD7ED558CCDL;
        value ^= value >>> 33;
        value *= 0xC4CEB9FE1A85EC53L;
        return value ^ value >>> 33;
    }
}
