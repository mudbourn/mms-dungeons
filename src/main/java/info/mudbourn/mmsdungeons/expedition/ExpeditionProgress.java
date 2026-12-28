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
        return read(player).beaten.getOrDefault(
            boss,
            0
        );
    }

    void recordBoss(
        UUID player,
        Identifier boss
    ) {
        write(player).beaten.merge(
            boss,
            1,
            Integer::sum
        );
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

    private static final class Record {

        private static final Codec<Record> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.CODEC.fieldOf("player").forGetter(record -> record.player),
            Codec.unboundedMap(
                Identifier.CODEC,
                Codec.INT
            ).fieldOf("beaten").forGetter(record -> record.beaten),
            Codec.BOOL.fieldOf("aerial_earned").forGetter(record -> record.aerialEarned),
            Codec.BOOL.fieldOf("aerial_visited").forGetter(record -> record.aerialVisited),
            Codec.BOOL.fieldOf("chained_god").forGetter(record -> record.chainedGod),
            Codec.BOOL.fieldOf("council_visitor").forGetter(record -> record.councilVisitor),
            Identifier.CODEC.optionalFieldOf("last_boss").forGetter(record -> record.lastBoss),
            Codec.LONG.fieldOf("wait_until").forGetter(record -> record.waitUntil),
            Unfinished.CODEC.listOf().fieldOf("unfinished").forGetter(record -> record.unfinished)
        ).apply(
            instance,
            Record::new
        ));

        private final UUID player;
        private final Map<Identifier, Integer> beaten = new HashMap<>();
        private final List<Unfinished> unfinished = new ArrayList<>();
        private boolean aerialEarned;
        private boolean aerialVisited;
        private boolean chainedGod;
        private boolean councilVisitor;
        private Optional<Identifier> lastBoss = Optional.empty();
        private long waitUntil;

        private Record(UUID player) {
            this.player = player;
        }

        private Record(
            UUID player,
            Map<Identifier, Integer> beaten,
            boolean aerialEarned,
            boolean aerialVisited,
            boolean chainedGod,
            boolean councilVisitor,
            Optional<Identifier> lastBoss,
            long waitUntil,
            List<Unfinished> unfinished
        ) {
            this.player = player;
            this.beaten.putAll(beaten);
            this.aerialEarned = aerialEarned;
            this.aerialVisited = aerialVisited;
            this.chainedGod = chainedGod;
            this.councilVisitor = councilVisitor;
            this.lastBoss = lastBoss;
            this.waitUntil = waitUntil;
            this.unfinished.addAll(unfinished);
        }
    }
}
