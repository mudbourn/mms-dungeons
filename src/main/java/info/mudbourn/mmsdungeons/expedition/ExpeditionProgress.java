package info.mudbourn.mmsdungeons.expedition;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import info.mudbourn.mmsdungeons.MmsDungeons;
import info.mudbourn.mmsdungeons.config.FeaturesConfig;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

public final class ExpeditionProgress extends SavedData {

    private static final long MINUTE_MILLIS = 60_000L;
    private static final long HOUR_MILLIS = 3_600_000L;

    private static final Codec<ExpeditionProgress> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Record.CODEC.listOf().fieldOf("players").forGetter(data -> List.copyOf(data.players.values()))
    ).apply(
        instance,
        ExpeditionProgress::new
    ));

    private static final SavedDataType<ExpeditionProgress> TYPE = new SavedDataType<>(
        MmsDungeons.id("expedition_progress"),
        ExpeditionProgress::new,
        CODEC,
        DataFixTypes.LEVEL
    );

    private final Map<UUID, Record> players = new HashMap<>();

    private ExpeditionProgress() {
    }

    private ExpeditionProgress(List<Record> records) {
        records.forEach(record -> players.put(
            record.player,
            record
        ));
    }

    public static ExpeditionProgress get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    public int beaten(
        UUID player,
        Identifier boss
    ) {
        return clears(
            player,
            boss
        ).values()
            .stream()
            .mapToInt(Clears::count)
            .sum();
    }

    Map<String, Clears> clears(
        UUID player,
        Identifier boss
    ) {
        return read(player).bosses.getOrDefault(
            boss,
            Map.of()
        );
    }

    boolean metBoss(
        UUID player,
        Identifier boss
    ) {
        return read(player).bosses.containsKey(boss);
    }

    void meetBoss(
        UUID player,
        Identifier boss
    ) {
        if (!metBoss(
            player,
            boss
        )) {
            write(player).bosses.put(
                boss,
                new HashMap<>()
            );
        }
    }

    void recordBoss(
        UUID player,
        Identifier boss,
        String difficulty,
        int ticks
    ) {
        meetBoss(
            player,
            boss
        );

        write(player).bosses.get(boss).merge(
            difficulty,
            new Clears(
                1,
                ticks
            ),
            Clears::add
        );
    }

    boolean metMob(
        UUID player,
        Identifier mob
    ) {
        return read(player).mobs.containsKey(mob);
    }

    int mobKills(
        UUID player,
        Identifier mob
    ) {
        return read(player).mobs.getOrDefault(
            mob,
            0
        );
    }

    void meetMob(
        UUID player,
        Identifier mob
    ) {
        if (!metMob(
            player,
            mob
        )) {
            write(player).mobs.put(
                mob,
                0
            );
        }
    }

    void killMob(
        UUID player,
        Identifier mob
    ) {
        write(player).mobs.merge(
            mob,
            1,
            Integer::sum
        );
    }

    int rank(UUID player) {
        return read(player).rank;
    }

    int rankMarks(UUID player) {
        return read(player).rankMarks;
    }

    void setRank(
        UUID player,
        int rank,
        int marks
    ) {
        Record record = write(player);

        record.rank = rank;
        record.rankMarks = marks;
    }

    public boolean aerialVisited(UUID player) {
        return read(player).aerialVisited;
    }

    public void visitAerial(UUID player) {
        write(player).aerialVisited = true;
    }

    boolean aerialEarned(UUID player) {
        return read(player).aerialEarned;
    }

    void earnAerial(UUID player) {
        write(player).aerialEarned = true;
    }

    boolean beatenChainedGod(UUID player) {
        return read(player).chainedGod;
    }

    public void beatChainedGod(UUID player) {
        write(player).chainedGod = true;
    }

    public boolean councilVisitor(UUID player) {
        return read(player).councilVisitor;
    }

    public void setCouncilVisitor(
        UUID player,
        boolean visitor
    ) {
        if (councilVisitor(player) != visitor) {
            write(player).councilVisitor = visitor;
        }
    }

    Identifier lastBoss(UUID player) {
        return read(player).lastBoss.orElse(null);
    }

    void setLastBoss(
        UUID player,
        Identifier boss
    ) {
        write(player).lastBoss = Optional.of(boss);
    }

    int waitSeconds(UUID player) {
        long left = read(player).waitUntil - System.currentTimeMillis();

        return left <= 0 ? 0 : (int) ((left + 999) / 1000);
    }

    void startWait(UUID player) {
        write(player).waitUntil = System.currentTimeMillis() + (long) (FeaturesConfig.get().waitMinutes * MINUTE_MILLIS);
    }

    Unfinished unfinished(
        UUID player,
        String difficulty
    ) {
        long oldest = System.currentTimeMillis() - (long) (FeaturesConfig.get().unfinishedHours * HOUR_MILLIS);

        return read(player).unfinished.stream()
            .filter(each -> each.difficulty().equals(difficulty) && each.since() > oldest)
            .findFirst()
            .orElse(null);
    }

    void rememberUnfinished(
        UUID player,
        String difficulty,
        String dungeon,
        Identifier boss,
        String mobs
    ) {
        Unfinished known = unfinished(
            player,
            difficulty
        );

        boolean same = known != null
            && known.dungeon().equals(dungeon)
            && known.boss().equals(boss)
            && known.mobs().equals(mobs);

        if (same) {
            return;
        }

        forgetUnfinished(
            player,
            difficulty
        );
        write(player).unfinished.add(new Unfinished(
            difficulty,
            dungeon,
            boss,
            mobs,
            System.currentTimeMillis()
        ));
    }

    void forgetUnfinished(
        UUID player,
        String difficulty
    ) {
        write(player).unfinished.removeIf(each -> each.difficulty().equals(difficulty));
    }

    private Record read(UUID player) {
        Record known = players.get(player);

        return known != null ? known : new Record(player);
    }

    private Record write(UUID player) {
        setDirty();

        return players.computeIfAbsent(
            player,
            Record::new
        );
    }

    record Unfinished(
        String difficulty,
        String dungeon,
        Identifier boss,
        String mobs,
        long since
    ) {

        private static final Codec<Unfinished> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("difficulty").forGetter(Unfinished::difficulty),
            Codec.STRING.fieldOf("dungeon").forGetter(Unfinished::dungeon),
            Identifier.CODEC.fieldOf("boss").forGetter(Unfinished::boss),
            Codec.STRING.fieldOf("mobs").forGetter(Unfinished::mobs),
            Codec.LONG.fieldOf("since").forGetter(Unfinished::since)
        ).apply(
            instance,
            Unfinished::new
        ));
    }

    record Clears(
        int count,
        int fastest
    ) {

        private static final Codec<Clears> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.fieldOf("count").forGetter(Clears::count),
            Codec.INT.fieldOf("fastest").forGetter(Clears::fastest)
        ).apply(
            instance,
            Clears::new
        ));

        private Clears add(Clears other) {
            return new Clears(
                count + other.count,
                Math.min(
                    fastest,
                    other.fastest
                )
            );
        }
    }

    private static final class Record {

        private static final Codec<Record> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.CODEC.fieldOf("player").forGetter(record -> record.player),
            Codec.unboundedMap(
                Identifier.CODEC,
                Codec.INT
            ).optionalFieldOf(
                "mobs",
                Map.of()
            ).forGetter(record -> record.mobs),
            Codec.unboundedMap(
                Identifier.CODEC,
                Codec.unboundedMap(
                    Codec.STRING,
                    Clears.CODEC
                )
            ).optionalFieldOf(
                "bosses",
                Map.of()
            ).forGetter(record -> record.bosses),
            Codec.BOOL.fieldOf("aerial_earned").forGetter(record -> record.aerialEarned),
            Codec.BOOL.fieldOf("aerial_visited").forGetter(record -> record.aerialVisited),
            Codec.BOOL.fieldOf("chained_god").forGetter(record -> record.chainedGod),
            Codec.BOOL.fieldOf("council_visitor").forGetter(record -> record.councilVisitor),
            Identifier.CODEC.optionalFieldOf("last_boss").forGetter(record -> record.lastBoss),
            Codec.LONG.fieldOf("wait_until").forGetter(record -> record.waitUntil),
            Unfinished.CODEC.listOf().fieldOf("unfinished").forGetter(record -> record.unfinished),
            Codec.INT.optionalFieldOf(
                "rank",
                0
            ).forGetter(record -> record.rank),
            Codec.INT.optionalFieldOf(
                "rank_marks",
                0
            ).forGetter(record -> record.rankMarks)
        ).apply(
            instance,
            Record::new
        ));

        private final UUID player;
        private final Map<Identifier, Integer> mobs = new HashMap<>();
        private final Map<Identifier, Map<String, Clears>> bosses = new HashMap<>();
        private final List<Unfinished> unfinished = new ArrayList<>();
        private boolean aerialEarned;
        private boolean aerialVisited;
        private boolean chainedGod;
        private boolean councilVisitor;
        private Optional<Identifier> lastBoss = Optional.empty();
        private long waitUntil;
        private int rank;
        private int rankMarks;

        private Record(UUID player) {
            this.player = player;
        }

        private Record(
            UUID player,
            Map<Identifier, Integer> mobs,
            Map<Identifier, Map<String, Clears>> bosses,
            boolean aerialEarned,
            boolean aerialVisited,
            boolean chainedGod,
            boolean councilVisitor,
            Optional<Identifier> lastBoss,
            long waitUntil,
            List<Unfinished> unfinished,
            int rank,
            int rankMarks
        ) {
            this.player = player;
            this.mobs.putAll(mobs);
            bosses.forEach((boss, clears) -> this.bosses.put(
                boss,
                new HashMap<>(clears)
            ));
            this.aerialEarned = aerialEarned;
            this.aerialVisited = aerialVisited;
            this.chainedGod = chainedGod;
            this.councilVisitor = councilVisitor;
            this.lastBoss = lastBoss;
            this.waitUntil = waitUntil;
            this.unfinished.addAll(unfinished);
            this.rank = rank;
            this.rankMarks = rankMarks;
        }
    }
}
