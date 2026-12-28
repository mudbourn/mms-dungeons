package info.mudbourn.mmsdungeons.guild;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;

public final class Guild {

    private static final MapCodec<Guild> CORE_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
        UUIDUtil.CODEC
            .fieldOf("id")
            .forGetter(guild -> guild.id),
        Codec.STRING
            .fieldOf("name")
            .forGetter(guild -> guild.name),
        Codec.BOOL
            .fieldOf("public")
            .forGetter(guild -> guild.isPublic),
        UUIDUtil.CODEC
            .optionalFieldOf("master")
            .forGetter(guild -> Optional.ofNullable(guild.master)),
        UUIDUtil.CODEC
            .listOf()
            .fieldOf("members")
            .forGetter(guild -> guild.members),
        Codec.STRING
            .fieldOf("charter")
            .forGetter(guild -> guild.charter),
        Codec.LONG
            .fieldOf("joinFee")
            .forGetter(guild -> guild.joinFee),
        GlobalPos.CODEC
            .optionalFieldOf("portal")
            .forGetter(guild -> Optional.ofNullable(guild.portal)),
        Codec.INT
            .fieldOf("commissionPercent")
            .forGetter(guild -> guild.commissionPercent),
        UUIDUtil.CODEC
            .listOf()
            .optionalFieldOf(
                "banished",
                List.of()
            )
            .forGetter(guild -> guild.banished),
        UUIDUtil.CODEC
            .listOf()
            .optionalFieldOf(
                "moveOut",
                List.of()
            )
            .forGetter(guild -> guild.moveOut),
        Codec.unboundedMap(
                UUIDUtil.STRING_CODEC,
                GuildRank.CODEC
            )
            .optionalFieldOf(
                "ranks",
                Map.of()
            )
            .forGetter(guild -> guild.ranks),
        Codec.LONG
            .optionalFieldOf(
                "masterSeen",
                0L
            )
            .forGetter(guild -> guild.masterSeen),
        Codec.BOOL
            .optionalFieldOf(
                "landReady",
                false
            )
            .forGetter(guild -> guild.landReady),
        GuildPayroll.CODEC
            .optionalFieldOf("payroll")
            .forGetter(guild -> Optional.of(guild.payroll)),
        GuildIdentity.CODEC
            .optionalFieldOf("identity")
            .forGetter(guild -> Optional.of(guild.identity))
    ).apply(
        instance,
        Guild::new
    ));

    public static final Codec<Guild> CODEC = Codec.mapPair(
            Codec.mapPair(
                CORE_CODEC,
                GuildClear.CODEC
                    .listOf()
                    .optionalFieldOf(
                        "clears",
                        List.of()
                    )
            ),
            GuildMarket.CODEC.optionalFieldOf("market")
        )
        .xmap(
            pair -> pair.getFirst()
                .getFirst()
                .restore(
                    pair.getFirst().getSecond(),
                    pair.getSecond()
                ),
            guild -> Pair.of(
                Pair.of(
                    guild,
                    guild.clears
                ),
                Optional.of(guild.market)
            )
        )
        .codec();

    private static final Set<String> MINOR_WORDS = Set.of(
        "a",
        "an",
        "the",
        "and",
        "but",
        "or",
        "nor",
        "for",
        "so",
        "yet",
        "of",
        "in",
        "on",
        "at",
        "to",
        "by",
        "up",
        "as",
        "from",
        "with",
        "into",
        "over"
    );

    public final UUID id;
    public String name;
    public final boolean isPublic;
    public UUID master;
    public final List<UUID> members;
    public String charter;
    public long joinFee;
    public GlobalPos portal;
    public int commissionPercent;
    public final List<UUID> banished;
    public final List<UUID> moveOut;
    private final Map<UUID, GuildRank> ranks;
    public long masterSeen;
    boolean landReady;
    final GuildPayroll payroll;
    GuildIdentity identity;
    final List<GuildClear> clears = new ArrayList<>();
    GuildMarket market = new GuildMarket();

    public Guild(
        UUID id,
        String name,
        boolean isPublic,
        UUID master,
        int commissionPercent
    ) {
        this.id = id;
        this.name = displayName(name);
        this.isPublic = isPublic;
        this.members = new ArrayList<>();
        this.banished = new ArrayList<>();
        this.moveOut = new ArrayList<>();
        this.ranks = new HashMap<>();
        this.charter = "";
        this.commissionPercent = commissionPercent;
        this.payroll = new GuildPayroll();
        this.identity = GuildIdentity.of(this.name);

        if (master != null) {
            setMaster(master);
        }
    }

    private Guild(
        UUID id,
        String name,
        boolean isPublic,
        Optional<UUID> master,
        List<UUID> members,
        String charter,
        long joinFee,
        Optional<GlobalPos> portal,
        int commissionPercent,
        List<UUID> banished,
        List<UUID> moveOut,
        Map<UUID, GuildRank> ranks,
        long masterSeen,
        boolean landReady,
        Optional<GuildPayroll> payroll,
        Optional<GuildIdentity> identity
    ) {
        this.id = id;
        this.name = displayName(name);
        this.isPublic = isPublic;
        this.master = master.orElse(null);
        this.members = new ArrayList<>(members);
        this.charter = charter;
        this.joinFee = joinFee;
        this.portal = portal.orElse(null);
        this.commissionPercent = commissionPercent;
        this.banished = new ArrayList<>(banished);
        this.moveOut = new ArrayList<>(moveOut);
        this.ranks = new HashMap<>(ranks);
        this.masterSeen = masterSeen;
        this.landReady = landReady;
        this.payroll = payroll.orElseGet(GuildPayroll::new);
        this.identity = identity.orElseGet(() -> GuildIdentity.of(this.name));
    }

    private Guild restore(
        List<GuildClear> savedClears,
        Optional<GuildMarket> savedMarket
    ) {
        clears.addAll(savedClears);
        savedMarket.ifPresent(saved -> market = saved);

        return this;
    }

    public List<GuildClear> clears() {
        return List.copyOf(clears);
    }

    void recordClear(
        String dungeon,
        String difficulty
    ) {
        for (int i = 0; i < clears.size(); i++) {
            GuildClear clear = clears.get(i);

            if (clear.dungeon().equals(dungeon) && clear.difficulty().equals(difficulty)) {
                clears.set(
                    i,
                    new GuildClear(
                        dungeon,
                        difficulty,
                        clear.count() + 1
                    )
                );

                return;
            }
        }

        clears.add(new GuildClear(
            dungeon,
            difficulty,
            1
        ));
    }

    public GuildIdentity identity() {
        return identity;
    }

    public boolean has(UUID player) {
        return members.contains(player);
    }

    public GuildRank rank(UUID player) {
        if (player.equals(master)) {
            return GuildRank.GUILDMASTER;
        }

        return has(player) ? ranks.getOrDefault(
            player,
            GuildRank.MEMBER
        ) : null;
    }

    void setRank(
        UUID member,
        GuildRank rank
    ) {
        if (rank == GuildRank.BUILDER || rank == GuildRank.OFFICER) {
            ranks.put(
                member,
                rank
            );
        } else {
            ranks.remove(member);
        }
    }

    void setMaster(UUID next) {
        if (master != null && !master.equals(next) && has(master)) {
            ranks.put(
                master,
                GuildRank.OFFICER
            );
        }

        master = next;
        masterSeen = System.currentTimeMillis();
        ranks.remove(next);

        if (!has(next)) {
            members.add(next);
        }
    }

    void removeMember(UUID member) {
        members.remove(member);
        ranks.remove(member);
        payroll.remove(member);
        market.members.remove(member);
    }

    public static String displayName(String typed) {
        String split = typed.replaceAll(
            "(?<=[\\p{Ll}0-9])(?=\\p{Lu})",
            " "
        );
        String spaced = split.replaceAll(
            "[_-]",
            " "
        );
        List<String> words = new ArrayList<>();

        for (String word : spaced.trim().split("\\s+")) {
            if (!word.isEmpty()) {
                words.add(word);
            }
        }

        StringBuilder name = new StringBuilder();

        for (int i = 0; i < words.size(); i++) {
            String word = words.get(i);
            String lower = word.toLowerCase(Locale.ROOT);

            if (i > 0) {
                name.append(' ');
            }

            if (i > 0 && i < words.size() - 1 && MINOR_WORDS.contains(lower)) {
                name.append(lower);
            } else {
                String initial = word.substring(
                    0,
                    1
                );

                name.append(initial.toUpperCase(Locale.ROOT)).append(word.substring(1));
            }
        }

        return name.toString();
    }

    public String commandName() {
        return name.replace(
            ' ',
            '_'
        );
    }

    static String lookupKey(String name) {
        return name.toLowerCase(Locale.ROOT).replaceAll(
            "[\\s_-]",
            ""
        );
    }
}
