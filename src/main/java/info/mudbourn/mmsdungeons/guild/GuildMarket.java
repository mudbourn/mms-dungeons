package info.mudbourn.mmsdungeons.guild;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import info.mudbourn.mmsdungeons.config.GuildsConfig;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;

final class GuildMarket {

    static final int DEFAULT_SHARE = 60;
    static final int MIN_SHARE = 50;
    static final int MAX_SHARE = 80;
    static final int COUNCIL_PERCENT = 15;
    static final long DEFAULT_RESERVE = 10000L;
    static final int DEFAULT_PENALTY = 100;
    static final int MIN_PENALTY = 50;
    static final int MAX_PENALTY = 200;
    static final int DEFAULT_LIMIT = 64;

    record ItemRule(boolean kept, int limit) {

        static final ItemRule DEFAULT = new ItemRule(
            false,
            0
        );

        static final Codec<ItemRule> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.BOOL
                .fieldOf("kept")
                .forGetter(ItemRule::kept),
            Codec.INT
                .fieldOf("limit")
                .forGetter(ItemRule::limit)
        ).apply(
            instance,
            ItemRule::new
        ));
    }

    record Order(long price, int wanted) {

        static final Codec<Order> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.LONG
                .fieldOf("price")
                .forGetter(Order::price),
            Codec.INT
                .fieldOf("wanted")
                .forGetter(Order::wanted)
        ).apply(
            instance,
            Order::new
        ));
    }

    record QuotaState(long handed, long shortfall) {

        static final QuotaState EMPTY = new QuotaState(
            0L,
            0L
        );

        static final Codec<QuotaState> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.LONG
                .fieldOf("handed")
                .forGetter(QuotaState::handed),
            Codec.LONG
                .fieldOf("shortfall")
                .forGetter(QuotaState::shortfall)
        ).apply(
            instance,
            QuotaState::new
        ));
    }

    static final Codec<GuildMarket> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Codec.INT
            .fieldOf("share")
            .forGetter(market -> market.share),
        Codec.LONG
            .fieldOf("reserve")
            .forGetter(market -> market.reserve),
        Codec.unboundedMap(
                Codec.STRING,
                ItemRule.CODEC
            )
            .fieldOf("rules")
            .forGetter(market -> market.rules),
        Codec.unboundedMap(
                Codec.STRING,
                Order.CODEC
            )
            .fieldOf("orders")
            .forGetter(market -> market.orders),
        Codec.LONG
            .fieldOf("quota")
            .forGetter(market -> market.quota),
        Codec.INT
            .fieldOf("penalty")
            .forGetter(market -> market.penaltyPercent),
        Codec.unboundedMap(
                UUIDUtil.STRING_CODEC,
                QuotaState.CODEC
            )
            .fieldOf("members")
            .forGetter(market -> market.members)
    ).apply(
        instance,
        GuildMarket::new
    ));

    int share;
    long reserve;
    final Map<String, ItemRule> rules;
    final Map<String, Order> orders;
    long quota;
    int penaltyPercent;
    final Map<UUID, QuotaState> members;

    GuildMarket() {
        this(
            DEFAULT_SHARE,
            DEFAULT_RESERVE,
            Map.of(),
            Map.of(),
            GuildsConfig.get().quotaDefault,
            DEFAULT_PENALTY,
            Map.of()
        );
    }

    private GuildMarket(
        int share,
        long reserve,
        Map<String, ItemRule> rules,
        Map<String, Order> orders,
        long quota,
        int penaltyPercent,
        Map<UUID, QuotaState> members
    ) {
        this.share = share;
        this.reserve = reserve;
        this.rules = new HashMap<>(rules);
        this.orders = new HashMap<>(orders);
        this.quota = quota;
        this.penaltyPercent = penaltyPercent;
        this.members = new HashMap<>(members);
    }

    ItemRule rule(String item) {
        return rules.getOrDefault(
            item,
            ItemRule.DEFAULT
        );
    }

    void setRule(
        String item,
        ItemRule rule
    ) {
        if (rule.equals(ItemRule.DEFAULT)) {
            rules.remove(item);
        } else {
            rules.put(
                item,
                rule
            );
        }
    }

    QuotaState state(UUID member) {
        return members.getOrDefault(
            member,
            QuotaState.EMPTY
        );
    }
}
