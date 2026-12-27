package info.mudbourn.mmsdungeons.expedition;

import info.mudbourn.mmsdungeons.config.FeaturesConfig;
import info.mudbourn.mmsdungeons.dungeon.DungeonPortals;
import info.mudbourn.mmsdungeons.dungeon.GateCheck;
import info.mudbourn.mmsdungeons.guild.Guild;
import info.mudbourn.mmsdungeons.guild.GuildPortals;
import info.mudbourn.mmsdungeons.guild.Guilds;
import info.mudbourn.mmsdungeons.guild.Milestones;
import info.mudbourn.mmsdungeons.party.Parties;
import info.mudbourn.mmsdungeons.party.PartyData;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import net.dungeonz.access.ServerPlayerAccess;
import net.dungeonz.block.entity.DungeonPortalEntity;
import net.dungeonz.dungeon.Dungeon;
import net.dungeonz.dungeon.DungeonPlacementHandler;
import net.dungeonz.network.DungeonServerPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;

final class ExpeditionEntry {

    private static final double PORTAL_REACH = 16.0;

    private static final Set<UUID> JOINING = new HashSet<>();

    private ExpeditionEntry() {
    }

    static void clear() {
        JOINING.clear();
    }

    static boolean nearPortal(
        ServerPlayer player,
        GlobalPos portal
    ) {
        return player.level().dimension() == portal.dimension()
            && player.position().distanceToSqr(Vec3.atCenterOf(portal.pos())) <= PORTAL_REACH * PORTAL_REACH;
    }

    static Component memberProblem(
        ServerPlayer member,
        GlobalPos portal
    ) {
        return memberProblem(
            member,
            portal,
            member
        );
    }

    static Component memberProblem(
        ServerPlayer member,
        GlobalPos portal,
        ServerPlayer viewer
    ) {
        if (member == null) {
            return Expeditions.text("problem.offline");
        }

        if (!member.isAlive()) {
            return Expeditions.text("problem.dead");
        }

        if (!nearPortal(
            member,
            portal
        )) {
            return Expeditions.text("problem.too_far");
        }

        Component refusal = GuildPortals.refusal(
            member,
            portal,
            viewer
        );

        if (refusal != null) {
            return refusal;
        }

        return GateCheck.passes(member) ? null : GateCheck.shortfall(false);
    }

    static Component takeProblem(
        ServerPlayer member,
        GlobalPos portal,
        ServerPlayer viewer
    ) {
        Component problem = memberProblem(
            member,
            portal,
            viewer
        );

        if (problem != null) {
            return problem;
        }

        if (Expeditions.data().runOf(member.getUUID()) != null) {
            return Expeditions.text("problem.busy");
        }

        return waitProblem(member);
    }

    private static Component waitProblem(ServerPlayer player) {
        int seconds = ExpeditionProgress.get(player.level().getServer()).waitSeconds(player.getUUID());

        return seconds == 0 ? null : Expeditions.text(
            "problem.wait",
            "%d:%02d".formatted(
                seconds / 60,
                seconds % 60
            )
        );
    }

    static List<ServerPlayer> group(
        ServerPlayer starter,
        GlobalPos portal
    ) {
        return Guilds.partyMembers(starter.getUUID())
            .stream()
            .map(member -> starter.level().getServer().getPlayerList().getPlayer(member))
            .filter(member -> member != null && takeProblem(
                member,
                portal,
                member
            ) == null)
            .toList();
    }

    static Component leaderProblem(ServerPlayer starter) {
        PartyData.Party party = Parties.data().partyOf(starter.getUUID());

        return party == null || party.leader.equals(starter.getUUID()) ? null : Expeditions.text("problem.not_leader");
    }

    static boolean full() {
        return Expeditions.data().runs().size() >= FeaturesConfig.get().maxRuns;
    }

    static Component lockedReason(
        Guild guild,
        String difficulty
    ) {
        if (Difficulties.unlocked(
            guild,
            difficulty
        )) {
            return null;
        }

        if (guild.isPublic) {
            return Expeditions.text("locked.public");
        }

        String needed = Difficulties.ORDER.get(Math.max(
            0,
            Difficulties.ORDER.indexOf(difficulty) - 1
        ));

        return Expeditions.text(
            "locked.clear",
            Expeditions.difficultyName(needed)
        );
    }

    static Component startProblem(
        ServerPlayer starter,
        GlobalPos portal,
        Guild guild,
        String difficulty
    ) {
        ExpeditionData.Run own = Expeditions.data().runOf(starter.getUUID());

        if (own != null) {
            return Expeditions.text(own.ready ? "problem.busy" : "problem.preparing");
        }

        Component leader = leaderProblem(starter);

        if (leader != null) {
            return leader;
        }

        if (full()) {
            return Expeditions.text("problem.full");
        }

        Component waiting = waitProblem(starter);

        if (waiting != null) {
            return waiting;
        }

        Component ownProblem = memberProblem(
            starter,
            portal
        );

        if (ownProblem != null) {
            return ownProblem;
        }

        Component locked = lockedReason(
            guild,
            difficulty
        );

        if (locked != null) {
            return locked;
        }

        return groupProblem(
            group(
                starter,
                portal
            ),
            difficulty
        );
    }

    private static Component groupProblem(
        List<ServerPlayer> group,
        String difficulty
    ) {
        if (difficulty.equals(Difficulties.EXTREME)) {
            for (ServerPlayer member : group) {
                if (!ExpeditionProgress.get(member.level().getServer()).beatenChainedGod(member.getUUID())) {
                    return Expeditions.text(
                        "problem.chained_god",
                        member.getDisplayName()
                    );
                }
            }
        }

        List<ExpeditionDraw.Candidate> candidates = ExpeditionDraw.candidates(difficulty);

        if (candidates.isEmpty()) {
            return Expeditions.text("problem.failed");
        }

        if (!fitting(
            candidates,
            group.size()
        ).isEmpty()) {
            return null;
        }

        int least = candidates.stream()
            .mapToInt(candidate -> minGroupSize(candidate.loaded()))
            .min()
            .getAsInt();

        if (group.size() < least) {
            return Expeditions.text(
                "problem.too_few",
                least
            );
        }

        return Expeditions.text(
            "problem.too_many",
            candidates.stream()
                .mapToInt(candidate -> candidate.loaded().getMaxGroupSize())
                .max()
                .getAsInt()
        );
    }

    static int minGroupSize(Dungeon dungeon) {
        return Math.max(
            1,
            dungeon.getMinGroupSize()
        );
    }

    private static List<ExpeditionDraw.Candidate> fitting(
        List<ExpeditionDraw.Candidate> candidates,
        int size
    ) {
        return candidates.stream()
            .filter(candidate -> size >= minGroupSize(candidate.loaded()) && size <= candidate.loaded().getMaxGroupSize())
            .toList();
    }

    static Component start(
        ServerPlayer starter,
        GlobalPos portal,
        Guild guild,
        String difficulty
    ) {
        Component problem = startProblem(
            starter,
            portal,
            guild,
            difficulty
        );
        MinecraftServer server = starter.level().getServer();
        ServerLevel level = ExpeditionPlots.level(server);

        if (problem != null || level == null) {
            return problem != null ? problem : Expeditions.text("problem.failed");
        }

        List<ServerPlayer> group = group(
            starter,
            portal
        );
        List<UUID> ids = group.stream()
            .map(ServerPlayer::getUUID)
            .toList();
        ExpeditionDraw.Candidate drawn = ExpeditionDraw.draw(
            fitting(
                ExpeditionDraw.candidates(difficulty),
                group.size()
            ),
            ids,
            starter.getUUID(),
            difficulty,
            ExpeditionProgress.get(server),
            level.getRandom()
        );
        int plot = drawn == null ? 0 : Expeditions.data().reservePlot();

        if (plot == 0) {
            return Expeditions.text("problem.failed");
        }

        ExpeditionData.Run run = new ExpeditionData.Run(
            UUID.randomUUID(),
            plot,
            portal,
            guild.id,
            drawn.dungeon(),
            difficulty,
            drawn.boss(),
            starter.getUUID()
        );
        run.inside.addAll(ids);
        Expeditions.data().add(run);
        Expeditions.save(server);

        tell(
            group,
            Expeditions.text("preparing")
        );

        tellLeftOut(
            starter,
            portal,
            ids
        );

        ChunkLoads.load(
            level,
            ExpeditionPlots.anchor(plot),
            ready -> placePlot(
                level,
                run,
                ready
            )
        );

        return null;
    }

    private static void tellLeftOut(
        ServerPlayer starter,
        GlobalPos portal,
        List<UUID> group
    ) {
        for (UUID id : Guilds.partyMembers(starter.getUUID())) {
            ServerPlayer member = starter.level().getServer().getPlayerList().getPlayer(id);

            if (member == null || group.contains(id)) {
                continue;
            }

            Component problem = takeProblem(
                member,
                portal,
                member
            );

            if (problem != null) {
                member.sendSystemMessage(Expeditions.text(
                    "left_out",
                    problem
                ));

                starter.sendSystemMessage(Expeditions.text(
                    "member_left_out",
                    member.getDisplayName(),
                    takeProblem(
                        member,
                        portal,
                        starter
                    )
                ));
            }
        }
    }

    private static boolean current(ExpeditionData.Run run) {
        return Expeditions.data() != null && Expeditions.data().run(run.id) == run && !run.ready;
    }

    private static void placePlot(
        ServerLevel level,
        ExpeditionData.Run run,
        boolean ready
    ) {
        if (!current(run)) {
            return;
        }

        Dungeon dungeon = Dungeon.getDungeon(run.dungeon);
        DungeonPortalEntity entity = ready && dungeon != null ? ExpeditionPlots.place(
            level,
            run.plot,
            dungeon
        ) : null;

        if (entity == null) {
            fail(
                level.getServer(),
                run,
                Expeditions.text("problem.failed")
            );

            return;
        }

        Set<ChunkPos> planned = ExpeditionPlots.chunks(
            level,
            run.plot,
            entity
        );

        record(
            level.getServer(),
            run,
            planned
        );

        ChunkLoads.load(
            level,
            planned,
            loaded -> build(
                level,
                run,
                dungeon,
                entity,
                loaded
            )
        );
    }

    private static void record(
        MinecraftServer server,
        ExpeditionData.Run run,
        Set<ChunkPos> chunks
    ) {
        for (ChunkPos chunk : chunks) {
            if (!run.chunks.contains(chunk.pack())) {
                run.chunks.add(chunk.pack());
            }
        }

        Expeditions.data().setDirty();
        Expeditions.save(server);
    }

    private static boolean starterLeft(ExpeditionData.Run run) {
        List<UUID> others = run.inside
            .stream()
            .filter(id -> !Guilds.partyMembers(run.starter).contains(id))
            .toList();

        return others.stream().anyMatch(id -> Guilds.partyMembers(id)
            .stream()
            .anyMatch(member -> !member.equals(id) && others.contains(member)));
    }

    private static Component entryProblem(
        ServerPlayer member,
        ExpeditionData.Run run,
        ServerPlayer viewer
    ) {
        if (!Guilds.partyMembers(run.starter).contains(member.getUUID())) {
            return Expeditions.text("problem.left_party");
        }

        Component problem = memberProblem(
            member,
            run.portal,
            viewer
        );

        if (problem != null) {
            return problem;
        }

        Component waiting = waitProblem(member);

        if (waiting != null) {
            return waiting;
        }

        if (run.difficulty.equals(Difficulties.EXTREME)
            && !ExpeditionProgress.get(member.level().getServer()).beatenChainedGod(member.getUUID())) {
            return Expeditions.text(
                "problem.chained_god",
                member.getDisplayName()
            );
        }

        return null;
    }

    private static void tellDropped(
        ExpeditionData.Run run,
        ServerPlayer member,
        Component problem
    ) {
        member.sendSystemMessage(Expeditions.text(
            "left_out",
            problem
        ));

        ServerPlayer starter = member.level().getServer().getPlayerList().getPlayer(run.starter);

        if (starter != null && starter != member) {
            starter.sendSystemMessage(Expeditions.text(
                "member_left_out",
                member.getDisplayName(),
                entryProblem(
                    member,
                    run,
                    starter
                )
            ));
        }
    }

    private static void build(
        ServerLevel level,
        ExpeditionData.Run run,
        Dungeon dungeon,
        DungeonPortalEntity entity,
        boolean loaded
    ) {
        if (!current(run)) {
            return;
        }

        MinecraftServer server = level.getServer();

        if (!loaded || !generate(
            level,
            run.plot,
            entity
        )) {
            fail(
                server,
                run,
                Expeditions.text("problem.failed")
            );

            return;
        }

        record(
            server,
            run,
            ExpeditionPlots.chunks(
                level,
                run.plot,
                entity
            )
        );

        if (starterLeft(run)) {
            fail(
                server,
                run,
                Expeditions.text("problem.starter_left")
            );

            return;
        }

        List<ServerPlayer> group = new ArrayList<>();

        for (UUID id : run.inside) {
            ServerPlayer member = server.getPlayerList().getPlayer(id);

            if (member == null) {
                continue;
            }

            Component problem = entryProblem(
                member,
                run,
                member
            );

            if (problem == null) {
                group.add(member);
            } else {
                tellDropped(
                    run,
                    member,
                    problem
                );
            }
        }

        run.inside.clear();

        for (ServerPlayer member : group) {
            run.inside.add(member.getUUID());
        }

        if (group.size() < minGroupSize(dungeon)) {
            fail(
                server,
                run,
                Expeditions.text(
                    "problem.too_few",
                    minGroupSize(dungeon)
                )
            );

            return;
        }

        run.entered.addAll(run.inside);

        boolean bossAdded = RunSpawns.during(
            run,
            () -> {
                DungeonPlacementHandler.refreshDungeon(
                    server,
                    level,
                    entity,
                    dungeon,
                    run.difficulty
                );

                RunSpawns.placeMimics(
                    level,
                    entity.getChestPosList(),
                    dungeon,
                    run.difficulty
                );
            }
        );

        entity.setChanged();

        if (!bossAdded) {
            fail(
                server,
                run,
                Expeditions.text("problem.failed")
            );

            return;
        }

        run.ready = true;
        run.lastOnline = server.overworld().getGameTime();
        Expeditions.data().setDirty();

        ExpeditionProgress progress = ExpeditionProgress.get(server);

        progress.setLastBoss(
            run.starter,
            run.boss
        );

        progress.rememberUnfinished(
            run.starter,
            run.difficulty,
            run.dungeon,
            run.boss
        );

        for (ServerPlayer member : group) {
            enter(
                member,
                level,
                entity,
                run
            );
        }
    }

    private static boolean generate(
        ServerLevel level,
        int plot,
        DungeonPortalEntity entity
    ) {
        if (entity.isDungeonStructureGenerated()) {
            return true;
        }

        if (!DungeonPlacementHandler.generateDungeonStructure(
            level,
            ExpeditionPlots.origin(plot),
            entity
        )) {
            return false;
        }

        entity.setDungeonStructureGenerated();

        entity.setChanged();

        return true;
    }

    static void fail(
        MinecraftServer server,
        ExpeditionData.Run run,
        Component reason
    ) {
        tell(
            run.inside
                .stream()
                .map(id -> server.getPlayerList().getPlayer(id))
                .filter(Objects::nonNull)
                .toList(),
            Expeditions.text(
                "cancelled",
                reason
            )
        );

        Expeditions.close(
            server,
            run,
            false
        );
    }

    private static void tell(
        List<ServerPlayer> players,
        Component message
    ) {
        players.forEach(player -> player.sendSystemMessage(message));
    }

    private static void enter(
        ServerPlayer player,
        ServerLevel level,
        DungeonPortalEntity entity,
        ExpeditionData.Run run
    ) {
        Dungeon dungeon = entity.getDungeon();
        ServerLevel surface = player.level();
        BlockPos home = DungeonPortals.standingSpotNear(
            surface,
            run.portal.pos()
        );

        Expeditions.data().setReturnPoint(new ExpeditionData.ReturnPoint(
            player.getUUID(),
            GlobalPos.of(
                surface.dimension(),
                home
            ),
            player.getYRot()
        ));

        ((ServerPlayerAccess) player).setDungeonInfo(
            level,
            ExpeditionPlots.anchor(run.plot),
            home
        );

        if (!dungeon.isPositiveEffectsAllowed()) {
            player.removeAllEffects();
        }

        entity.joinDungeon(player.getUUID());

        entity.setChanged();

        run.inside.add(player.getUUID());
        run.entered.add(player.getUUID());
        Expeditions.data().setDirty();

        Milestones.expeditionEntered(player);

        ServerPlayer moved = player.teleport(new TeleportTransition(
            level,
            Vec3.atLowerCornerOf(ExpeditionPlots.origin(run.plot)).add(
                0.5,
                0,
                0.5
            ),
            Vec3.ZERO,
            0,
            0,
            TeleportTransition.DO_NOTHING
        ));

        DungeonServerPacket.writeS2CDungeonInfoPacket(
            moved,
            dungeon.getBreakableBlockIdList(),
            dungeon.getplaceableBlockIdList(),
            dungeon.isElytraAllowed()
        );
    }

    private static boolean sharesParty(
        ServerPlayer player,
        ExpeditionData.Run run
    ) {
        UUID id = player.getUUID();

        return id.equals(run.starter)
            || Parties.data().sameParty(
                id,
                run.starter
            )
            || run.inside.stream().anyMatch(member -> Parties.data().sameParty(
                id,
                member
            ));
    }

    private static Component joinProblem(
        ServerPlayer player,
        ExpeditionData.Run run
    ) {
        DungeonPortalEntity entity = Expeditions.entityOf(
            player.level().getServer(),
            run
        );

        if (!run.ready || entity == null || entity.getDungeon() == null || !sharesParty(
            player,
            run
        )) {
            return Expeditions.text("problem.failed");
        }

        if (run.finished) {
            return Expeditions.text("problem.finished");
        }

        if (run.died.contains(player.getUUID()) || entity.getDeadDungeonPlayerUUIDs().contains(player.getUUID())) {
            return Expeditions.text("problem.died");
        }

        if (Expeditions.data().runOf(player.getUUID()) != null) {
            return Expeditions.text("problem.busy");
        }

        if (entity.getDungeonPlayerCount() + entity.getDeadDungeonPlayerUUIDs().size() >= entity.getDungeon().getMaxGroupSize()) {
            return Expeditions.text(
                "problem.too_many",
                entity.getDungeon().getMaxGroupSize()
            );
        }

        if (run.difficulty.equals(Difficulties.EXTREME)
            && !ExpeditionProgress.get(player.level().getServer()).beatenChainedGod(player.getUUID())) {
            return Expeditions.text(
                "problem.chained_god",
                player.getDisplayName()
            );
        }

        return memberProblem(
            player,
            run.portal
        );
    }

    static ExpeditionData.Run joinable(
        ServerPlayer player,
        GlobalPos portal
    ) {
        return Expeditions.data()
            .runs()
            .stream()
            .filter(run -> run.portal.equals(portal) && joinProblem(
                player,
                run
            ) == null)
            .findFirst()
            .orElse(null);
    }

    static Component join(
        ServerPlayer player,
        GlobalPos portal
    ) {
        ExpeditionData.Run run = joinable(
            player,
            portal
        );
        ServerLevel level = ExpeditionPlots.level(player.level().getServer());

        if (run == null || level == null) {
            return Expeditions.text("problem.cannot_join");
        }

        UUID id = player.getUUID();

        if (!JOINING.add(id)) {
            return null;
        }

        ChunkLoads.load(
            level,
            ExpeditionPlots.origin(run.plot),
            ready -> {
                JOINING.remove(id);

                if (!ready || level.getServer().getPlayerList().getPlayer(id) != player) {
                    return;
                }

                Component late = Expeditions.data().run(run.id) == run ? joinProblem(
                    player,
                    run
                ) : Expeditions.text("problem.cannot_join");
                DungeonPortalEntity entity = ExpeditionPlots.entity(
                    level,
                    run.plot
                );

                if (late != null || entity == null) {
                    player.sendSystemMessage(late != null ? late : Expeditions.text("problem.failed"));

                    return;
                }

                enter(
                    player,
                    level,
                    entity,
                    run
                );
            }
        );

        return null;
    }
}
