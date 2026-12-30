package info.mudbourn.mmsdungeons.mixin.dungeon;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import info.mudbourn.mmsdungeons.MmsDungeons;
import info.mudbourn.mmsdungeons.dungeon.DungeonDimension;
import info.mudbourn.mmsdungeons.dungeon.DungeonGeneration;
import info.mudbourn.mmsdungeons.dungeon.MythicalGrowth;
import info.mudbourn.mmsdungeons.dungeon.NetherPatches;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.OptionalLong;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Mixin(value = MultiNoiseBiomeSource.class, priority = 1600)
public abstract class PericulumSpreadMixin {

    @Unique
    private static final int REACH = 16;

    @Unique
    private static final int FAR = 2500;

    @Unique
    private static final int DEEP_SHIFT = 7919;

    @Unique
    private static final int PERICULUM_SHIFT = -12553;

    @Unique
    private static final int GRID_SCALE = 4;

    @Unique
    private static final ResourceKey<Biome> DUNGEON_CAVES = ResourceKey.create(Registries.BIOME, MmsDungeons.id("dungeon_caves"));

    @Unique
    private static final ResourceKey<Biome> AMBER_CAVES = ResourceKey.create(Registries.BIOME, MmsDungeons.id("amber_caves"));

    @Unique
    private static final TagKey<Biome> NETHER = TagKey.create(Registries.BIOME, MmsDungeons.id("nether_infestation"));

    @Unique
    private static final long STAND_IN_EROSION = Climate.quantizeCoord(0.1f);

    @Unique
    private static final long PAIR_SPLIT = Climate.quantizeCoord(0.2725f);

    @Unique
    private static final List<ResourceKey<Biome>> EVEN = Stream.of(
        "undergroundworlds:underground_tundra", "minecraft:dripstone_caves", "undergroundworlds:mushroom_cave",
        "undergroundworlds:spider_cave", "minecraft:sulfur_caves", "undergroundworlds:glowshroom_cave",
        "undergroundworlds:underground_desert", "minecraft:lush_caves", "undergroundworlds:underground_jungle"
    ).map(id -> ResourceKey.create(Registries.BIOME, Identifier.parse(id))).toList();

    @Unique
    private static final int SPLIT_SAMPLES = 4096;

    @Unique
    private static final int SPLIT_SPREAD = 200_000;

    @Unique
    private volatile long[] mmsDungeons$splits;

    @Unique
    private List<Holder<Biome>> mmsDungeons$even;

    @Unique
    private Boolean mmsDungeons$spreadDungeon;

    @Unique
    private List<Holder<Biome>> mmsDungeons$netherBiomes;

    @Unique
    private Holder<Biome> mmsDungeons$deepDark;

    @Shadow
    public abstract Holder<Biome> getNoiseBiome(Climate.TargetPoint target);

    @WrapMethod(method = "createResolver")
    private BiomeResolver mmsDungeons$spreadResolver(Climate.Sampler sampler, Operation<BiomeResolver> original) {
        return mmsDungeons$wrap(sampler, original.call(sampler));
    }

    @WrapMethod(method = "createResolverForChunk")
    private BiomeResolver mmsDungeons$spreadChunk(Climate.Sampler sampler, int minX, int minY, int minZ, int sizeX, int sizeY, int sizeZ, Operation<BiomeResolver> original) {
        return mmsDungeons$wrap(sampler, original.call(sampler, minX, minY, minZ, sizeX, sizeY, sizeZ));
    }

    @Unique
    private BiomeResolver mmsDungeons$wrap(Climate.Sampler sampler, BiomeResolver resolver) {
        if (!mmsDungeons$isDungeon()) {
            return resolver;
        }
        return (x, y, z) -> QuartPos.toBlock(y) >= DungeonDimension.SANCTUARY_BOTTOM
            ? mmsDungeons$evenAt(x, y, z, sampler)
            : mmsDungeons$even(
                mmsDungeons$grow(
                    mmsDungeons$spread(resolver.getNoiseBiome(x, y, z), x, y, z, sampler),
                    x,
                    y,
                    z,
                    sampler
                ),
                x,
                y,
                z,
                sampler
            );
    }

    @Unique
    private Holder<Biome> mmsDungeons$grow(
        Holder<Biome> biome,
        int x,
        int y,
        int z,
        Climate.Sampler sampler
    ) {
        if (QuartPos.toBlock(y) > DungeonDimension.PERICULUM_TOP || !mmsDungeons$givesWay(biome)) {
            return biome;
        }
        MythicalGrowth growth = mmsDungeons$growth(y);
        Climate.TargetPoint target = sampler.sample(
            x,
            y,
            z
        );
        if (target.erosion() < growth.deepDarkErosion()) {
            return mmsDungeons$deepDark(biome);
        }
        if (target.erosion() >= growth.netherErosion()) {
            return biome;
        }
        Holder<Biome> patch = mmsDungeons$patch(
            x,
            y,
            z,
            target
        );
        return patch == null ? biome : patch;
    }

    @Unique
    private boolean mmsDungeons$givesWay(Holder<Biome> biome) {
        return biome.is(AMBER_CAVES) || mmsDungeons$evenBiomes().contains(biome);
    }

    @Unique
    private Holder<Biome> mmsDungeons$deepDark(Holder<Biome> fallback) {
        if (mmsDungeons$deepDark == null) {
            mmsDungeons$deepDark = ((MultiNoiseBiomeSource) (Object) this).possibleBiomes().stream()
                .filter(h -> h.is(Biomes.DEEP_DARK))
                .findFirst()
                .orElse(fallback);
        }
        return mmsDungeons$deepDark;
    }

    @Unique
    private static MythicalGrowth mmsDungeons$growth(int y) {
        return MythicalGrowth.at(DungeonDimension.region(QuartPos.toBlock(y)));
    }

    @Unique
    private Holder<Biome> mmsDungeons$patch(
        int x,
        int y,
        int z,
        Climate.TargetPoint target
    ) {
        OptionalLong cell = NetherPatches.cell(
            x,
            z,
            mmsDungeons$poolCount(),
            mmsDungeons$growth(y).netherSpacing()
        );
        return cell.isPresent()
            ? mmsDungeons$pair(cell.getAsLong(), target.continentalness() >= PAIR_SPLIT)
            : null;
    }

    @Unique
    private Holder<Biome> mmsDungeons$spread(Holder<Biome> biome, int x, int y, int z, Climate.Sampler sampler) {
        if (QuartPos.toBlock(y) > DungeonDimension.PERICULUM_TOP && QuartPos.toBlock(y) < DungeonDimension.SANCTUARY_BOTTOM && biome.is(NETHER)) {
            return mmsDungeons$capNether(biome, x, y, z, sampler);
        }
        if (QuartPos.toBlock(y) > DungeonDimension.PERICULUM_TOP
            || biome.is(DUNGEON_CAVES)
            || biome.unwrapKey().map(k -> k.identifier().getNamespace().equals("alexscaves")).orElse(true)) {
            return biome;
        }
        if (getNoiseBiome(sampler.sample(x + REACH, y, z)) != biome
            || getNoiseBiome(sampler.sample(x - REACH, y, z)) != biome
            || getNoiseBiome(sampler.sample(x, y, z + REACH)) != biome
            || getNoiseBiome(sampler.sample(x, y, z - REACH)) != biome) {
            return mmsDungeons$capNether(biome, x, y, z, sampler);
        }
        Holder<Biome> swap = getNoiseBiome(sampler.sample(x + mmsDungeons$far(), y, z + mmsDungeons$far()));
        return mmsDungeons$capNether(swap == biome || swap.is(DUNGEON_CAVES) ? biome : swap, x, y, z, sampler);
    }

    @Unique
    private Holder<Biome> mmsDungeons$even(Holder<Biome> biome, int x, int y, int z, Climate.Sampler sampler) {
        return mmsDungeons$evenBiomes().contains(biome) ? mmsDungeons$evenAt(x, y, z, sampler) : biome;
    }

    @Unique
    private Holder<Biome> mmsDungeons$evenAt(int x, int y, int z, Climate.Sampler sampler) {
        List<Holder<Biome>> even = mmsDungeons$evenBiomes();
        if (even.size() != EVEN.size()) {
            return getNoiseBiome(sampler.sample(x, y, z));
        }
        long[] splits = mmsDungeons$splits(sampler);
        int shift = mmsDungeons$regionShift(y);
        Climate.TargetPoint target = sampler.sample(x * GRID_SCALE + shift, y, z * GRID_SCALE + shift);
        return even.get(mmsDungeons$third(target.temperature(), splits[0], splits[1]) * 3
            + mmsDungeons$third(target.humidity(), splits[2], splits[3]));
    }

    @Unique
    private static int mmsDungeons$regionShift(int y) {
        int block = QuartPos.toBlock(y);
        if (block >= DungeonDimension.SANCTUARY_BOTTOM) {
            return 0;
        }
        int rebuild = DungeonGeneration.current() * 977;
        return block > DungeonDimension.PERICULUM_TOP ? DEEP_SHIFT + rebuild : PERICULUM_SHIFT - rebuild;
    }

    @Unique
    private static int mmsDungeons$third(long value, long low, long high) {
        return value < low ? 0 : value < high ? 1 : 2;
    }

    @Unique
    private long[] mmsDungeons$splits(Climate.Sampler sampler) {
        long[] splits = mmsDungeons$splits;
        if (splits != null) {
            return splits;
        }
        long[] temperature = new long[SPLIT_SAMPLES];
        long[] humidity = new long[SPLIT_SAMPLES];
        RandomSource random = RandomSource.create(SPLIT_SAMPLES);
        for (int i = 0; i < SPLIT_SAMPLES; i++) {
            Climate.TargetPoint target = sampler.sample(
                QuartPos.fromBlock(random.nextInt(2 * SPLIT_SPREAD) - SPLIT_SPREAD),
                0,
                QuartPos.fromBlock(random.nextInt(2 * SPLIT_SPREAD) - SPLIT_SPREAD));
            temperature[i] = target.temperature();
            humidity[i] = target.humidity();
        }
        Arrays.sort(temperature);
        Arrays.sort(humidity);
        splits = new long[] {
            temperature[SPLIT_SAMPLES / 3], temperature[2 * SPLIT_SAMPLES / 3],
            humidity[SPLIT_SAMPLES / 3], humidity[2 * SPLIT_SAMPLES / 3]
        };
        mmsDungeons$splits = splits;
        return splits;
    }

    @Unique
    private List<Holder<Biome>> mmsDungeons$evenBiomes() {
        if (mmsDungeons$even == null) {
            List<Holder<Biome>> possible = List.copyOf(((MultiNoiseBiomeSource) (Object) this).possibleBiomes());
            mmsDungeons$even = EVEN.stream()
                .flatMap(key -> possible.stream().filter(h -> h.is(key)).limit(1))
                .toList();
        }
        return mmsDungeons$even;
    }

    @Unique
    private static int mmsDungeons$far() {
        return FAR + DungeonGeneration.current() * 977;
    }

    @Unique
    private Holder<Biome> mmsDungeons$capNether(Holder<Biome> biome, int x, int y, int z, Climate.Sampler sampler) {
        if (!biome.is(NETHER)) {
            return biome;
        }
        Climate.TargetPoint target = sampler.sample(x, y, z);
        Holder<Biome> patch = mmsDungeons$patch(
            x,
            y,
            z,
            target
        );
        if (patch != null) {
            return patch;
        }
        Holder<Biome> standIn = getNoiseBiome(new Climate.TargetPoint(
            target.temperature(),
            target.humidity(),
            target.continentalness(),
            STAND_IN_EROSION,
            target.depth(),
            target.weirdness()));
        return standIn.is(NETHER) || standIn.is(DUNGEON_CAVES) ? biome : standIn;
    }

    @Unique
    private Holder<Biome> mmsDungeons$pair(long cell, boolean second) {
        List<Holder<Biome>> pool = mmsDungeons$pool();
        if (pool.isEmpty()) {
            return null;
        }
        int first = NetherPatches.leader(cell, pool.size());
        if (!second || pool.size() < 2) {
            return pool.get(first);
        }
        long other = cell >>> 24;
        return pool.get((first + 1 + (int) Math.floorMod(other, (long) pool.size() - 1)) % pool.size());
    }

    @Unique
    private List<Holder<Biome>> mmsDungeons$pool() {
        List<Holder<Biome>> descent = mmsDungeons$netherBiomes().stream().filter(h -> !mmsDungeons$isVanilla(h)).toList();
        return descent.isEmpty() ? mmsDungeons$netherBiomes() : descent;
    }

    @Unique
    private int mmsDungeons$poolCount() {
        return Math.max(1, mmsDungeons$pool().size());
    }

    @Unique
    private static boolean mmsDungeons$isVanilla(Holder<Biome> biome) {
        return biome.unwrapKey().map(k -> k.identifier().getNamespace().equals("minecraft")).orElse(false);
    }

    @Unique
    private List<Holder<Biome>> mmsDungeons$netherBiomes() {
        if (mmsDungeons$netherBiomes == null) {
            mmsDungeons$netherBiomes = ((MultiNoiseBiomeSource) (Object) this).possibleBiomes().stream()
                .filter(h -> h.is(NETHER))
                .sorted(Comparator.comparing(h -> h.unwrapKey().map(k -> k.identifier().toString()).orElse("")))
                .toList();
        }
        return mmsDungeons$netherBiomes;
    }

    @Unique
    private boolean mmsDungeons$isDungeon() {
        if (mmsDungeons$spreadDungeon == null) {
            mmsDungeons$spreadDungeon = ((MultiNoiseBiomeSource) (Object) this).possibleBiomes().stream().anyMatch(h -> h.is(DUNGEON_CAVES));
        }
        return mmsDungeons$spreadDungeon;
    }
}
