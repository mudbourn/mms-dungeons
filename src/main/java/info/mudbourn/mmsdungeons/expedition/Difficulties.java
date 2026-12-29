package info.mudbourn.mmsdungeons.expedition;

import java.util.List;
import net.minecraft.network.chat.Component;

public final class Difficulties {

    public static final String EASY = "easy";
    public static final String NORMAL = "normal";
    public static final String HARD = "hard";
    public static final String EXTREME = "extreme";
    public static final String INSANE = "insane";
    public static final List<String> ORDER = List.of(
        EASY,
        NORMAL,
        HARD,
        EXTREME,
        INSANE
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

    public static RunResult.Tier tier(String difficulty) {
        return RunResult.Tier.ofRank(ORDER.indexOf(difficulty));
    }

    public static Component name(String difficulty) {
        return ORDER.contains(difficulty)
            ? Component.translatable(
                "gui.mms_dungeons.tier",
                tier(difficulty).label()
            )
            : Component.literal(difficulty);
    }
}
