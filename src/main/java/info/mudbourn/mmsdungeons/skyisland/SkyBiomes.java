package info.mudbourn.mmsdungeons.skyisland;

import info.mudbourn.mmsdungeons.MmsDungeons;
import info.mudbourn.mmsdungeons.mixin.features.HolderReferenceAccessor;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.biome.Climate;

public final class SkyBiomes {

    public static final Identifier MARKER = MmsDungeons.id("abyssal_ocean");

    private static final float DEEP = -0.8f;

    private static final Map<Identifier, Identifier> ABYSSAL = Map.ofEntries(
        Map.entry(Identifier.withDefaultNamespace("ocean"), MmsDungeons.id("abyssal_ocean")),
        Map.entry(Identifier.withDefaultNamespace("deep_ocean"), MmsDungeons.id("abyssal_ocean")),
        Map.entry(Identifier.withDefaultNamespace("cold_ocean"), MmsDungeons.id("abyssal_cold_ocean")),
        Map.entry(Identifier.withDefaultNamespace("deep_cold_ocean"), MmsDungeons.id("abyssal_cold_ocean")),
        Map.entry(Identifier.withDefaultNamespace("lukewarm_ocean"), MmsDungeons.id("abyssal_lukewarm_ocean")),
        Map.entry(Identifier.withDefaultNamespace("deep_lukewarm_ocean"), MmsDungeons.id("abyssal_lukewarm_ocean")),
        Map.entry(Identifier.withDefaultNamespace("warm_ocean"), MmsDungeons.id("abyssal_warm_ocean")),
        Map.entry(Identifier.withDefaultNamespace("frozen_ocean"), MmsDungeons.id("abyssal_frozen_ocean")),
        Map.entry(Identifier.withDefaultNamespace("deep_frozen_ocean"), MmsDungeons.id("abyssal_frozen_ocean")),
        Map.entry(Identifier.fromNamespaceAndPath("biomeswevegone", "dead_sea"), MmsDungeons.id("abyssal_dead_sea"))
    );

    private static final List<Identifier> ADDED = ABYSSAL.values().stream().distinct().toList();

    private SkyBiomes() {
    }

    public static Stream<Holder<Biome>> withAbyssal(Stream<Holder<Biome>> biomes) {
        List<Holder<Biome>> all = biomes.toList();

        Optional<Holder<Biome>> sibling = all.stream().filter(holder -> holder.is(Identifier.withDefaultNamespace("deep_ocean"))).findFirst();

        if (sibling.isEmpty() || all.stream().noneMatch(holder -> holder.is(Identifier.withDefaultNamespace("plains")))) {
            return all.stream();
        }

        Stream<Holder<Biome>> added = ADDED.stream()
            .map(id -> lookup(sibling.get(), id))
            .flatMap(Optional::stream);

        return Stream.concat(all.stream(), added);
    }

    public static boolean isOverworld(Iterable<Holder<Biome>> possible) {
        for (Holder<Biome> holder : possible) {
            if (holder.is(MARKER)) {
                return true;
            }
        }

        return false;
    }

    public static BiomeResolver wrap(
        Climate.Sampler sampler,
        BiomeResolver original,
        Map<Identifier, Holder<Biome>> cache
    ) {
        IslandMap map = IslandMap.forSampler(sampler);

        if (map == null) {
            return original;
        }

        return (x, y, z) -> {
            Holder<Biome> biome = original.getNoiseBiome(x, y, z);

            int blockX = QuartPos.toBlock(x);

            int blockY = QuartPos.toBlock(y);

            int blockZ = QuartPos.toBlock(z);

            if (blockY >= IslandMap.CYLINDER_BOTTOM && blockY <= IslandMap.CYLINDER_TOP) {
                Holder<Biome> island = island(map, sampler, biome, cache, blockX, blockZ);

                if (island != null) {
                    return island;
                }
            }

            return abyssal(sampler, biome, cache, blockX, blockZ);
        };
    }

    private static Holder<Biome> island(
        IslandMap map,
        Climate.Sampler sampler,
        Holder<Biome> sibling,
        Map<Identifier, Holder<Biome>> cache,
        int blockX,
        int blockZ
    ) {
        Optional<BlockPos> centre = map.centreAt(blockX, blockZ, sampler);

        if (centre.isEmpty()) {
            return null;
        }

        long dx = blockX - centre.get().getX();

        long dz = blockZ - centre.get().getZ();

        if (dx * dx + dz * dz > (long) IslandMap.CYLINDER_RADIUS * IslandMap.CYLINDER_RADIUS) {
            return null;
        }

        int quadrant = IslandQuadrants.quadrantOf(centre.get(), blockX, blockZ);

        return resolve(cache, sibling, IslandQuadrants.biome(map.seed(), centre.get(), quadrant));
    }

    private static Holder<Biome> abyssal(
        Climate.Sampler sampler,
        Holder<Biome> biome,
        Map<Identifier, Holder<Biome>> cache,
        int blockX,
        int blockZ
    ) {
        Optional<ResourceKey<Biome>> key = biome.unwrapKey();

        if (key.isEmpty()) {
            return biome;
        }

        Identifier target = ABYSSAL.get(key.get().identifier());

        if (target == null || sampler.continentalness().sampleValue(blockX, 0, blockZ) >= DEEP) {
            return biome;
        }

        return resolve(cache, biome, target);
    }

    private static Holder<Biome> resolve(Map<Identifier, Holder<Biome>> cache, Holder<Biome> sibling, Identifier id) {
        Holder<Biome> known = cache.get(id);

        if (known != null) {
            return known;
        }

        Optional<Holder<Biome>> found = lookup(sibling, id);

        if (found.isEmpty()) {
            return sibling;
        }

        cache.put(id, found.get());

        return found.get();
    }

    private static Optional<Holder<Biome>> lookup(Holder<Biome> sibling, Identifier id) {
        if (sibling instanceof Holder.Reference<Biome> reference
            && ((HolderReferenceAccessor) reference).mmsDungeons$owner() instanceof HolderGetter<?> getter) {
            @SuppressWarnings("unchecked")
            HolderGetter<Biome> biomes = (HolderGetter<Biome>) getter;

            return biomes.get(ResourceKey.create(Registries.BIOME, id)).map(holder -> holder);
        }

        return Optional.empty();
    }

    public static Map<Identifier, Holder<Biome>> newCache() {
        return new ConcurrentHashMap<>();
    }
}
