package info.mudbourn.mmsdungeons.skyisland;

import com.google.common.collect.MapMaker;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.XoroshiroRandomSource;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;

public final class IslandMap {

    public static final int GRID = 15_000;
    public static final int HALF = GRID / 2;
    public static final int CYLINDER_RADIUS = 72;
    public static final int CYLINDER_BOTTOM = 150;
    public static final int CYLINDER_TOP = 260;

    private static final int STEP = 128;
    private static final int REACH = 4000;
    private static final int RING = 96;
    private static final int EDGE_MARGIN = 200;
    private static final int START_SPREAD = 3000;
    private static final float SHORE = -0.5f;
    private static final long CELL_MIX_X = 0x9E3779B97F4A7C15L;
    private static final long CELL_MIX_Z = 0xC2B2AE3D27D4EB4FL;

    private static final Map<RandomState, IslandMap> BY_STATE = new MapMaker().weakKeys().makeMap();

    private static final Map<Climate.Sampler, IslandMap> BY_SAMPLER = new MapMaker().weakKeys().makeMap();

    private static final Map<Long, IslandMap> BY_SEED = new ConcurrentHashMap<>();

    private final long seed;

    private final Map<Long, Optional<BlockPos>> centres = new ConcurrentHashMap<>();

    private volatile Climate.Sampler sampler;

    private IslandMap(long seed) {
        this.seed = seed;
    }

    public static void bind(RandomState state, Climate.Sampler sampler) {
        IslandMap map = of(state);

        BY_SAMPLER.put(sampler, map);

        if (map.sampler == null) {
            map.sampler = sampler;
        }
    }

    public static IslandMap of(RandomState state) {
        return BY_STATE.computeIfAbsent(state, key -> new IslandMap(key.seed()));
    }

    public static IslandMap forStructures(RandomState state) {
        IslandMap map = of(state);

        BY_SEED.put(state.seed(), map);

        if (map.sampler == null) {
            map.sampler = state.createClimateSampler(SamplerContext.EMPTY_UNCACHED);
        }

        return map;
    }

    public static IslandMap forSampler(Climate.Sampler sampler) {
        return BY_SAMPLER.get(sampler);
    }

    public static IslandMap forSeed(long seed) {
        return BY_SEED.get(seed);
    }

    public static int cellOf(int block) {
        return Math.floorDiv(block + HALF, GRID);
    }

    public long seed() {
        return seed;
    }

    public Optional<BlockPos> centreAt(int blockX, int blockZ) {
        return centreAt(blockX, blockZ, sampler);
    }

    public Optional<BlockPos> centreAt(int blockX, int blockZ, Climate.Sampler with) {
        int cellX = cellOf(blockX);

        int cellZ = cellOf(blockZ);

        long key = BlockPos.asLong(cellX, 0, cellZ);

        Optional<BlockPos> known = centres.get(key);

        if (known != null) {
            return known;
        }

        if (with == null) {
            return Optional.empty();
        }

        return centres.computeIfAbsent(key, cell -> Optional.ofNullable(search(cellX, cellZ, with)));
    }

    private BlockPos search(int cellX, int cellZ, Climate.Sampler with) {
        int originX = cellX * GRID;

        int originZ = cellZ * GRID;

        int startX = originX;

        int startZ = originZ;

        if (cellX != 0 || cellZ != 0) {
            RandomSource random = new XoroshiroRandomSource(seed ^ (cellX * CELL_MIX_X) ^ (cellZ * CELL_MIX_Z));

            startX += random.nextIntBetweenInclusive(-START_SPREAD, START_SPREAD);

            startZ += random.nextIntBetweenInclusive(-START_SPREAD, START_SPREAD);
        }

        for (int ring = 0; ring * STEP <= REACH; ring++) {
            int reach = ring * STEP;

            for (int dx = -reach; dx <= reach; dx += STEP) {
                for (int dz = -reach; dz <= reach; dz += STEP) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != reach) {
                        continue;
                    }

                    int x = startX + dx;

                    int z = startZ + dz;

                    if (Math.abs(x - originX) > HALF - EDGE_MARGIN || Math.abs(z - originZ) > HALF - EDGE_MARGIN) {
                        continue;
                    }

                    if (isOcean(with, x, z)) {
                        return new BlockPos(x, 0, z);
                    }
                }
            }
        }

        return null;
    }

    private static boolean isOcean(Climate.Sampler with, int x, int z) {
        if (with.continentalness().sampleValue(x, 0, z) >= SHORE) {
            return false;
        }

        for (int i = 0; i < 8; i++) {
            double angle = i * Math.PI / 4;

            int ringX = x + Mth.floor(Math.cos(angle) * RING);

            int ringZ = z + Mth.floor(Math.sin(angle) * RING);

            if (with.continentalness().sampleValue(ringX, 0, ringZ) >= SHORE) {
                return false;
            }
        }

        return true;
    }
}
