package info.mudbourn.mmsdungeons.dungeon;

import com.github.alexmodguy.alexscaves.server.config.BiomeGenerationConfig;

public final class PericulumBiomes {

    public static final double LENIENCY = 0.5;

    private static final int OUTSIDE = -1;
    private static final int PERICULUM = 2;
    private static final ThreadLocal<Integer> REGION = ThreadLocal.withInitial(() -> OUTSIDE);

    private PericulumBiomes() {
    }

    public static void enter(int region) {
        REGION.set(region);
    }

    public static void leave() {
        REGION.set(OUTSIDE);
    }

    public static boolean sampling() {
        return REGION.get() >= PERICULUM;
    }

    public static boolean inDungeon() {
        return REGION.get() != OUTSIDE;
    }

    public static MythicalGrowth growth() {
        return MythicalGrowth.at(REGION.get());
    }

    public static int shift(int biome, int cellX, int cellZ) {
        int count = BiomeGenerationConfig.getBiomeCount();
        if (count < 2) {
            return biome;
        }
        int mix = (cellX * 73856093) ^ (cellZ * 19349663) ^ 0x5BD1E995 ^ DungeonGeneration.current() * 0x2545F491;
        mix ^= mix >>> 15;
        return Math.floorMod(biome + 1 + Math.floorMod(mix, count - 1), count);
    }
}
