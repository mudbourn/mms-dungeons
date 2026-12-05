package info.mudbourn.mmsdungeons.dungeon;

import info.mudbourn.mmsdungeons.dungeon.PaletteFamilies.Family;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;

// Block sets and template themes for labyrinth dungeons, one per layer of a site, picked by the biome at the layer's sample height.
public final class LabyrinthPalette {

    private static final Map<Family, DddMaterial> MATERIALS = new ConcurrentHashMap<>();
    // Choice index for DDD's own blocks; family choices start at 1.
    private static final int DEFAULT = 0;
    // Blocks between site centers inside which two sites avoid sharing a palette on the same layer.
    private static final int SPACING = 900;
    // Blocks from a site's center to the ring where Nether Infection still counts as next to it.
    private static final int NETHER_REACH = 80;
    private static final long RANK_SALT = 0x70616C65747465L;
    private static final long SPREAD_SALT = 0x737072656164L;
    private static final List<Map<Long, Integer>> CHOICES = List.of(
        new ConcurrentHashMap<>(),
        new ConcurrentHashMap<>(),
        new ConcurrentHashMap<>(),
        new ConcurrentHashMap<>()
    );
    private static final Map<DddMaterial, DddMaterial> LUSH_MATERIALS = new ConcurrentHashMap<>();

    private LabyrinthPalette() {
    }

    // The block set for the labyrinth of the given layer in the site holding the given core position.
    public static DddMaterial at(ServerLevel level, ChunkGenerator generator, BlockPos core, DddRuin.Level layer) {
        return material(choiceAt(level.getSeed(), generator, level.getChunkSource().randomState(), core, layer), layer.periculum());
    }

    // The palette choice of the labyrinth of the given layer in the site holding the given core position, saved by pieces that build in that palette later.
    public static int choiceAt(long seed, ChunkGenerator generator, RandomState randomState, BlockPos core, DddRuin.Level layer) {
        LabyrinthSites.Site site = LabyrinthSites.siteAt(seed, core.getX(), core.getZ());
        if (site == null) {
            return DEFAULT;
        }
        BiomeResolver resolver = generator.getBiomeSource().createUncachedResolver(randomState);
        return choice(resolver, site, layer);
    }

    // The block set of a saved palette choice; periculum labyrinths use deepslate when the choice is the default.
    public static DddMaterial material(int choice, boolean periculum) {
        if (choice == DEFAULT) {
            return periculum ? DddMaterial.DEEPSLATE : DddMaterial.STONE;
        }
        Family family = PaletteFamilies.POOL.get(choice - 1);
        DddMaterial material = MATERIALS.computeIfAbsent(family, LabyrinthPalette::build);
        return family == PaletteFamilies.BY_BIOME.get(PaletteFamilies.LUSH)
            ? LUSH_MATERIALS.computeIfAbsent(material, plain -> plain.withAccent(LushAccent.INSTANCE))
            : material;
    }

    // The template theme for a layer of a site: desert and tundra palettes use their own templates, everything else plains.
    public static DddRuin.Theme theme(BiomeResolver resolver, LabyrinthSites.Site site, DddRuin.Level level) {
        int choice = choice(resolver, site, level);
        if (choice == DEFAULT) {
            return DddRuin.Theme.PLAINS;
        }
        Family family = PaletteFamilies.POOL.get(choice - 1);
        if (family == PaletteFamilies.BY_BIOME.get(PaletteFamilies.DESERT)) {
            return DddRuin.Theme.DESERT;
        }
        return family == PaletteFamilies.BY_BIOME.get(PaletteFamilies.TUNDRA) ? DddRuin.Theme.FROZEN : DddRuin.Theme.PLAINS;
    }

    // Drops the palettes of every layer a Deep Region rebuild changes.
    public static void clearChoices() {
        for (DddRuin.Level level : DddRuin.Level.values()) {
            if (level != DddRuin.Level.SANCTUARY) {
                CHOICES.get(level.ordinal()).clear();
            }
        }
    }

    // Drops the palettes of every layer, the Sanctuary's included.
    public static void clearAllChoices() {
        CHOICES.forEach(Map::clear);
    }

    // The layer's palette: its biome's own unless a higher ranked site of the same layer within SPACING already took it, and never the palette of the layer above it.
    private static int choice(BiomeResolver resolver, LabyrinthSites.Site site, DddRuin.Level level) {
        Map<Long, Integer> choices = CHOICES.get(level.ordinal());
        Integer known = choices.get(site.key());
        if (known != null) {
            return known;
        }
        long seed = LabyrinthSites.seed();
        long rank = rank(seed, site, level);
        int options = PaletteFamilies.POOL.size() + 1;
        int[] nearest = new int[options];
        Arrays.fill(nearest, Integer.MAX_VALUE);
        for (LabyrinthSites.Site other : LabyrinthSites.within(seed, site, SPACING)) {
            if (rank(seed, other, level) <= rank || !LabyrinthSites.present(other, level)) {
                continue;
            }
            int taken = choice(resolver, other, level);
            int distance = (int) Math.hypot(other.centerX() - site.centerX(), other.centerZ() - site.centerZ());
            nearest[taken] = Math.min(nearest[taken], distance);
        }
        DddRuin.Level above = level.above();
        if (above != null && LabyrinthSites.present(site, above)) {
            nearest[choice(resolver, site, above)] = 0;
        }
        int preferred = preferred(resolver, site, level);
        int picked = preferred;
        for (int step = 0; step < options; step++) {
            int candidate = (preferred + step) % options;
            if (nearest[candidate] == Integer.MAX_VALUE) {
                picked = candidate;
                break;
            }
            if (nearest[candidate] > nearest[picked]) {
                picked = candidate;
            }
        }
        choices.put(site.key(), picked);
        return picked;
    }

    private static int preferred(BiomeResolver resolver, LabyrinthSites.Site site, DddRuin.Level level) {
        Family nether = PaletteFamilies.BY_BIOME.get(PaletteFamilies.NETHER);
        if (nether != null && nearNether(resolver, site, level, nether)) {
            return PaletteFamilies.POOL.indexOf(nether) + 1;
        }
        Holder<Biome> biome = resolver.getNoiseBiome(
            QuartPos.fromBlock(site.centerX()),
            QuartPos.fromBlock(level.sampleY()),
            QuartPos.fromBlock(site.centerZ())
        );
        Family family = biome.unwrapKey().map(key -> PaletteFamilies.BY_BIOME.get(key.identifier().toString())).orElse(null);
        int index = family == null ? -1 : PaletteFamilies.POOL.indexOf(family);
        return index >= 0 ? index + 1 : spread(site, level);
    }

    // A pool palette picked from the site and layer, for a biome without a usable palette of its own, so those sites do not all share one.
    private static int spread(LabyrinthSites.Site site, DddRuin.Level level) {
        int size = PaletteFamilies.POOL.size();
        if (size == 0) {
            return DEFAULT;
        }
        long hash = LabyrinthSites.mix(LabyrinthSites.mix(site.key()) ^ SPREAD_SALT ^ level.ordinal());
        return (int) Math.floorMod(hash, (long) size) + 1;
    }

    // Whether a Nether Infection biome sits at the site's center or around it, at the layer's sample height.
    private static boolean nearNether(BiomeResolver resolver, LabyrinthSites.Site site, DddRuin.Level level, Family nether) {
        for (int dx = -NETHER_REACH; dx <= NETHER_REACH; dx += NETHER_REACH) {
            for (int dz = -NETHER_REACH; dz <= NETHER_REACH; dz += NETHER_REACH) {
                Holder<Biome> biome = resolver.getNoiseBiome(
                    QuartPos.fromBlock(site.centerX() + dx),
                    QuartPos.fromBlock(level.sampleY()),
                    QuartPos.fromBlock(site.centerZ() + dz)
                );
                if (biome.unwrapKey().map(key -> PaletteFamilies.BY_BIOME.get(key.identifier().toString())).orElse(null) == nether) {
                    return true;
                }
            }
        }
        return false;
    }

    // Rank used to settle which of two nearby sites keeps a palette; ties fall to the ring and index.
    private static long rank(long seed, LabyrinthSites.Site site, DddRuin.Level level) {
        long layout = level == DddRuin.Level.SANCTUARY ? seed : DungeonGeneration.layoutSeed(seed);
        long hash = LabyrinthSites.mix(layout ^ RANK_SALT ^ level.ordinal() ^ LabyrinthSites.mix(site.key()));
        return (hash & ~0xFFFFL) | ((site.ring() * 31L + site.index()) & 0xFFFFL);
    }

    private static DddMaterial build(Family family) {
        Map<Block, Block> mapping = new HashMap<>();
        for (Map.Entry<Block, PaletteFamilies.Role> source : PaletteFamilies.SOURCES.entrySet()) {
            Block target = family.resolve(source.getValue());
            if (target != null && target != source.getKey()) {
                mapping.put(source.getKey(), target);
            }
        }
        return new DddMaterial(mapping);
    }
}
