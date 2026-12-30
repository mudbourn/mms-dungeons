package info.mudbourn.mmsdungeons.expedition;

import fr.factionbedrock.aerialhell.Registry.Worldgen.AerialHellDimensions;
import info.mudbourn.mmsdungeons.corpse.Drifting;
import info.mudbourn.mmsdungeons.ghost.Haunting;
import info.mudbourn.mmsdungeons.guild.Guild;
import info.mudbourn.mmsdungeons.guild.Guilds;
import info.mudbourn.mmsdungeons.guild.Milestones;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.dungeonz.access.ServerPlayerAccess;
import net.dungeonz.block.entity.DungeonPortalEntity;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;

public final class Expeditions {

    private static final int TICK_INTERVAL = 20;
    private static final long EMPTY_LIMIT_TICKS = 12000;
    private static final long MISSING_PORTAL_LIMIT_TICKS = 200;
    private static final long GHOST_IDLE_TICKS = 6000;
    private static final long OFFLINE_LIMIT_TICKS = 12000;

    private static final Set<UUID> CAVERN_BOUND = new HashSet<>();
    private static final Map<UUID, Long> PORTAL_MISSING_SINCE = new HashMap<>();

    private static ExpeditionData data;

    private Expeditions() {
    }

    public static void register() {
        ServerLifecycleEvents.SERVER_STARTED.register(Expeditions::started);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            data = null;
            CAVERN_BOUND.clear();
            PORTAL_MISSING_SINCE.clear();
            Homecoming.clear();
            ExpeditionEntry.clear();
            AerialHellEntry.clear();
            PlotDeletion.clear();
            ChunkLoads.clear();
            RunBuild.clear();
            RunBounds.clear();
            BossLeash.clear();
            RunLoading.clear();
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> RunBuild.finishOpened());
        ServerTickEvents.START_SERVER_TICK.register(server -> RunBuild.tickStarted());
        ServerTickEvents.END_SERVER_TICK.register(Expeditions::tick);
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity instanceof ServerPlayer player) {
                recordDeath(player);
            }
        });
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> ExpeditionCommands.register(dispatcher));
        ExpeditionMenu.register();
        RunLoading.register();
        ExtremeChest.register();
        ChestJunk.register();
        RaisedBooks.register();
        RunScoring.register();
        BossLeash.register();

        Bestiary.register();
        Leaderboard.register();
    }

    private static void started(MinecraftServer server) {
        data = server.overworld().getDataStorage().computeIfAbsent(ExpeditionData.TYPE);

        for (ExpeditionData.Run run : data.runs()) {
            if (!run.ready) {
                close(
                    server,
                    run,
                    false
                );
            }
        }
    }

    static ExpeditionData data() {
        return data;
    }

    public static void forgetAerialPositions() {
        data.forgetPositionsIn(AerialHellDimensions.AERIAL_HELL_DIMENSION);
    }

    static void save(MinecraftServer server) {
        server.overworld().getDataStorage().scheduleSave();
    }

    public static boolean plotClosed(ServerPlayer player) {
        ServerPlayerAccess access = (ServerPlayerAccess) player;

        return data != null
            && player.level() == ExpeditionPlots.level(player.level().getServer())
            && access.getOldServerWorld() != null
            && data.runAt(ExpeditionPlots.indexAt(access.getDungeonPortalBlockPos())) == null;
    }

    public record Site(
        UUID run,
        String difficulty,
        BlockPos portal
    ) {
    }

    public static Site siteAt(
        ServerLevel level,
        BlockPos pos
    ) {
        ExpeditionData.Run run = data == null || level != ExpeditionPlots.level(level.getServer())
            ? null
            : data.runAt(ExpeditionPlots.indexCovering(pos));

        return run == null ? null : new Site(
            run.id,
            run.difficulty,
            run.portal.pos()
        );
    }

    public record Haunt(
        UUID run,
        Set<UUID> members,
        Haunting haunting,
        Identifier boss,
        AABB bounds,
        boolean finished
    ) {
    }

    public static List<Haunt> haunts() {
        return data == null ? List.of() : data.runs()
            .stream()
            .filter(run -> run.ready)
            .map(Expeditions::haunt)
            .toList();
    }

    public static Haunt hauntOf(UUID player) {
        ExpeditionData.Run run = data == null ? null : data.runOf(player);

        return run == null || !run.ready ? null : haunt(run);
    }

    private static Haunt haunt(ExpeditionData.Run run) {
        return new Haunt(
            run.id,
            Collections.unmodifiableSet(run.inside),
            run.haunting,
            run.boss,
            ExpeditionPlots.bounds(run.plot),
            run.finished
        );
    }

    public static void hauntChanged() {
        if (data != null) {
            data.setDirty();
        }
    }

    public static ServerLevel dungeonLevel(MinecraftServer server) {
        return ExpeditionPlots.level(server);
    }

    public static boolean isGhost(ServerPlayer player) {
        if (data == null) {
            return false;
        }

        ExpeditionData.Run run = data.runOf(player.getUUID());

        if (run != null && run.haunting.isGhost(player.getUUID())) {
            return true;
        }

        return data.isWaking(player.getUUID()) && player.level() == ExpeditionPlots.level(player.level().getServer());
    }

    public static void ghostOrEnd(ServerPlayer player) {
        UUID id = player.getUUID();
        ExpeditionData.Run run = data == null ? null : data.runOf(id);

        if (run == null
            || !run.ready
            || run.finished
            || player.isCreative()
            || player.isSpectator()
            || !run.died.contains(id)
            || run.haunting.isGhost(id)) {
            return;
        }

        MinecraftServer server = player.level().getServer();
        DungeonPortalEntity entity = entityOf(
            server,
            run
        );
        boolean survivors = run.inside.stream().anyMatch(other -> !other.equals(id)
            && !run.haunting.isGhost(other)
            && (entity == null || entity.getDungeonPlayerUuids().contains(other)));

        if (!survivors) {
            close(
                server,
                run,
                true
            );

            return;
        }

        run.haunting.add(
            id,
            player.position(),
            player.getYRot(),
            player.getXRot(),
            server.overworld().getGameTime()
        );

        if (entity != null) {
            entity.leaveDungeon(id);
            entity.setChanged();
        }

        data.setDirty();
    }

    private static boolean hasLiving(ExpeditionData.Run run) {
        return run.inside.stream().anyMatch(id -> !run.haunting.isGhost(id));
    }

    public static boolean isRunning(UUID run) {
        return data == null || data.run(run) != null;
    }

    public static BlockPos aerialReturn(ServerPlayer player) {
        ExpeditionData.ReturnPoint point = data == null ? null : data.aerialReturn(player.getUUID());

        return point == null ? null : point.position().pos();
    }

    public static boolean boundForCaverns(ServerPlayer player) {
        return CAVERN_BOUND.contains(player.getUUID());
    }

    public static void clearCaverns(ServerPlayer player) {
        CAVERN_BOUND.remove(player.getUUID());
    }

    static void bindForCaverns(ServerPlayer player) {
        CAVERN_BOUND.add(player.getUUID());
        player.setPortalCooldown(0);
    }

    static MutableComponent text(
        String key,
        Object... values
    ) {
        return Component.translatable(
            "gui.mms_dungeons.expedition." + key,
            values
        );
    }

    static Component dungeonName(String dungeon) {
        return Component.translatable("dungeon." + dungeon);
    }

    static Component difficultyName(String difficulty) {
        return Difficulties.name(difficulty);
    }

    static DungeonPortalEntity entityOf(
        MinecraftServer server,
        ExpeditionData.Run run
    ) {
        ServerLevel level = ExpeditionPlots.level(server);

        return level == null ? null : ExpeditionPlots.entity(
            level,
            run.plot
        );
    }

    public static void sendHome(ServerPlayer player) {
        if (data == null || !Homecoming.claim(player)) {
            return;
        }

        leaveRun(player);

        Homecoming.send(
            player,
            data.returnPoint(player.getUUID()),
            data::forgetReturnPoint
        );
    }

    private static void leaveRun(ServerPlayer player) {
        ExpeditionData.Run run = data.runOf(player.getUUID());

        if (run == null || !run.ready) {
            return;
        }

        MinecraftServer server = player.level().getServer();
        DungeonPortalEntity entity = entityOf(
            server,
            run
        );

        if (entity != null && entity.getDungeonPlayerUuids().contains(player.getUUID())) {
            entity.leaveDungeon(player.getUUID());
            entity.setChanged();
        }

        timeEnded(
            server,
            run,
            player.getUUID()
        );

        if (!hasLiving(run)) {
            close(
                server,
                run,
                true
            );
        }
    }

    private static void timeEnded(
        MinecraftServer server,
        ExpeditionData.Run run,
        UUID player
    ) {
        if (run.haunting.isGhost(player)) {
            data.wake(player);
        }

        run.haunting.forget(player);

        if (run.inside.remove(player)) {
            ServerPlayer leaving = server.getPlayerList().getPlayer(player);

            if (leaving != null) {
                RunScoring.carry(
                    run,
                    leaving
                );
            }

            if (!run.finished) {
                ExpeditionProgress.get(server).startWait(player);
            }

            data.setDirty();
        }
    }

    private static boolean listed(ServerPlayer player) {
        ExpeditionData.Run run = data.runOf(player.getUUID());
        DungeonPortalEntity entity = run == null || !run.ready ? null : entityOf(
            player.level().getServer(),
            run
        );

        return entity != null && entity.getDungeonPlayerUuids().contains(player.getUUID());
    }

    static boolean leave(ServerPlayer player) {
        ExpeditionData.Run preparing = data.runOf(player.getUUID());

        if (preparing != null && !preparing.ready) {
            leavePreparing(
                player,
                preparing
            );

            return true;
        }

        if (preparing != null && preparing.haunting.isGhost(player.getUUID())) {
            long idle = player.level().getServer().overworld().getGameTime() - preparing.haunting.lastMoved();

            if (idle < GHOST_IDLE_TICKS) {
                player.sendSystemMessage(text("command.ghost"));

                return true;
            }
        }

        boolean inside = ExpeditionPlots.level(player.level().getServer()) == player.level();
        boolean member = listed(player);

        if (inside) {
            sendHome(player);
        } else if (member) {
            leaveRun(player);
        }

        return inside || member;
    }

    private static void leavePreparing(
        ServerPlayer player,
        ExpeditionData.Run run
    ) {
        run.inside.remove(player.getUUID());

        data.setDirty();

        player.sendSystemMessage(text("command.left_preparing"));

        if (run.inside.isEmpty()) {
            close(
                player.level().getServer(),
                run,
                false
            );
        }
    }

    static void close(
        MinecraftServer server,
        ExpeditionData.Run run,
        boolean penalize
    ) {
        ServerLevel level = ExpeditionPlots.level(server);

        if (data.run(run.id) != run || level == null) {
            return;
        }

        Drifting.driftRun(
            server,
            run.id
        );

        DungeonPortalEntity entity = entityOf(
            server,
            run
        );
        Set<UUID> remaining = new LinkedHashSet<>();

        if (run.ready) {
            remaining.addAll(run.inside);

            if (entity != null) {
                remaining.addAll(entity.getDungeonPlayerUuids());
                entity.getDungeonPlayerUuids().clear();
                entity.getDeadDungeonPlayerUUIDs().clear();
                entity.setChanged();
            }
        }

        if (penalize && run.ready && !run.finished) {
            run.inside.forEach(ExpeditionProgress.get(server)::startWait);
        }

        if (run.ready) {
            for (UUID id : run.inside) {
                ServerPlayer player = server.getPlayerList().getPlayer(id);
                boolean dead = !run.finished && player != null && !player.isAlive();

                if (dead || run.haunting.isGhost(id)) {
                    data.wake(id);
                }
            }
        }

        if (run.ready && run.finished) {
            RunScoring.settle(
                server,
                run
            );
        }

        data.remove(run);
        PORTAL_MISSING_SINCE.remove(run.id);

        for (UUID id : remaining) {
            ServerPlayer player = server.getPlayerList().getPlayer(id);

            if (player != null && player.isAlive() && (player.level() == level || player.isChangingDimension())) {
                sendHome(player);
            }
        }

        ExpeditionPlots.release(
            level,
            run.plot
        );

        data.delete(
            run.plot,
            PlotDeletion.covered(
                level,
                run.plot,
                run.chunks
            )
        );

        save(server);
    }

    static boolean end(
        MinecraftServer server,
        ServerPlayer player
    ) {
        ExpeditionData.Run run = data.runOf(player.getUUID());

        if (run == null) {
            return false;
        }

        if (!run.ready) {
            ExpeditionEntry.fail(
                server,
                run,
                text("problem.ended")
            );

            return true;
        }

        close(
            server,
            run,
            false
        );

        return true;
    }

    public static void finish(
        ServerLevel level,
        BlockPos pos
    ) {
        if (data == null || level != ExpeditionPlots.level(level.getServer())) {
            return;
        }

        ExpeditionData.Run run = data.runAt(ExpeditionPlots.indexAt(pos));
        DungeonPortalEntity entity = run == null || !run.ready ? null : ExpeditionPlots.entity(
            level,
            run.plot
        );

        if (entity == null) {
            return;
        }

        entity.setCooldownTime(0);

        entity.setChanged();

        if (run.finished) {
            return;
        }

        run.finished = true;

        data.setDirty();

        MinecraftServer server = level.getServer();
        Set<UUID> members = new LinkedHashSet<>(entity.getDungeonPlayerUuids());
        Set<UUID> ghosts = run.haunting.ghosts();

        members.addAll(ghosts);

        ExpeditionProgress progress = ExpeditionProgress.get(server);

        progress.forgetUnfinished(
            run.starter,
            run.difficulty
        );

        for (UUID id : members) {
            progress.recordBoss(
                id,
                run.boss,
                run.difficulty,
                (int) (run.lastOnline - run.tally.started)
            );

            if (Difficulties.atLeast(
                run.difficulty,
                Difficulties.HARD
            )) {
                progress.earnAerial(id);
            }
        }

        Milestones.cleared(
            server,
            members,
            run.dungeon,
            run.difficulty,
            run.boss,
            run.entered.size() == 1
        );

        Milestones.ghostHelped(
            server,
            run.haunting.helpers()
        );

        Guild guild = Guilds.data().byId(run.guild);

        RunScoring.bossDefeated(
            run,
            level,
            entity,
            guild,
            members
        );

        announce(
            server,
            run,
            guild,
            members
        );

        ExpeditionEvents.FINISHED.invoker().finished(
            guild,
            run.dungeon,
            run.difficulty,
            members
        );

        for (UUID id : ghosts) {
            data.wake(id);
            run.haunting.forget(id);
        }

        wakeGhosts(server);
    }

    private static void wakeGhosts(MinecraftServer server) {
        for (UUID id : data.waking()) {
            ServerPlayer player = server.getPlayerList().getPlayer(id);

            if (player == null || !player.isAlive() || player.isChangingDimension()) {
                continue;
            }

            ExpeditionData.Run run = data.runOf(id);

            if (data.returnPoint(id) == null || run != null && !run.finished) {
                data.woken(id);
            } else {
                sendHome(player);
            }
        }
    }

    private static void announce(
        MinecraftServer server,
        ExpeditionData.Run run,
        Guild guild,
        Set<UUID> members
    ) {
        Set<UUID> listeners = new LinkedHashSet<>(members);

        listeners.addAll(run.died);

        listeners.addAll(Guilds.partyMembers(run.starter));

        if (guild != null) {
            server.getPlayerList()
                .getPlayers()
                .stream()
                .map(ServerPlayer::getUUID)
                .filter(guild::has)
                .forEach(listeners::add);
        }

        Component message = guild != null ? text(
            "finished",
            guild.name,
            dungeonName(run.dungeon),
            difficultyName(run.difficulty)
        ) : text(
            "finished_without_guild",
            dungeonName(run.dungeon),
            difficultyName(run.difficulty)
        );

        for (UUID id : listeners) {
            ServerPlayer player = server.getPlayerList().getPlayer(id);

            if (player != null) {
                player.sendSystemMessage(message);
            }
        }
    }

    private static void recordDeath(ServerPlayer player) {
        if (data == null) {
            return;
        }

        data.forgetAerialReturn(player.getUUID());

        ExpeditionData.Run run = data.runOf(player.getUUID());

        if (run != null && listed(player)) {
            run.died.add(player.getUUID());
            run.tally.died(player.getUUID());

            data.setDirty();
        }
    }

    private static void tick(MinecraftServer server) {
        ChunkLoads.tick();

        RunBuild.tick();

        RunLoading.tick(server);

        CAVERN_BOUND.removeIf(id -> {
            ServerPlayer player = server.getPlayerList().getPlayer(id);

            return player == null || !ExpeditionMenu.touchingPortal(player);
        });

        ServerLevel level = ExpeditionPlots.level(server);

        if (data == null || level == null) {
            return;
        }

        RunBounds.tick(level);

        BossLeash.tick();

        RunScoring.tick(
            server,
            level
        );

        if (server.getTickCount() % TICK_INTERVAL != 0) {
            return;
        }

        tickRuns(
            server,
            level
        );

        wakeGhosts(server);

        sendStraysHome(
            server,
            level
        );

        AerialHellEntry.tick(server);

        PlotDeletion.tick(
            level,
            data
        );
    }

    private static void dropDeparted(
        MinecraftServer server,
        ServerLevel level
    ) {
        for (ServerPlayer player : List.copyOf(server.getPlayerList().getPlayers())) {
            if (player.isAlive() && !player.isChangingDimension() && player.level() != level) {
                leaveRun(player);
            }
        }
    }

    private static void tickRuns(
        MinecraftServer server,
        ServerLevel level
    ) {
        dropDeparted(
            server,
            level
        );

        long now = server.overworld().getGameTime();

        for (ExpeditionData.Run run : data.runs()) {
            if (!run.ready) {
                continue;
            }

            DungeonPortalEntity entity = entityOf(
                server,
                run
            );

            if (entity == null) {
                tickWithoutPortal(
                    server,
                    level,
                    run,
                    now
                );

                continue;
            }

            PORTAL_MISSING_SINCE.remove(run.id);

            if (run.died.addAll(entity.getDeadDungeonPlayerUUIDs())) {
                data.setDirty();
            }

            dropOffline(
                server,
                run,
                entity,
                now
            );

            for (UUID id : List.copyOf(run.inside)) {
                if (!run.haunting.isGhost(id) && !entity.getDungeonPlayerUuids().contains(id)) {
                    timeEnded(
                        server,
                        run,
                        id
                    );
                }
            }

            if (entity.getDungeonPlayerCount() == 0) {
                close(
                    server,
                    run,
                    true
                );
            } else if (entity.getDungeonPlayerUuids().stream().anyMatch(id -> server.getPlayerList().getPlayer(id) != null)) {
                run.lastOnline = now;

                data.setDirty();
            } else if (now - run.lastOnline >= EMPTY_LIMIT_TICKS) {
                close(
                    server,
                    run,
                    true
                );
            }
        }
    }

    private static void dropOffline(
        MinecraftServer server,
        ExpeditionData.Run run,
        DungeonPortalEntity entity,
        long now
    ) {
        for (UUID id : List.copyOf(run.inside)) {
            if (run.haunting.isGhost(id)) {
                continue;
            }

            if (server.getPlayerList().getPlayer(id) != null) {
                run.haunting.seen(
                    id,
                    now
                );

                data.setDirty();
            } else if (now - run.haunting.lastSeen(
                id,
                now
            ) >= OFFLINE_LIMIT_TICKS) {
                entity.leaveDungeon(id);
                entity.setChanged();

                timeEnded(
                    server,
                    run,
                    id
                );
            }
        }
    }

    private static void tickWithoutPortal(
        MinecraftServer server,
        ServerLevel level,
        ExpeditionData.Run run,
        long now
    ) {
        if (ExpeditionPlots.loaded(
            level,
            run.plot
        )) {
            if (now - PORTAL_MISSING_SINCE.computeIfAbsent(
                run.id,
                id -> now
            ) >= MISSING_PORTAL_LIMIT_TICKS) {
                close(
                    server,
                    run,
                    false
                );
            }

            return;
        }

        PORTAL_MISSING_SINCE.remove(run.id);

        if (run.inside.stream().anyMatch(id -> server.getPlayerList().getPlayer(id) != null)) {
            run.lastOnline = now;

            data.setDirty();
        } else if (now - run.lastOnline >= EMPTY_LIMIT_TICKS) {
            close(
                server,
                run,
                true
            );
        }
    }

    private static void sendStraysHome(
        MinecraftServer server,
        ServerLevel level
    ) {
        for (ServerPlayer player : List.copyOf(level.players())) {
            if (player.isAlive()
                && !player.isCreative()
                && !player.isSpectator()
                && data.returnPoint(player.getUUID()) != null
                && !listed(player)
                && !isGhost(player)
                && !inUnloadedRun(player)) {
                sendHome(player);
            }
        }
    }

    private static boolean inUnloadedRun(ServerPlayer player) {
        ExpeditionData.Run run = data.runAt(ExpeditionPlots.indexAt(((ServerPlayerAccess) player).getDungeonPortalBlockPos()));

        return run != null && entityOf(
            player.level().getServer(),
            run
        ) == null;
    }
}
