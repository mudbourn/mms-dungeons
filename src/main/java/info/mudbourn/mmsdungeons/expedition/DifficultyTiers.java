package info.mudbourn.mmsdungeons.expedition;

import info.mudbourn.mmsdungeons.MmsDungeons;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import net.dungeonz.dungeon.Dungeon;

public final class DifficultyTiers {

    private static final float NORMAL_SPAWN_BLEND = 0.75F;
    private static final Map<String, Mobs> MOBS = Map.of(
        "dark_dungeon",
        new Mobs(
            List.of(
                1.0F,
                1.25F,
                2.0F,
                3.0F
            ),
            List.of(
                1.0F,
                1.25F,
                2.0F,
                3.0F
            ),
            List.of(
                1.0F,
                1.25F,
                2.0F,
                3.0F
            )
        ),
        "temple_dungeon",
        new Mobs(
            List.of(
                1.0F,
                1.5F,
                2.5F,
                4.0F,
                6.0F
            ),
            List.of(
                1.0F,
                1.5F,
                2.5F,
                4.0F,
                4.0F
            ),
            List.of(
                1.0F,
                1.5F,
                2.5F,
                4.0F,
                15.0F
            )
        )
    );
    private static final List<Float> SPEED = List.of(
        1.0F,
        1.1F,
        1.2F,
        1.3F,
        1.3F
    );

    private DifficultyTiers() {
    }

    public static void apply(Dungeon dungeon) {
        Mobs mobs = MOBS.get(dungeon.getDungeonTypeId());

        if (mobs == null || dungeon.getDifficultyList().size() >= mobs.health.size()) {
            return;
        }

        dungeon.getBlockIdEntitySpawnChanceMap().values().forEach(DifficultyTiers::spreadChances);

        Map<String, List<String>> chests = dungeon.getDifficultyLootTableIdMap();
        List<String> middleChests = Stream.concat(
            chests.get(Difficulties.NORMAL).stream(),
            chests.get(Difficulties.HARD).stream()
        ).toList();

        shift(chests);
        chests.put(
            Difficulties.HARD,
            middleChests
        );

        Map<String, String> bossLoot = dungeon.getDifficultyBossLootTableMap();

        shift(bossLoot);
        bossLoot.put(
            Difficulties.HARD,
            MmsDungeons.id("chests/" + dungeon.getDungeonTypeId() + "_middle_boss_loot").toString()
        );

        shift(dungeon.getDifficultyRequiredItemCountMap());
        Stream.of(
            dungeon.getDifficultyBossHealthModificatorMap(),
            dungeon.getDifficultyBossDamageModificatorMap(),
            dungeon.getDifficultyBossProtectionModificatorMap(),
            dungeon.getDifficultyBossSpeedModificatorMap()
        ).forEach(DifficultyTiers::shift);

        fill(
            dungeon.getDifficultyMobHealthModificatorMap(),
            mobs.health
        );
        fill(
            dungeon.getDifficultyMobDamageModificatorMap(),
            mobs.damage
        );
        fill(
            dungeon.getDifficultyMobProtectionModificatorMap(),
            mobs.protection
        );
        fill(
            dungeon.getDifficultyMobSpeedModificatorMap(),
            SPEED.subList(
                0,
                mobs.health.size()
            )
        );

        dungeon.getDifficultyList().clear();
        dungeon.getDifficultyList().addAll(Difficulties.ORDER.subList(
            0,
            mobs.health.size()
        ));
    }

    private static void spreadChances(HashMap<String, Float> chances) {
        Float easy = chances.get(Difficulties.EASY);
        Float normal = chances.get(Difficulties.NORMAL);
        Float hard = chances.get(Difficulties.HARD);

        shift(chances);

        if (normal != null && hard != null) {
            chances.put(
                Difficulties.HARD,
                (normal + hard) / 2.0F
            );
        }

        if (easy != null && normal != null) {
            chances.put(
                Difficulties.NORMAL,
                easy + (normal - easy) * NORMAL_SPAWN_BLEND
            );
        }
    }

    private static <T> void shift(Map<String, T> values) {
        T extreme = values.get(Difficulties.EXTREME);

        if (extreme != null) {
            values.put(
                Difficulties.INSANE,
                extreme
            );
        }

        T hard = values.get(Difficulties.HARD);

        if (hard != null) {
            values.put(
                Difficulties.EXTREME,
                hard
            );
        }
    }

    private static void fill(
        Map<String, Float> values,
        List<Float> tiers
    ) {
        for (int tier = 0; tier < tiers.size(); tier++) {
            values.put(
                Difficulties.ORDER.get(tier),
                tiers.get(tier)
            );
        }
    }

    private record Mobs(
        List<Float> health,
        List<Float> damage,
        List<Float> protection
    ) {
    }
}
