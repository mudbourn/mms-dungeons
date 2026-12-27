package info.mudbourn.mmsdungeons.expedition;

import info.mudbourn.mmsdungeons.guild.Guild;
import java.util.List;

public final class Difficulties {

    public static final String EASY = "easy";
    public static final String HARD = "hard";
    public static final String EXTREME = "extreme";
    public static final List<String> ORDER = List.of(
        EASY,
        "normal",
        HARD,
        EXTREME
    );

    private Difficulties() {
    }

    public static boolean atLeast(
        String difficulty,
        String lowest
    ) {
        int wanted = ORDER.indexOf(lowest);

        return wanted >= 0 && ORDER.indexOf(difficulty) >= wanted;
    }

    static boolean unlocked(
        Guild guild,
        String difficulty
    ) {
        int rank = ORDER.indexOf(difficulty);

        if (rank <= 0 || guild.isPublic) {
            return rank == 0;
        }

        return guild.clears()
            .stream()
            .anyMatch(clear -> ORDER.indexOf(clear.difficulty()) >= rank - 1);
    }
}
