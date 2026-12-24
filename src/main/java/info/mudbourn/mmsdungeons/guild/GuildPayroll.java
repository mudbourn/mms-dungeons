package info.mudbourn.mmsdungeons.guild;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;

public final class GuildPayroll {

    static final int DEFAULT_DAYS = 7;

    static final Codec<GuildPayroll> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Codec.LONG
            .optionalFieldOf(
                "dues",
                0L
            )
            .forGetter(payroll -> payroll.dues),
        Codec.INT
            .optionalFieldOf(
                "days",
                DEFAULT_DAYS
            )
            .forGetter(payroll -> payroll.days),
        Codec.LONG
            .optionalFieldOf(
                "next",
                0L
            )
            .forGetter(payroll -> payroll.next),
        Codec.unboundedMap(
                GuildRank.CODEC,
                Codec.LONG
            )
            .optionalFieldOf(
                "pay",
                Map.of()
            )
            .forGetter(payroll -> payroll.pay),
        UUIDUtil.CODEC
            .listOf()
            .optionalFieldOf(
                "seen",
                List.of()
            )
            .forGetter(payroll -> List.copyOf(payroll.seen)),
        UUIDUtil.CODEC
            .listOf()
            .optionalFieldOf(
                "newcomers",
                List.of()
            )
            .forGetter(payroll -> List.copyOf(payroll.newcomers))
    ).apply(
        instance,
        GuildPayroll::new
    ));

    long dues;
    int days;
    long next;
    final Map<GuildRank, Long> pay;
    final Set<UUID> seen;
    final Set<UUID> newcomers;

    GuildPayroll() {
        this(
            0L,
            DEFAULT_DAYS,
            0L,
            Map.of(),
            List.of(),
            List.of()
        );
    }

    private GuildPayroll(
        long dues,
        int days,
        long next,
        Map<GuildRank, Long> pay,
        List<UUID> seen,
        List<UUID> newcomers
    ) {
        this.dues = dues;
        this.days = days;
        this.next = next;
        this.pay = new HashMap<>(pay);
        this.seen = new HashSet<>(seen);
        this.newcomers = new HashSet<>(newcomers);
    }

    long pay(GuildRank rank) {
        return pay.getOrDefault(
            rank,
            0L
        );
    }

    boolean active() {
        return dues > 0L || pay.values().stream().anyMatch(amount -> amount > 0L);
    }

    void restart(long today) {
        next = today + days;
        seen.clear();
    }

    void remove(UUID member) {
        seen.remove(member);
        newcomers.remove(member);
    }
}
