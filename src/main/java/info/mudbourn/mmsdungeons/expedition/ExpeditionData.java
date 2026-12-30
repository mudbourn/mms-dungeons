package info.mudbourn.mmsdungeons.expedition;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import info.mudbourn.mmsdungeons.MmsDungeons;
import info.mudbourn.mmsdungeons.ghost.Haunting;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

final class ExpeditionData extends SavedData {

    private static final int MAX_PLOTS = 500;

    private static final Codec<ExpeditionData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Codec.INT.fieldOf("next_plot").forGetter(data -> data.nextPlot),
        Run.CODEC.listOf().fieldOf("runs").forGetter(data -> data.runs),
        ReturnPoint.CODEC.listOf().fieldOf("returns").forGetter(data -> data.returns),
        ReturnPoint.CODEC.listOf().fieldOf("aerial_returns").forGetter(data -> data.aerialReturns),
        Arrival.CODEC.listOf().fieldOf("aerial_arrivals").forGetter(data -> data.arrivals),
        Deletion.CODEC.listOf().fieldOf("deletions").forGetter(data -> data.deletions),
        UUIDUtil.CODEC.listOf().fieldOf("waking").forGetter(data -> List.copyOf(data.waking))
    ).apply(
        instance,
        ExpeditionData::new
    ));

    static final SavedDataType<ExpeditionData> TYPE = new SavedDataType<>(
        MmsDungeons.id("expeditions"),
        ExpeditionData::new,
        CODEC,
        DataFixTypes.LEVEL
    );

    private final List<Run> runs = new ArrayList<>();
    private final List<ReturnPoint> returns = new ArrayList<>();
    private final List<ReturnPoint> aerialReturns = new ArrayList<>();
    private final List<Arrival> arrivals = new ArrayList<>();
    private final List<Deletion> deletions = new ArrayList<>();
    private final Set<UUID> waking = new HashSet<>();
    private int nextPlot = 1;

    private ExpeditionData() {
    }

    private ExpeditionData(
        int nextPlot,
        List<Run> runs,
        List<ReturnPoint> returns,
        List<ReturnPoint> aerialReturns,
        List<Arrival> arrivals,
        List<Deletion> deletions,
        List<UUID> waking
    ) {
        this.nextPlot = nextPlot;
        this.runs.addAll(runs);
        this.returns.addAll(returns);
        this.aerialReturns.addAll(aerialReturns);
        this.arrivals.addAll(arrivals);
        this.deletions.addAll(deletions);
        this.waking.addAll(waking);
    }

    int reservePlot() {
        for (int tries = 0; tries < MAX_PLOTS; tries++) {
            int plot = nextPlot;
            nextPlot = nextPlot % MAX_PLOTS + 1;
            setDirty();

            if (runAt(plot) == null && deletions.stream().noneMatch(deletion -> deletion.plot == plot)) {
                return plot;
            }
        }

        return 0;
    }

    List<Run> runs() {
        return List.copyOf(runs);
    }

    Run run(UUID id) {
        return runs.stream()
            .filter(run -> run.id.equals(id))
            .findFirst()
            .orElse(null);
    }

    Run runAt(int plot) {
        return runs.stream()
            .filter(run -> run.plot == plot)
            .findFirst()
            .orElse(null);
    }

    Run runOf(UUID player) {
        return runs.stream()
            .filter(run -> run.inside.contains(player))
            .findFirst()
            .orElse(null);
    }

    void add(Run run) {
        runs.add(run);
        setDirty();
    }

    void remove(Run run) {
        runs.remove(run);
        setDirty();
    }

    Set<UUID> waking() {
        return Set.copyOf(waking);
    }

    boolean isWaking(UUID player) {
        return waking.contains(player);
    }

    void wake(UUID player) {
        if (waking.add(player)) {
            setDirty();
        }
    }

    void woken(UUID player) {
        if (waking.remove(player)) {
            setDirty();
        }
    }

    List<Deletion> deletions() {
        return List.copyOf(deletions);
    }

    void delete(
        int plot,
        List<Long> chunks
    ) {
        deletions.add(new Deletion(
            plot,
            chunks
        ));
        setDirty();
    }

    void deleted(
        Deletion deletion,
        List<Long> chunks
    ) {
        deletion.chunks.removeAll(new HashSet<>(chunks));

        if (deletion.chunks.isEmpty()) {
            deletions.remove(deletion);
        }

        setDirty();
    }

    ReturnPoint returnPoint(UUID player) {
        return find(
            returns,
            player
        );
    }

    void setReturnPoint(ReturnPoint point) {
        put(
            returns,
            point
        );
    }

    void forgetReturnPoint(UUID player) {
        forget(
            returns,
            player
        );
    }

    ReturnPoint aerialReturn(UUID player) {
        return find(
            aerialReturns,
            player
        );
    }

    List<ReturnPoint> aerialReturns() {
        return List.copyOf(aerialReturns);
    }

    void setAerialReturn(ReturnPoint point) {
        put(
            aerialReturns,
            point
        );
    }

    void forgetAerialReturn(UUID player) {
        forget(
            aerialReturns,
            player
        );
    }

    BlockPos arrival(GlobalPos portal) {
        return arrivals.stream()
            .filter(arrival -> arrival.portal().equals(portal))
            .map(Arrival::position)
            .findFirst()
            .orElse(null);
    }

    void setArrival(
        GlobalPos portal,
        BlockPos position
    ) {
        arrivals.removeIf(arrival -> arrival.portal().equals(portal));
        arrivals.add(new Arrival(
            portal,
            position
        ));
        setDirty();
    }

    void forgetPositionsIn(ResourceKey<Level> aerialHell) {
        arrivals.clear();
        returns.removeIf(point -> point.position().dimension().equals(aerialHell));
        setDirty();
    }

    private static ReturnPoint find(
        List<ReturnPoint> points,
        UUID player
    ) {
        return points.stream()
            .filter(point -> point.player().equals(player))
            .findFirst()
            .orElse(null);
    }

    private void put(
        List<ReturnPoint> points,
        ReturnPoint point
    ) {
        forget(
            points,
            point.player()
        );
        points.add(point);
        setDirty();
    }

    private void forget(
        List<ReturnPoint> points,
        UUID player
    ) {
        if (points.removeIf(point -> point.player().equals(player))) {
            setDirty();
        }
    }

    record ReturnPoint(
        UUID player,
        GlobalPos position,
        float yaw
    ) {

        private static final Codec<ReturnPoint> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.CODEC.fieldOf("player").forGetter(ReturnPoint::player),
            GlobalPos.CODEC.fieldOf("position").forGetter(ReturnPoint::position),
            Codec.FLOAT.fieldOf("yaw").forGetter(ReturnPoint::yaw)
        ).apply(
            instance,
            ReturnPoint::new
        ));
    }

    record Arrival(
        GlobalPos portal,
        BlockPos position
    ) {

        private static final Codec<Arrival> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            GlobalPos.CODEC.fieldOf("portal").forGetter(Arrival::portal),
            BlockPos.CODEC.fieldOf("position").forGetter(Arrival::position)
        ).apply(
            instance,
            Arrival::new
        ));
    }

    static final class Deletion {

        private static final Codec<Deletion> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.fieldOf("plot").forGetter(deletion -> deletion.plot),
            Codec.LONG.listOf().fieldOf("chunks").forGetter(deletion -> deletion.chunks)
        ).apply(
            instance,
            Deletion::new
        ));

        final int plot;
        final List<Long> chunks;

        private Deletion(
            int plot,
            List<Long> chunks
        ) {
            this.plot = plot;
            this.chunks = new ArrayList<>(chunks);
        }
    }

    record Opponents(
        Identifier boss,
        String mobs
    ) {

        private static final Codec<Opponents> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Identifier.CODEC.fieldOf("boss").forGetter(Opponents::boss),
            Codec.STRING.fieldOf("mobs").forGetter(Opponents::mobs)
        ).apply(
            instance,
            Opponents::new
        ));
    }

    private record Status(
        boolean ready,
        boolean finished,
        long lastOnline
    ) {

        private static final Codec<Status> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.BOOL.fieldOf("ready").forGetter(Status::ready),
            Codec.BOOL.fieldOf("finished").forGetter(Status::finished),
            Codec.LONG.fieldOf("last_online").forGetter(Status::lastOnline)
        ).apply(
            instance,
            Status::new
        ));
    }

    private record Layout(
        List<BoundingBox> rooms,
        List<BoundingBox> bossRooms
    ) {

        private static final MapCodec<Layout> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            BoundingBox.CODEC.listOf().optionalFieldOf(
                "rooms",
                List.of()
            ).forGetter(Layout::rooms),
            BoundingBox.CODEC.listOf().optionalFieldOf(
                "boss_rooms",
                List.of()
            ).forGetter(Layout::bossRooms)
        ).apply(
            instance,
            Layout::new
        ));
    }

    static final class Run {

        private static final Codec<Run> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.CODEC.fieldOf("id").forGetter(run -> run.id),
            Codec.INT.fieldOf("plot").forGetter(run -> run.plot),
            GlobalPos.CODEC.fieldOf("portal").forGetter(run -> run.portal),
            UUIDUtil.CODEC.fieldOf("guild").forGetter(run -> run.guild),
            Codec.STRING.fieldOf("dungeon").forGetter(run -> run.dungeon),
            Codec.STRING.fieldOf("difficulty").forGetter(run -> run.difficulty),
            Opponents.CODEC.fieldOf("opponents").forGetter(run -> new Opponents(
                run.boss,
                run.mobs
            )),
            UUIDUtil.CODEC.fieldOf("starter").forGetter(run -> run.starter),
            UUIDUtil.CODEC.listOf().fieldOf("entered").forGetter(run -> List.copyOf(run.entered)),
            UUIDUtil.CODEC.listOf().fieldOf("inside").forGetter(run -> List.copyOf(run.inside)),
            UUIDUtil.CODEC.listOf().fieldOf("died").forGetter(run -> List.copyOf(run.died)),
            Status.CODEC.fieldOf("status").forGetter(run -> new Status(
                run.ready,
                run.finished,
                run.lastOnline
            )),
            Codec.LONG.listOf().fieldOf("chunks").forGetter(run -> run.chunks),
            Layout.CODEC.forGetter(run -> new Layout(
                run.rooms,
                run.bossRooms
            )),
            Haunting.CODEC.fieldOf("haunting").forGetter(run -> run.haunting),
            RunTally.CODEC.fieldOf("tally").forGetter(run -> run.tally)
        ).apply(
            instance,
            Run::new
        ));

        final UUID id;
        final int plot;
        final GlobalPos portal;
        final UUID guild;
        final String dungeon;
        final String difficulty;
        final Identifier boss;
        final String mobs;
        final UUID starter;
        final Set<UUID> entered = new HashSet<>();
        final Set<UUID> inside = new HashSet<>();
        final Set<UUID> died = new HashSet<>();
        final List<Long> chunks = new ArrayList<>();
        final List<BoundingBox> rooms = new ArrayList<>();
        final List<BoundingBox> bossRooms = new ArrayList<>();
        boolean ready;
        boolean finished;
        long lastOnline;
        Haunting haunting = new Haunting();
        RunTally tally = new RunTally();

        Run(
            UUID id,
            int plot,
            GlobalPos portal,
            UUID guild,
            String dungeon,
            String difficulty,
            Opponents opponents,
            UUID starter
        ) {
            this.id = id;
            this.plot = plot;
            this.portal = portal;
            this.guild = guild;
            this.dungeon = dungeon;
            this.difficulty = difficulty;
            this.boss = opponents.boss();
            this.mobs = opponents.mobs();
            this.starter = starter;
        }

        private Run(
            UUID id,
            int plot,
            GlobalPos portal,
            UUID guild,
            String dungeon,
            String difficulty,
            Opponents opponents,
            UUID starter,
            List<UUID> entered,
            List<UUID> inside,
            List<UUID> died,
            Status status,
            List<Long> chunks,
            Layout layout,
            Haunting haunting,
            RunTally tally
        ) {
            this(
                id,
                plot,
                portal,
                guild,
                dungeon,
                difficulty,
                opponents,
                starter
            );
            this.entered.addAll(entered);
            this.inside.addAll(inside);
            this.died.addAll(died);
            this.ready = status.ready();
            this.finished = status.finished();
            this.chunks.addAll(chunks);
            this.rooms.addAll(layout.rooms());
            this.bossRooms.addAll(layout.bossRooms());
            this.lastOnline = status.lastOnline();
            this.haunting = haunting;
            this.tally = tally;
        }
    }
}
