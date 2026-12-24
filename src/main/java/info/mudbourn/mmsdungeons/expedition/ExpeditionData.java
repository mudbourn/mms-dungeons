package info.mudbourn.mmsdungeons.expedition;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import info.mudbourn.mmsdungeons.MmsDungeons;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

final class ExpeditionData extends SavedData {

    private static final Codec<ExpeditionData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Plot.CODEC.listOf().fieldOf("plots").forGetter(data -> data.plots),
        Codec.INT.fieldOf("next_plot").forGetter(data -> data.nextPlot),
        Run.CODEC.listOf().fieldOf("runs").forGetter(data -> data.runs),
        ReturnPoint.CODEC.listOf().fieldOf("returns").forGetter(data -> data.returns)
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

    private final List<Plot> plots = new ArrayList<>();
    private final List<Run> runs = new ArrayList<>();
    private final List<ReturnPoint> returns = new ArrayList<>();
    private int nextPlot = 1;

    private ExpeditionData() {
    }

    private ExpeditionData(
        List<Plot> plots,
        int nextPlot,
        List<Run> runs,
        List<ReturnPoint> returns
    ) {
        this.plots.addAll(plots);
        this.nextPlot = nextPlot;
        this.runs.addAll(runs);
        this.returns.addAll(returns);
    }

    int plot(
        UUID guild,
        String dungeon
    ) {
        Plot known = findPlot(
            guild,
            dungeon
        );

        if (known != null) {
            return known.index();
        }

        Plot added = new Plot(
            guild,
            dungeon,
            nextPlot++
        );
        plots.add(added);
        setDirty();

        return added.index();
    }

    Plot findPlot(
        UUID guild,
        String dungeon
    ) {
        return plots.stream()
            .filter(plot -> plot.guild().equals(guild) && plot.dungeon().equals(dungeon))
            .findFirst()
            .orElse(null);
    }

    Plot plotAt(int index) {
        return plots.stream()
            .filter(plot -> plot.index() == index)
            .findFirst()
            .orElse(null);
    }

    List<Plot> plotsOf(UUID guild) {
        return plots.stream()
            .filter(plot -> plot.guild().equals(guild))
            .toList();
    }

    List<Run> runs() {
        return List.copyOf(runs);
    }

    Run run(UUID guild) {
        return runs.stream()
            .filter(run -> run.guild.equals(guild))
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

    ReturnPoint returnPoint(UUID player) {
        return returns.stream()
            .filter(point -> point.player().equals(player))
            .findFirst()
            .orElse(null);
    }

    void setReturnPoint(ReturnPoint point) {
        forgetReturnPoint(point.player());
        returns.add(point);
        setDirty();
    }

    void forgetReturnPoint(UUID player) {
        if (returns.removeIf(point -> point.player().equals(player))) {
            setDirty();
        }
    }

    record Plot(
        UUID guild,
        String dungeon,
        int index
    ) {

        private static final Codec<Plot> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.CODEC.fieldOf("guild").forGetter(Plot::guild),
            Codec.STRING.fieldOf("dungeon").forGetter(Plot::dungeon),
            Codec.INT.fieldOf("index").forGetter(Plot::index)
        ).apply(
            instance,
            Plot::new
        ));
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

    static final class Run {

        private static final Codec<Run> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.CODEC.fieldOf("guild").forGetter(run -> run.guild),
            Codec.STRING.fieldOf("dungeon").forGetter(run -> run.dungeon),
            Codec.STRING.fieldOf("difficulty").forGetter(run -> run.difficulty),
            UUIDUtil.CODEC.fieldOf("starter").forGetter(run -> run.starter),
            Codec.BOOL.fieldOf("finished").forGetter(run -> run.finished),
            UUIDUtil.CODEC.listOf().fieldOf("died").forGetter(run -> List.copyOf(run.died)),
            Codec.LONG.fieldOf("last_online").forGetter(run -> run.lastOnline)
        ).apply(
            instance,
            Run::new
        ));

        final UUID guild;
        final String dungeon;
        final String difficulty;
        final UUID starter;
        final Set<UUID> died = new HashSet<>();
        boolean finished;
        long lastOnline;

        Run(
            UUID guild,
            String dungeon,
            String difficulty,
            UUID starter,
            boolean finished,
            List<UUID> died,
            long lastOnline
        ) {
            this.guild = guild;
            this.dungeon = dungeon;
            this.difficulty = difficulty;
            this.starter = starter;
            this.finished = finished;
            this.died.addAll(died);
            this.lastOnline = lastOnline;
        }
    }
}
