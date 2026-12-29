package info.mudbourn.mmsdungeons.dungeon;

import com.google.common.collect.MapMaker;
import info.mudbourn.mmsdungeons.MmsDungeons;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.util.random.Weighted;
import net.minecraft.util.random.WeightedList;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData;

public final class DeepMobMix {

    private static final int SCALE = 100000;
    private static final TagKey<Biome> ALEXS_CAVES = TagKey.create(
        Registries.BIOME,
        Identifier.fromNamespaceAndPath(
            "alexscaves",
            "alexs_caves_biomes"
        )
    );
    private static final ResourceKey<Biome> CAVERN = ResourceKey.create(
        Registries.BIOME,
        MmsDungeons.id("aerial_hell_cavern")
    );

    // Mobs added in each region //
        private static final Mix ZERSETZUNG = new Mix(
            0.12,
            List.of(
                entry(
                    "aerialhell:verdigris_zombie",
                    20,
                    2
                ),
                entry(
                    "aerialhell:mummy",
                    20,
                    2
                ),
                entry(
                    "aerialhell:crystal_spider",
                    20,
                    2
                ),
                entry(
                    "aerialhell:hell_spider",
                    15,
                    1
                ),
                entry(
                    "aerialhell:venomous_snake",
                    15,
                    1
                ),
                entry(
                    "aerialhell:evil_cow",
                    10,
                    1
                )
            ),
            0.25,
            List.of(
                entry(
                    "minecraft:zombie",
                    15,
                    2
                ),
                entry(
                    "minecraft:skeleton",
                    15,
                    2
                ),
                entry(
                    "minecraft:cave_spider",
                    15,
                    2
                ),
                entry(
                    "minecraft:stray",
                    12,
                    2
                ),
                entry(
                    "minecraft:bogged",
                    12,
                    2
                ),
                entry(
                    "minecraft:husk",
                    12,
                    2
                ),
                entry(
                    "minecraft:wither_skeleton",
                    8,
                    1
                ),
                entry(
                    "minecraft:vindicator",
                    6,
                    1
                ),
                entry(
                    "minecraft:witch",
                    6,
                    1
                ),
                entry(
                    "undergroundworlds:black_recluse",
                    12,
                    2
                ),
                entry(
                    "undergroundworlds:wrapped",
                    10,
                    2
                ),
                entry(
                    "luminous_monsters:revenant_skeleton",
                    10,
                    1
                ),
                entry(
                    "luminous_monsters:crimson_walker",
                    10,
                    1
                ),
                entry(
                    "kobolds:witherbold",
                    8,
                    1
                ),
                entry(
                    "frostiful:biter",
                    6,
                    1
                ),
                entry(
                    "fangs_n_claws:nether_scorpion",
                    10,
                    1
                )
            )
        );
        private static final Mix IFRIT = new Mix(
            0.38,
            List.of(
                entry(
                    "aerialhell:verdigris_zombie",
                    14,
                    2
                ),
                entry(
                    "aerialhell:mummy",
                    10,
                    2
                ),
                entry(
                    "aerialhell:crystal_spider",
                    12,
                    2
                ),
                entry(
                    "aerialhell:hell_spider",
                    14,
                    2
                ),
                entry(
                    "aerialhell:venomous_snake",
                    10,
                    1
                ),
                entry(
                    "aerialhell:worm",
                    8,
                    1
                ),
                entry(
                    "aerialhell:evil_cow",
                    6,
                    1
                ),
                entry(
                    "aerialhell:cortinarius_cow",
                    5,
                    1
                ),
                entry(
                    "aerialhell:shroomboom",
                    8,
                    1
                ),
                entry(
                    "aerialhell:stellar_ent",
                    12,
                    2
                ),
                entry(
                    "aerialhell:mud_soldier",
                    12,
                    2
                ),
                entry(
                    "aerialhell:mud_golem",
                    5,
                    1
                ),
                entry(
                    "aerialhell:crystal_golem",
                    6,
                    1
                ),
                entry(
                    "aerialhell:crystal_slime",
                    8,
                    1
                ),
                entry(
                    "aerialhell:crystal_caterpillar",
                    6,
                    1
                ),
                entry(
                    "aerialhell:slime_pirate",
                    6,
                    1
                ),
                entry(
                    "aerialhell:slime_ninja_pirate",
                    6,
                    1
                ),
                entry(
                    "aerialhell:stellar_stone_automaton",
                    6,
                    1
                ),
                entry(
                    "aerialhell:fire_spirit",
                    5,
                    1
                ),
                entry(
                    "aerialhell:ice_spirit",
                    5,
                    1
                ),
                entry(
                    "aerialhell:electro_spirit",
                    5,
                    1
                ),
                entry(
                    "aerialhell:shadow_spider",
                    10,
                    1
                ),
                entry(
                    "aerialhell:shadow_automaton",
                    6,
                    1
                ),
                entry(
                    "aerialhell:shadow_flying_skull",
                    5,
                    1
                ),
                entry(
                    "aerialhell:shadow_troll",
                    4,
                    1
                ),
                entry(
                    "aerialhell:torn_spirit",
                    2,
                    1
                )
            ),
            0.3,
            List.of(
                entry(
                    "minecraft:wither_skeleton",
                    14,
                    2
                ),
                entry(
                    "minecraft:blaze",
                    10,
                    1
                ),
                entry(
                    "minecraft:breeze",
                    5,
                    1
                ),
                entry(
                    "minecraft:magma_cube",
                    10,
                    1
                ),
                entry(
                    "minecraft:zoglin",
                    6,
                    1
                ),
                entry(
                    "minecraft:enderman",
                    10,
                    1
                ),
                entry(
                    "minecraft:vindicator",
                    10,
                    2
                ),
                entry(
                    "minecraft:witch",
                    6,
                    1
                ),
                entry(
                    "minecraft:cave_spider",
                    8,
                    2
                ),
                entry(
                    "minecraft:stray",
                    8,
                    2
                ),
                entry(
                    "minecraft:bogged",
                    8,
                    2
                ),
                entry(
                    "undergroundworlds:black_recluse",
                    8,
                    2
                ),
                entry(
                    "luminous_monsters:revenant_skeleton",
                    10,
                    2
                ),
                entry(
                    "luminous_monsters:crimson_walker",
                    10,
                    2
                ),
                entry(
                    "kobolds:witherbold",
                    10,
                    1
                ),
                entry(
                    "frostiful:biter",
                    8,
                    1
                ),
                entry(
                    "fangs_n_claws:hell_ogre",
                    6,
                    1
                ),
                entry(
                    "fangs_n_claws:nether_scorpion",
                    10,
                    2
                ),
                entry(
                    "fangs_n_claws:nightmare_horse",
                    5,
                    1
                ),
                entry(
                    "fangs_n_claws:imp",
                    8,
                    2
                )
            )
        );
    // END //

    private DeepMobMix() {
    }

    public static WeightedList<SpawnerData> monsters(
        Level level,
        BlockPos pos,
        WeightedList<SpawnerData> biomeMobs
    ) {
        Mix mix = mix(
            level,
            pos
        );

        if (mix == null || biomeMobs.isEmpty()) {
            return biomeMobs;
        }

        Holder<Biome> biome = level.getBiome(pos);

        return biome.is(ALEXS_CAVES) || biome.is(CAVERN)
            ? biomeMobs
            : mix.merged.computeIfAbsent(
                biomeMobs,
                mix::merge
            );
    }

    public static boolean adds(
        EntityType<?> type,
        Level level,
        BlockPos pos
    ) {
        Mix mix = mix(
            level,
            pos
        );

        return mix != null && mix.ids.contains(BuiltInRegistries.ENTITY_TYPE.getKey(type));
    }

    private static Mix mix(
        Level level,
        BlockPos pos
    ) {
        if (!DungeonDimension.isDungeon(level)) {
            return null;
        }

        return switch (DungeonDimension.region(pos.getY())) {
            case 3 -> ZERSETZUNG;
            case 4 -> IFRIT;
            default -> null;
        };
    }

    private static Entry entry(
        String id,
        int weight,
        int most
    ) {
        return new Entry(
            Identifier.parse(id),
            weight,
            most
        );
    }

    private record Entry(
        Identifier id,
        int weight,
        int most
    ) {
    }

    private static final class Mix {

        private final double aerialShare;
        private final List<Entry> aerial;
        private final double otherShare;
        private final List<Entry> others;
        private final Set<Identifier> ids;
        private final Map<WeightedList<SpawnerData>, WeightedList<SpawnerData>> merged = new MapMaker()
            .weakKeys()
            .makeMap();

        private Mix(
            double aerialShare,
            List<Entry> aerial,
            double otherShare,
            List<Entry> others
        ) {
            this.aerialShare = aerialShare;
            this.aerial = aerial;
            this.otherShare = otherShare;
            this.others = others;
            this.ids = Stream.concat(
                aerial.stream(),
                others.stream()
            )
                .map(Entry::id)
                .collect(Collectors.toUnmodifiableSet());
        }

        private WeightedList<SpawnerData> merge(WeightedList<SpawnerData> biomeMobs) {
            List<Weighted<SpawnerData>> all = new ArrayList<>();

            addShare(
                all,
                biomeMobs.unwrap(),
                1.0 - aerialShare - otherShare
            );
            addShare(
                all,
                present(aerial),
                aerialShare
            );
            addShare(
                all,
                present(others),
                otherShare
            );

            return WeightedList.of(all);
        }

        private static void addShare(
            List<Weighted<SpawnerData>> all,
            List<Weighted<SpawnerData>> mobs,
            double share
        ) {
            int total = mobs.stream()
                .mapToInt(Weighted::weight)
                .sum();

            mobs.forEach(mob -> all.add(new Weighted<>(
                mob.value(),
                (int) Math.ceil(SCALE * share * mob.weight() / total)
            )));
        }

        private static List<Weighted<SpawnerData>> present(List<Entry> entries) {
            return entries.stream()
                .filter(entry -> BuiltInRegistries.ENTITY_TYPE.containsKey(entry.id))
                .map(entry -> new Weighted<>(
                    new SpawnerData(
                        BuiltInRegistries.ENTITY_TYPE.getValue(entry.id),
                        UniformInt.of(
                            1,
                            entry.most
                        )
                    ),
                    entry.weight
                ))
                .toList();
        }
    }
}
