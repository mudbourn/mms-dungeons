package info.mudbourn.mmsdungeons.expedition;

import info.mudbourn.mmsdungeons.mobs.fangsnclaws.FangsNClaws;
import info.mudbourn.mmsdungeons.mobs.kobolds.Kobolds;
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
import net.minecraft.world.entity.EntityTypes;

final class MobSets {

    private static final Identifier SILVER_SKELETON = FangsNClaws.id("silver_skeleton");
    private static final Identifier EVIL_BAT = FangsNClaws.id("evil_bat");
    private static final Identifier IMP = FangsNClaws.id("imp");
    private static final Identifier GHOST = FangsNClaws.id("ghost");
    private static final Identifier FIRE_GHOST = FangsNClaws.id("fire_ghost");
    private static final Identifier GOLEM = FangsNClaws.id("golem");
    private static final Identifier ICE_GOLEM = FangsNClaws.id("ice_golem");
    private static final Identifier OGRE = FangsNClaws.id("ogre");
    private static final Identifier CAVE_OGRE = FangsNClaws.id("cave_ogre");
    private static final Identifier GOBLIN = FangsNClaws.id("goblin");
    private static final Identifier TAR_CUBE = Orpiment.id("tar_cube");
    private static final Identifier WISP = Orpiment.id("wisp");
    private static final Identifier KOBOLD = Kobolds.id("kobold");

    private static final List<Identifier> ROAMING = List.of(
        EVIL_BAT,
        FangsNClaws.id("mimic"),
        Identifier.withDefaultNamespace("drowned")
    );

    private static final List<MobSet> SETS = List.of(
        new MobSet(
            "kobold_den",
            ExpeditionDraw.DARK,
            List.of(
                KOBOLD,
                Kobolds.id("kobold_zombie"),
                Kobolds.id("kobold_skeleton")
            ),
            List.of(
                Kobolds.id("kobold_warrior"),
                Kobolds.id("kobold_engineer"),
                Kobolds.id("kobold_pirate"),
                Kobolds.id("kobold_captain"),
                Kobolds.id("witherbold")
            ),
            EVIL_BAT,
            KOBOLD
        ),
        new MobSet(
            "goblin_camp",
            ExpeditionDraw.DARK,
            List.of(
                GOBLIN,
                FangsNClaws.id("dart_goblin")
            ),
            List.of(
                OGRE,
                CAVE_OGRE
            ),
            EVIL_BAT,
            GOBLIN
        ),
        new MobSet(
            "silver_skeletons",
            ExpeditionDraw.DARK,
            List.of(
                Identifier.withDefaultNamespace("skeleton"),
                SILVER_SKELETON
            ),
            List.of(
                SILVER_SKELETON,
                Identifier.withDefaultNamespace("wither_skeleton")
            ),
            EVIL_BAT,
            SILVER_SKELETON
        ),
        new MobSet(
            "orpiment",
            ExpeditionDraw.DARK,
            List.of(TAR_CUBE),
            List.of(WISP),
            WISP,
            TAR_CUBE
        ),
        new MobSet(
            "scorpions",
            ExpeditionDraw.TEMPLE,
            List.of(
                FangsNClaws.id("scorpion"),
                FangsNClaws.id("desert_scorpion")
            ),
            List.of(
                FangsNClaws.id("frost_scorpion"),
                FangsNClaws.id("nether_scorpion")
            ),
            EVIL_BAT,
            FangsNClaws.id("scorpion")
        ),
        new MobSet(
            "imps",
            ExpeditionDraw.TEMPLE,
            List.of(IMP),
            List.of(
                IMP,
                FangsNClaws.id("hell_ogre")
            ),
            IMP,
            IMP
        ),
        new MobSet(
            "golems",
            ExpeditionDraw.TEMPLE,
            List.of(GOLEM),
            List.of(ICE_GOLEM),
            EVIL_BAT,
            GOLEM
        ),
        new MobSet(
            "ghosts",
            ExpeditionDraw.TEMPLE,
            List.of(GHOST),
            List.of(FIRE_GHOST),
            GHOST,
            GHOST
        )
    );

    private static final Body OGRE_BODY = new Body(
        30.0,
        5.0,
        2.0,
        0.7
    );

    private static final Map<Identifier, Body> BODIES = Map.of(
        OGRE,
        OGRE_BODY,
        CAVE_OGRE,
        OGRE_BODY,
        FangsNClaws.id("hell_ogre"),
        OGRE_BODY,
        GOLEM,
        new Body(
            30.0,
            4.0,
            4.0,
            0.6
        ),
        ICE_GOLEM,
        new Body(
            40.0,
            5.0,
            4.0,
            0.6
        ),
        IMP,
        new Body(
            12.0,
            1.5,
            0.0,
            1.0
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
                .filter(set -> set.dungeon().equals(dungeon))
                .toList(),
            random
        ).name();
    }

    static boolean has(
        String dungeon,
        String name
    ) {
        return SETS.stream()
            .anyMatch(set -> set.dungeon().equals(dungeon) && set.name().equals(name));
    }

    static EntityType<?> pick(
        ExpeditionData.Run run,
        EntityType<?> filed,
        RandomSource random
    ) {
        MobSet set = of(run);

        if (set == null || filed == EntityTypes.DROWNED) {
            return filed;
        }

        if (filed == EntityTypes.PHANTOM || filed == EntityTypes.VEX) {
            return type(set.flying());
        }

        boolean strong = random.nextDouble() < strongShare(run.difficulty);

        return type(Util.getRandom(
            strong ? set.strong() : set.common(),
            random
        ));
    }

    static EntityType<?> spawner(
        ExpeditionData.Run run,
        EntityType<?> filed
    ) {
        MobSet set = of(run);

        return set == null ? filed : type(set.spawner());
    }

    static Map<String, List<Identifier>> bySet() {
        Map<String, List<Identifier>> mobs = new LinkedHashMap<>();

        for (MobSet set : SETS) {
            mobs.put(
                set.name(),
                Stream.of(
                    set.common(),
                    set.strong(),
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

    static Body body(EntityType<?> type) {
        return BODIES.get(BuiltInRegistries.ENTITY_TYPE.getKey(type));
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

    private static double strongShare(String difficulty) {
        return switch (difficulty) {
            case Difficulties.EASY -> 0.1;
            case Difficulties.HARD -> 0.5;
            case Difficulties.EXTREME -> 0.75;
            default -> 0.25;
        };
    }

    record Body(
        double health,
        double damage,
        double armor,
        double scale
    ) {
    }

    private record MobSet(
        String name,
        String dungeon,
        List<Identifier> common,
        List<Identifier> strong,
        Identifier flying,
        Identifier spawner
    ) {
    }
}
