package info.mudbourn.mmsdungeons.expedition;

import info.mudbourn.mmsdungeons.config.FeaturesConfig;
import info.mudbourn.mmsdungeons.mobs.fangsnclaws.FangsNClaws;
import info.mudbourn.mmsdungeons.mobs.orpiment.Orpiment;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import net.dungeonz.dungeon.Dungeon;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

final class ExpeditionDraw {

    static final String DARK = "dark_dungeon";
    static final String TEMPLE = "temple_dungeon";
    private static final String NORMAL = "normal";

    private static final Identifier WRAITH = Orpiment.id("wraith");
    private static final Identifier GOLEM = FangsNClaws.id("golem");
    private static final Identifier WARDEN = Identifier.withDefaultNamespace("warden");
    private static final Identifier RAVAGER = Identifier.withDefaultNamespace("ravager");

    private static final List<Candidate> CANDIDATES = List.of(
        new Candidate(
            DARK,
            Difficulties.EASY,
            WRAITH,
            new Stats(
                1.0F,
                0.75F,
                1.0F,
                1.0F
            )
        ),
        new Candidate(
            DARK,
            NORMAL,
            WARDEN,
            new Stats(
                2.0F,
                1.0F,
                2.0F,
                1.15F
            )
        ),
        new Candidate(
            DARK,
            Difficulties.HARD,
            WARDEN,
            new Stats(
                4.0F,
                1.25F,
                4.0F,
                1.3F
            )
        ),
        new Candidate(
            TEMPLE,
            Difficulties.EASY,
            GOLEM,
            new Stats(
                1.0F,
                0.7F,
                1.0F,
                1.0F
            )
        ),
        new Candidate(
            TEMPLE,
            NORMAL,
            RAVAGER,
            new Stats(
                7.5F,
                2.0F,
                7.5F,
                1.15F
            )
        ),
        new Candidate(
            TEMPLE,
            Difficulties.HARD,
            RAVAGER,
            new Stats(
                10.0F,
                3.0F,
                10.0F,
                1.3F
            )
        ),
        new Candidate(
            TEMPLE,
            Difficulties.EXTREME,
            RAVAGER,
            new Stats(
                15.0F,
                4.0F,
                10.0F,
                1.3F
            )
        )
    );

    private ExpeditionDraw() {
    }

    static List<Candidate> candidates(String difficulty) {
        return CANDIDATES.stream()
            .filter(candidate -> candidate.difficulty().equals(difficulty) && candidate.available())
            .toList();
    }

    static List<Kind> kinds() {
        return CANDIDATES.stream()
            .map(candidate -> new Kind(
                candidate.dungeon(),
                candidate.difficulty()
            ))
            .distinct()
            .toList();
    }

    static List<Identifier> bosses() {
        return CANDIDATES.stream()
            .map(Candidate::boss)
            .distinct()
            .toList();
    }

    static Stats stats(
        String dungeon,
        String difficulty,
        Identifier boss
    ) {
        return CANDIDATES.stream()
            .filter(candidate -> candidate.is(
                dungeon,
                boss
            ) && candidate.difficulty().equals(difficulty))
            .map(Candidate::stats)
            .findFirst()
            .orElse(null);
    }

    static Candidate draw(
        List<Candidate> fitting,
        Collection<UUID> group,
        UUID leader,
        String difficulty,
        ExpeditionProgress progress,
        RandomSource random
    ) {
        ExpeditionProgress.Unfinished unfinished = progress.unfinished(
            leader,
            difficulty
        );

        if (unfinished != null) {
            for (Candidate candidate : fitting) {
                if (candidate.is(
                    unfinished.dungeon(),
                    unfinished.boss()
                )) {
                    return candidate;
                }
            }
        }

        Identifier previous = progress.lastBoss(leader);
        List<Candidate> others = fitting.stream()
            .filter(candidate -> !candidate.boss().equals(previous))
            .toList();
        List<Candidate> pool = others.isEmpty() ? fitting : others;

        if (pool.isEmpty()) {
            return null;
        }

        double total = pool.stream()
            .mapToDouble(candidate -> weight(
                candidate,
                group,
                progress
            ))
            .sum();
        double roll = random.nextDouble() * total;

        for (Candidate candidate : pool) {
            roll -= weight(
                candidate,
                group,
                progress
            );

            if (roll < 0) {
                return candidate;
            }
        }

        return pool.getLast();
    }

    static String mobs(
        Candidate drawn,
        UUID leader,
        ExpeditionProgress progress,
        RandomSource random
    ) {
        ExpeditionProgress.Unfinished unfinished = progress.unfinished(
            leader,
            drawn.difficulty()
        );
        boolean kept = unfinished != null
            && drawn.is(
                unfinished.dungeon(),
                unfinished.boss()
            )
            && MobSets.has(
                drawn.dungeon(),
                unfinished.mobs()
            );

        return kept ? unfinished.mobs() : MobSets.draw(
            drawn.dungeon(),
            random
        );
    }

    private static double weight(
        Candidate candidate,
        Collection<UUID> group,
        ExpeditionProgress progress
    ) {
        boolean beaten = group.stream()
            .anyMatch(player -> progress.beaten(
                player,
                candidate.boss()
            ) > 0);

        return beaten ? 1.0 : FeaturesConfig.get().newBossWeight;
    }

    record Stats(
        float health,
        float damage,
        float protection,
        float speed
    ) {
    }

    record Kind(
        String dungeon,
        String difficulty
    ) {
    }

    record Candidate(
        String dungeon,
        String difficulty,
        Identifier boss,
        Stats stats
    ) {

        boolean is(
            String otherDungeon,
            Identifier otherBoss
        ) {
            return dungeon.equals(otherDungeon) && boss.equals(otherBoss);
        }

        Dungeon loaded() {
            return Dungeon.getDungeon(dungeon);
        }

        private boolean available() {
            Dungeon loaded = loaded();

            return loaded != null && loaded.getDifficultyList().contains(difficulty);
        }
    }
}
