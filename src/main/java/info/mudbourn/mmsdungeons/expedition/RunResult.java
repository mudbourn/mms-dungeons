package info.mudbourn.mmsdungeons.expedition;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import info.mudbourn.mmseconomy.economy.Currency;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

public record RunResult(
    int score,
    int ticks,
    int downs,
    Share survivors,
    Share rooms,
    Share mobs,
    Share chests,
    long haul,
    long offered,
    List<String> members,
    long endedAt
) {

    public static final Codec<RunResult> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Codec.INT.fieldOf("score").forGetter(RunResult::score),
        Codec.INT.fieldOf("ticks").forGetter(RunResult::ticks),
        Codec.INT.fieldOf("downs").forGetter(RunResult::downs),
        Share.CODEC.fieldOf("survivors").forGetter(RunResult::survivors),
        Share.CODEC.fieldOf("rooms").forGetter(RunResult::rooms),
        Share.CODEC.fieldOf("mobs").forGetter(RunResult::mobs),
        Share.CODEC.fieldOf("chests").forGetter(RunResult::chests),
        Codec.LONG.fieldOf("haul").forGetter(RunResult::haul),
        Codec.LONG.fieldOf("offered").forGetter(RunResult::offered),
        Codec.STRING.listOf().fieldOf("members").forGetter(RunResult::members),
        Codec.LONG.fieldOf("ended_at").forGetter(RunResult::endedAt)
    ).apply(
        instance,
        RunResult::new
    ));

    static final Comparator<RunResult> BEST_FIRST = Comparator.comparingInt(RunResult::score)
        .thenComparingLong(RunResult::haul)
        .reversed()
        .thenComparingInt(RunResult::ticks);

    private static final int TICKS_PER_SECOND = 20;
    private static final int PAR_BASE_SECONDS = 60;
    private static final int PAR_ROOM_SECONDS = 20;
    private static final int PAR_MOB_SECONDS = 6;
    private static final int PAR_CHEST_SECONDS = 10;
    private static final double SLOWEST_PAR = 3.0;
    private static final double DOWNS_PER_MEMBER = 2.0;
    private static final int SPEED_POINTS = 200;
    private static final int DOWNS_POINTS = 100;
    private static final int SURVIVOR_POINTS = 100;
    private static final int MOB_POINTS = 200;
    private static final int CHEST_POINTS = 150;
    private static final int ROOM_POINTS = 150;
    private static final int HAUL_POINTS = 100;

    static RunResult grade(
        int ticks,
        int size,
        int downs,
        Share survivors,
        Share rooms,
        Share mobs,
        Share chests,
        long haul,
        long offered,
        List<String> members
    ) {
        double par = TICKS_PER_SECOND * (PAR_BASE_SECONDS
            + PAR_ROOM_SECONDS * size
            + PAR_MOB_SECONDS * mobs.of()
            + PAR_CHEST_SECONDS * chests.of());
        double speed = (SLOWEST_PAR - ticks / par) / (SLOWEST_PAR - 1.0);
        double steadiness = 1.0 - downs / (DOWNS_PER_MEMBER * Math.max(
            1,
            survivors.of()
        ));
        double taken = offered == 0 ? 1.0 : (double) haul / offered;

        double points = SPEED_POINTS * share(speed)
            + DOWNS_POINTS * share(steadiness)
            + SURVIVOR_POINTS * survivors.part()
            + MOB_POINTS * mobs.part()
            + CHEST_POINTS * chests.part()
            + ROOM_POINTS * rooms.part()
            + HAUL_POINTS * share(taken);

        return new RunResult(
            (int) Math.round(points),
            ticks,
            downs,
            survivors,
            rooms,
            mobs,
            chests,
            haul,
            offered,
            members,
            System.currentTimeMillis()
        );
    }

    private static double share(double value) {
        return Math.clamp(
            value,
            0.0,
            1.0
        );
    }

    public Tier tier() {
        for (Tier tier : Tier.values()) {
            if (score >= tier.lowest) {
                return tier;
            }
        }

        return Tier.D;
    }

    public String points() {
        return String.format(
            Locale.ROOT,
            "%.1f",
            score / 10.0
        );
    }

    public String time() {
        return time(ticks);
    }

    public static String time(int ticks) {
        int seconds = ticks / TICKS_PER_SECOND;

        return String.format(
            Locale.ROOT,
            "%d:%02d",
            seconds / 60,
            seconds % 60
        );
    }

    public List<Component> details() {
        return List.of(
            detail(
                "time",
                time()
            ),
            detail(
                "downs",
                downs
            ),
            detail(
                "survivors",
                survivors.done(),
                survivors.of()
            ),
            detail(
                "rooms",
                rooms.done(),
                rooms.of()
            ),
            detail(
                "mobs",
                mobs.done(),
                mobs.of()
            ),
            detail(
                "chests",
                chests.done(),
                chests.of()
            ),
            detail(
                "haul",
                Currency.format(haul),
                Currency.format(offered)
            )
        );
    }

    private static Component detail(
        String key,
        Object... values
    ) {
        return Component.translatable(
            "gui.mms_dungeons.expedition.score." + key,
            values
        );
    }

    public enum Tier {
        S(
            950,
            ChatFormatting.GOLD
        ),
        A(
            850,
            ChatFormatting.GREEN
        ),
        B(
            700,
            ChatFormatting.AQUA
        ),
        C(
            500,
            ChatFormatting.YELLOW
        ),
        D(
            0,
            ChatFormatting.GRAY
        );

        private final int lowest;
        private final ChatFormatting color;

        Tier(
            int lowest,
            ChatFormatting color
        ) {
            this.lowest = lowest;
            this.color = color;
        }

        public static Tier ofRank(int rank) {
            return values()[values().length - 1 - Math.clamp(
                rank,
                0,
                values().length - 1
            )];
        }

        public int rank() {
            return values().length - 1 - ordinal();
        }

        public Component label() {
            return Component.literal(name()).withStyle(
                color,
                ChatFormatting.BOLD
            );
        }
    }

    public record Share(
        int done,
        int of
    ) {

        private static final Codec<Share> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.fieldOf("done").forGetter(Share::done),
            Codec.INT.fieldOf("of").forGetter(Share::of)
        ).apply(
            instance,
            Share::new
        ));

        private double part() {
            return of == 0 ? 1.0 : (double) done / of;
        }
    }
}
