package info.mudbourn.mmsdungeons.dungeon;

import java.util.ArrayList;
import java.util.List;
import java.util.Collection;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import info.mudbourn.mmsdungeons.config.FeaturesConfig;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.CarverOutput;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;
import org.jspecify.annotations.Nullable;

public final class LabyrinthSites {

    public static final int SPACING = 640;
    public static final int FOOTPRINT_CHUNKS = 12;
    public static final int FOOTPRINT_BLOCKS = FOOTPRINT_CHUNKS * 16;

    private static final int HALF_CHUNKS = FOOTPRINT_CHUNKS / 2;
    private static final int REACH = 160;
    private static final double TAU = Math.PI * 2.0;

    private static final long SALT = 0x6C616279726E7468L;
    private static final long RING_SALT = 0x72696E6773L;
    private static final double CAVERN_CLEARANCE = 120.0;
    private static final int CAVERN_BOTTOM = -125;
    private static final int CAVERN_TOP = -80;

    private static final double EDGE_FADE = 20.0;
    private static final double EDGE_JITTER = 0.6;
    private static final SimplexNoise EDGE_NOISE = new SimplexNoise(RandomSource.create(SALT));

    private static final String ALEXS_CAVES = "alexscaves";
    private static final int MAX_CACHED = 8192;

    private static volatile long seed;
    private static volatile @Nullable BiomeSource biomes;
    private static volatile @Nullable RandomState randomState;
    private static volatile Map<Long, Integer> masks = new ConcurrentHashMap<>();
    private static volatile boolean ready;
    private static volatile Set<Long> anchored = Set.of();

    private static final long START_SALT = 0x7374617274L;
    private static final long KEEP_SALT = 0x6B656570L;
    private static final int START_JITTER = 2;

    private LabyrinthSites() {
    }

    public record Site(int ring, int index, int chunkX, int chunkZ) {

        public long key() {
            return (long) ring << 32 | index;
        }

        public int minX() {
            return (chunkX - HALF_CHUNKS) << 4;
        }

        public int minZ() {
            return (chunkZ - HALF_CHUNKS) << 4;
        }

        public int maxX() {
            return minX() + FOOTPRINT_BLOCKS - 1;
        }

        public int maxZ() {
            return minZ() + FOOTPRINT_BLOCKS - 1;
        }

        public int centerX() {
            return minX() + FOOTPRINT_BLOCKS / 2;
        }

        public int centerZ() {
            return minZ() + FOOTPRINT_BLOCKS / 2;
        }

        public boolean contains(int x, int z) {
            return x >= minX() && x <= maxX() && z >= minZ() && z <= maxZ();
        }
    }

    public static void register() {
        ServerLifecycleEvents.SERVER_STARTING.register(server -> {
            seed = server.getWorldGenSettings().options().seed();
            ready = false;
        });
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            ServerLevel dungeon = server.getLevel(DungeonDimension.LEVEL);
            biomes = dungeon == null ? null : dungeon.getChunkSource().getGenerator().getBiomeSource();
            randomState = dungeon == null ? null : dungeon.getChunkSource().randomState();
            masks = new ConcurrentHashMap<>();
            LabyrinthPalette.clearAllChoices();
            ready = true;
            anchor(PortalLinks.get(server).exits());
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            ready = false;
            anchored = Set.of();
            biomes = null;
            randomState = null;
        });
    }

    public static void reset() {
        masks = new ConcurrentHashMap<>();
        LabyrinthPalette.clearChoices();
    }

    public static void anchor(Collection<BlockPos> exits) {
        Set<Long> keys = new HashSet<>();
        for (BlockPos exit : exits) {
            Site site = siteAt(exit.getX(), exit.getZ());
            if (site != null) {
                keys.add(site.key());
            }
        }
        Set<Long> before = anchored;
        anchored = Set.copyOf(keys);
        for (long key : keys) {
            if (!before.contains(key)) {
                masks.remove(key);
            }
        }
    }

    public static boolean anchored(Site site) {
        return anchored.contains(site.key());
    }

    public static long seed() {
        return seed;
    }

    public static int sitesInRing(int ring) {
        return (int) Math.floor(TAU * ring);
    }

    private static double ringOffset(long worldSeed, int ring) {
        long h = mix(worldSeed ^ RING_SALT ^ mix(ring));
        return (h >>> 11) * 0x1.0p-53 * TAU;
    }

    private static Site siteOf(long worldSeed, int ring, int index) {
        if (ring == 0) {
            return new Site(0, 0, 0, 0);
        }
        double angle = ringOffset(worldSeed, ring) + TAU * index / sitesInRing(ring);
        double radius = (double) SPACING * ring;
        int x = (int) Math.round(radius * StrictMath.cos(angle));
        int z = (int) Math.round(radius * StrictMath.sin(angle));
        return new Site(ring, index, x >> 4, z >> 4);
    }

    public static @Nullable Site siteAt(long worldSeed, int x, int z) {
        double radius = Math.hypot(x, z);
        int ring = (int) Math.round(radius / SPACING);
        if (Math.abs(radius - (double) SPACING * ring) > REACH) {
            return null;
        }
        if (ring == 0) {
            Site center = siteOf(worldSeed, 0, 0);
            return center.contains(x, z) ? center : null;
        }
        int count = sitesInRing(ring);
        double slot = (StrictMath.atan2(z, x) - ringOffset(worldSeed, ring)) / (TAU / count);
        int first = (int) Math.floor(slot);
        for (int index = first; index <= first + 1; index++) {
            Site site = siteOf(worldSeed, ring, Math.floorMod(index, count));
            if (site.contains(x, z)) {
                return site;
            }
        }
        return null;
    }

    public static @Nullable Site siteAt(int x, int z) {
        return siteAt(seed, x, z);
    }

    public static Site nearest(long worldSeed, int x, int z) {
        int ring = (int) Math.round(Math.hypot(x, z) / SPACING);
        Site best = siteOf(worldSeed, 0, 0);
        double bestDistance = distanceSquared(best, x, z);
        for (int candidate = Math.max(1, ring - 1); candidate <= ring + 1; candidate++) {
            int count = sitesInRing(candidate);
            double slot = (StrictMath.atan2(z, x) - ringOffset(worldSeed, candidate)) / (TAU / count);
            int first = (int) Math.floor(slot);
            for (int index = first; index <= first + 1; index++) {
                Site site = siteOf(worldSeed, candidate, Math.floorMod(index, count));
                double distance = distanceSquared(site, x, z);
                if (distance < bestDistance) {
                    best = site;
                    bestDistance = distance;
                }
            }
        }
        return best;
    }

    private static double distanceSquared(Site site, int x, int z) {
        double dx = site.centerX() - x;
        double dz = site.centerZ() - z;
        return dx * dx + dz * dz;
    }

    public static List<Site> within(long worldSeed, Site site, double distance) {
        List<Site> found = new ArrayList<>();
        double reach = distance + REACH;
        double radius = Math.hypot(site.centerX(), site.centerZ());
        int from = Math.max(0, (int) Math.floor((radius - reach) / SPACING));
        int to = (int) Math.ceil((radius + reach) / SPACING);
        double heading = StrictMath.atan2(site.centerZ(), site.centerX());
        for (int ring = from; ring <= to; ring++) {
            if (ring == 0) {
                addIfNear(found, siteOf(worldSeed, 0, 0), site, distance);
                continue;
            }
            int count = sitesInRing(ring);
            double ringRadius = (double) SPACING * ring;
            double step = TAU / count;
            double offset = ringOffset(worldSeed, ring);
            double span = reach >= ringRadius || radius < 1.0 ? TAU : 2.0 * StrictMath.asin(reach / ringRadius);
            int first = (int) Math.floor((heading - span / 2.0 - offset) / step);
            int last = (int) Math.ceil((heading + span / 2.0 - offset) / step);
            int slots = Math.min(count, last - first + 1);
            for (int i = 0; i < slots; i++) {
                addIfNear(found, siteOf(worldSeed, ring, Math.floorMod(first + i, count)), site, distance);
            }
        }
        return found;
    }

    private static void addIfNear(List<Site> found, Site candidate, Site site, double distance) {
        if (candidate.key() != site.key() && distanceSquared(candidate, site.centerX(), site.centerZ()) <= distance * distance) {
            found.add(candidate);
        }
    }

    public static boolean present(Site site, DddRuin.Level level) {
        return (layers(site) >> level.ordinal() & 1) != 0;
    }

    public static int layers(Site site) {
        if (!ready) {
            return computeLayers(site);
        }
        Map<Long, Integer> cache = masks;
        Integer known = cache.get(site.key());
        if (known != null) {
            return known;
        }
        int mask = computeLayers(site);
        if (cache.size() >= MAX_CACHED) {
            cache.clear();
        }
        cache.put(site.key(), mask);
        return mask;
    }

    private static int computeLayers(Site site) {
        if (anchored(site)) {
            return (1 << DddRuin.Level.values().length) - 1;
        }
        int mask = 0;
        for (DddRuin.Level level : DddRuin.Level.values()) {
            if (clearOfCaverns(site, level) && (level == DddRuin.Level.SANCTUARY || clearOfAlexsCaves(site, level))) {
                mask |= 1 << level.ordinal();
            }
        }
        int periculum = 1 << DddRuin.Level.PERICULUM_UPPER.ordinal() | 1 << DddRuin.Level.PERICULUM_LOWER.ordinal();
        if ((mask & periculum) != periculum) {
            mask &= ~periculum;
        }
        if (!keeps(site, DddRuin.Level.DEEP)) {
            mask &= ~(1 << DddRuin.Level.DEEP.ordinal());
        }
        if (!keeps(site, DddRuin.Level.PERICULUM_UPPER)) {
            mask &= ~periculum;
        }
        return mask;
    }

    private static boolean keeps(Site site, DddRuin.Level level) {
        long roll = mix(DungeonGeneration.layoutSeed(seed) ^ KEEP_SALT ^ mix(site.key() * 31 + level.ordinal()));
        return (roll >>> 11) * 0x1.0p-53 < FeaturesConfig.get().labyrinthDeepShare;
    }

    public static boolean isSanctuaryColumn(int x, int z) {
        Site site = siteAt(x, z);
        return site != null && present(site, DddRuin.Level.SANCTUARY);
    }

    public static boolean isSolid(int x, int y, int z) {
        Site site = siteAt(x, z);
        return site != null && solid(site, y);
    }

    private static boolean solid(Site site, int y) {
        for (DddRuin.Level level : DddRuin.Level.values()) {
            if (level.holds(y) && present(site, level)) {
                return true;
            }
        }
        return false;
    }

    public static float rockDensity(int x, int y, int z) {
        Site site = siteAt(x, z);
        if (site == null || !solid(site, y)) {
            return -1000.0F;
        }
        int localX = x - site.minX();
        int localZ = z - site.minZ();
        int edge = Math.min(
            Math.min(localX, FOOTPRINT_BLOCKS - 1 - localX),
            Math.min(localZ, FOOTPRINT_BLOCKS - 1 - localZ)
        );
        if (edge >= EDGE_FADE) {
            return 1.0F;
        }
        double fade = edge / EDGE_FADE + EDGE_NOISE.get(x / 16.0, y / 12.0, z / 16.0) * EDGE_JITTER;
        return (float) (Math.clamp(fade, 0.0, 1.0) * 2.0 - 1.0);
    }

    public static boolean insideFootprint(BoundingBox box, Site site) {
        return site.contains(box.minX(), box.minZ()) && site.contains(box.maxX(), box.maxZ());
    }

    public static boolean touchesLabyrinth(BoundingBox box) {
        for (int chunkX = box.minX() >> 4; chunkX <= box.maxX() >> 4; chunkX++) {
            for (int chunkZ = box.minZ() >> 4; chunkZ <= box.maxZ() >> 4; chunkZ++) {
                Site site = siteAt(chunkX << 4, chunkZ << 4);
                if (site == null) {
                    continue;
                }
                for (DddRuin.Level level : DddRuin.Level.values()) {
                    if (present(site, level) && box.minY() <= level.solidMaxY() && box.maxY() >= level.solidMinY()) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static boolean clearOfCaverns(Site site, DddRuin.Level level) {
        boolean meetsCavern = level.minY() <= CAVERN_TOP && level.maxY() >= CAVERN_BOTTOM;
        if (!meetsCavern) {
            return true;
        }
        long center = CavernGrid.nearestCenter(site.centerX(), site.centerZ());
        if (center == CavernGrid.NONE) {
            return true;
        }
        double half = FOOTPRINT_BLOCKS / 2.0;
        double outsideX = Math.max(0.0, Math.abs(CavernGrid.centerX(center) - site.centerX()) - half);
        double outsideZ = Math.max(0.0, Math.abs(CavernGrid.centerZ(center) - site.centerZ()) - half);
        return Math.sqrt(outsideX * outsideX + outsideZ * outsideZ) > CAVERN_CLEARANCE;
    }

    private static boolean clearOfAlexsCaves(Site site, DddRuin.Level level) {
        BiomeSource source = biomes;
        RandomState state = randomState;
        if (source == null || state == null) {
            return true;
        }
        BiomeResolver resolver = source.createUncachedResolver(state);
        for (int qx = 1; qx <= 3; qx++) {
            for (int qz = 1; qz <= 3; qz++) {
                if ((qx + qz) % 2 != 0) {
                    continue;
                }
                int x = site.minX() + FOOTPRINT_BLOCKS * qx / 4;
                int z = site.minZ() + FOOTPRINT_BLOCKS * qz / 4;
                for (int y : level.checkHeights()) {
                    Holder<Biome> biome = resolver.getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(y), QuartPos.fromBlock(z));
                    if (biome.unwrapKey().map(key -> key.identifier().getNamespace().equals(ALEXS_CAVES)).orElse(false)) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    public static ChunkPos startChunk(long worldSeed, Site site, DddRuin.Level level) {
        if (level == DddRuin.Level.SANCTUARY) {
            return new ChunkPos(site.chunkX(), site.chunkZ());
        }
        long roll = mix(DungeonGeneration.layoutSeed(worldSeed) ^ START_SALT ^ mix(site.key() * 31 + level.ordinal()));
        int span = START_JITTER * 2 + 1;
        int dx = (int) Math.floorMod(roll, (long) span) - START_JITTER;
        int dz = (int) Math.floorMod(roll >>> 16, (long) span) - START_JITTER;
        return new ChunkPos(site.chunkX() + dx, site.chunkZ() + dz);
    }

    static long mix(long z) {
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    public record OutsideLabyrinth(CarverOutput output, int layers) implements CarverOutput {

        @Override
        public void carve(int x, int y, int z) {
            boolean rock = false;
            for (DddRuin.Level level : DddRuin.Level.values()) {
                rock |= level.holds(y) && (layers >> level.ordinal() & 1) != 0;
            }
            if (!rock) {
                output.carve(x, y, z);
            }
        }

        @Override
        public int minY() {
            return output.minY();
        }

        @Override
        public int maxY() {
            return output.maxY();
        }
    }
}
