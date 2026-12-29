package info.mudbourn.mmsdungeons.expedition;

import info.mudbourn.mmsdungeons.mobs.fangsnclaws.FangsNClaws;
import info.mudbourn.mmsdungeons.mobs.kobolds.Kobolds;
import info.mudbourn.mmsdungeons.mobs.luminous.Luminous;
import info.mudbourn.mmsdungeons.mobs.orpiment.Orpiment;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.util.Util;
import net.minecraft.world.entity.EntityType;

final class MobSets {

    private static final Identifier EVIL_BAT = FangsNClaws.id("evil_bat");
    private static final Identifier IMP = FangsNClaws.id("imp");
    private static final Identifier GHOST = FangsNClaws.id("ghost");
    private static final Identifier FIRE_GHOST = FangsNClaws.id("fire_ghost");

    private static final List<Identifier> ROAMING = List.of(
        EVIL_BAT,
        FangsNClaws.id("mimic"),
        Identifier.withDefaultNamespace("drowned")
    );

    private static final List<MobSet> SETS = List.of(
        new MobSet(
            "kobold_den",
            List.of(ExpeditionDraw.DARK),
            List.of(
                Kobolds.id("kobold"),
                Kobolds.id("kobold_zombie")
            ),
            List.of(
                Kobolds.id("kobold_skeleton"),
                Kobolds.id("kobold_warrior"),
                Kobolds.id("kobold_engineer"),
                Kobolds.id("kobold_pirate")
            ),
            List.of(
                Kobolds.id("kobold_captain"),
                Kobolds.id("witherbold")
            ),
            EVIL_BAT
        ),
        new MobSet(
            "goblin_camp",
            List.of(ExpeditionDraw.DARK),
            List.of(FangsNClaws.id("goblin")),
            List.of(FangsNClaws.id("dart_goblin")),
            List.of(
                FangsNClaws.id("ogre"),
                FangsNClaws.id("cave_ogre")
            ),
            EVIL_BAT
        ),
        new MobSet(
            "silver_skeletons",
            List.of(ExpeditionDraw.DARK),
            List.of(Identifier.withDefaultNamespace("skeleton")),
            List.of(FangsNClaws.id("silver_skeleton")),
            List.of(Identifier.withDefaultNamespace("wither_skeleton")),
            EVIL_BAT
        ),
        new MobSet(
            "arachnids",
            List.of(
                ExpeditionDraw.DARK,
                ExpeditionDraw.TEMPLE
            ),
            List.of(
                Identifier.withDefaultNamespace("spider"),
                Identifier.withDefaultNamespace("cave_spider"),
                FangsNClaws.id("scorpion")
            ),
            List.of(
                FangsNClaws.id("desert_scorpion"),
                FangsNClaws.id("frost_scorpion")
            ),
            List.of(FangsNClaws.id("nether_scorpion")),
            EVIL_BAT
        ),
        new MobSet(
            "imps",
            List.of(ExpeditionDraw.TEMPLE),
            List.of(IMP),
            List.of(FIRE_GHOST),
            List.of(FangsNClaws.id("hell_ogre")),
            IMP
        ),
        new MobSet(
            "golems",
            List.of(ExpeditionDraw.TEMPLE),
            List.of(Luminous.id("miner_zombie")),
            List.of(Luminous.id("miner_skeleton")),
            List.of(
                FangsNClaws.id("golem"),
                FangsNClaws.id("ice_golem")
            ),
            EVIL_BAT
        ),
        new MobSet(
            "ghosts_and_tar",
            List.of(
                ExpeditionDraw.DARK,
                ExpeditionDraw.TEMPLE
            ),
            List.of(
                GHOST,
                Orpiment.id("tar_cube")
            ),
            List.of(
                FIRE_GHOST,
                Orpiment.id("wisp")
            ),
            List.of(Luminous.id("revenant_skeleton")),
            GHOST
        )
    );

    private MobSets() {
    }

    static String draw(
        String dungeon,
        RandomSource random
    ) {
        return Util.getRandom(
            SETS.stream()
                .filter(set -> set.dungeons().contains(dungeon))
                .toList(),
            random
        ).name();
    }

    static boolean has(
        String dungeon,
        String name
    ) {
        return SETS.stream()
            .anyMatch(set -> set.dungeons().contains(dungeon) && set.name().equals(name));
    }

    static Roster roster(ExpeditionData.Run run) {
        MobSet set = of(run);

        if (set == null) {
            return null;
        }

        Band band = Band.of(run.difficulty);
        RandomSource random = RandomSource.create(run.id.getMostSignificantBits());

        return new Roster(
            band,
            Stream.of(
                set.low(),
                set.middle(),
                set.high()
            )
                .map(tier -> kinds(
                    tier,
                    band.kinds(),
                    random
                ))
                .toList(),
            type(set.flying())
        );
    }

    private static List<EntityType<?>> kinds(
        List<Identifier> tier,
        int most,
        RandomSource random
    ) {
        return Util.toShuffledList(
            tier.stream(),
            random
        )
            .stream()
            .limit(most)
            .<EntityType<?>>map(MobSets::type)
            .toList();
    }

    static EntityType<?> spawner(
        ExpeditionData.Run run,
        EntityType<?> filed
    ) {
        Roster roster = roster(run);

        return roster == null ? filed : roster.tiers().getFirst().getFirst();
    }

    static Map<String, List<Identifier>> bySet() {
        Map<String, List<Identifier>> mobs = new LinkedHashMap<>();

        for (MobSet set : SETS) {
            mobs.put(
                set.name(),
                Stream.of(
                    set.low(),
                    set.middle(),
                    set.high(),
                    List.of(set.flying())
                )
                    .flatMap(List::stream)
                    .filter(mob -> !ROAMING.contains(mob))
                    .distinct()
                    .toList()
            );
        }

        mobs.put(
            "roaming",
            ROAMING
        );

        return mobs;
    }

    private static MobSet of(ExpeditionData.Run run) {
        return SETS.stream()
            .filter(set -> set.name().equals(run.mobs))
            .findFirst()
            .orElse(null);
    }

    private static EntityType<?> type(Identifier id) {
        return BuiltInRegistries.ENTITY_TYPE.getValue(id);
    }

    record Roster(
        Band band,
        List<List<EntityType<?>>> tiers,
        EntityType<?> flying
    ) {

        int tier(
            boolean better,
            RandomSource random
        ) {
            int tier = band.roll(random);

            if (better) {
                tier = Math.max(
                    tier,
                    band.roll(random)
                );
            }

            return tier;
        }

        EntityType<?> pick(
            int tier,
            RandomSource random
        ) {
            return Util.getRandom(
                tiers.get(tier),
                random
            );
        }
    }

    private record Band(
        double low,
        double middle,
        int kinds
    ) {

        private static Band of(String difficulty) {
            return switch (difficulty) {
                case Difficulties.EASY -> new Band(
                    0.9,
                    0.1,
                    1
                );
                case Difficulties.HARD -> new Band(
                    0.3,
                    0.45,
                    3
                );
                case Difficulties.EXTREME -> new Band(
                    0.1,
                    0.45,
                    4
                );
                default -> new Band(
                    0.6,
                    0.35,
                    2
                );
            };
        }

        private int roll(RandomSource random) {
            double roll = random.nextDouble();

            if (roll < low) {
                return 0;
            }

            return roll < low + middle ? 1 : 2;
        }
    }

    private record MobSet(
        String name,
        List<String> dungeons,
        List<Identifier> low,
        List<Identifier> middle,
        List<Identifier> high,
        Identifier flying
    ) {
    }
}
