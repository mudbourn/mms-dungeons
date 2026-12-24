package info.mudbourn.mmsdungeons.expedition;

import info.mudbourn.mmsdungeons.dungeon.DungeonPortals;
import info.mudbourn.mmsdungeons.dungeon.GateCheck;
import info.mudbourn.mmsdungeons.guild.Guild;
import info.mudbourn.mmsdungeons.guild.GuildPortals;
import info.mudbourn.mmsdungeons.guild.Guilds;
import info.mudbourn.mmsdungeons.party.Parties;
import info.mudbourn.mmsdungeons.party.PartyData;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.dungeonz.access.ServerPlayerAccess;
import net.dungeonz.block.entity.DungeonPortalEntity;
import net.dungeonz.dungeon.Dungeon;
import net.dungeonz.dungeon.DungeonPlacementHandler;
import net.dungeonz.network.DungeonServerPacket;
import net.dungeonz.util.DungeonHelper;
import net.dungeonz.util.InventoryHelper;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.PlayerSpawnFinder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.AbstractBedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.phys.Vec3;

public final class Expeditions {

    static final double PORTAL_REACH = 16.0;

    private static final int TICK_INTERVAL = 20;
    private static final long EMPTY_LIMIT_TICKS = 12000;
    private static final int RESPAWN_LOAD_RADIUS = 1;

    private static final Map<UUID, Preparation> PREPARING = new HashMap<>();
    private static final Set<UUID> RETURNING = new HashSet<>();
    private static final Set<UUID> JOINING = new HashSet<>();
    private static final Set<UUID> CAVERN_BOUND = new HashSet<>();

    private static ExpeditionData data;

    private Expeditions() {
    }

    public static void register() {
        ServerLifecycleEvents.SERVER_STARTED.register(server -> data = server.overworld().getDataStorage().computeIfAbsent(ExpeditionData.TYPE));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            data = null;
            PREPARING.clear();
            RETURNING.clear();
            JOINING.clear();
            CAVERN_BOUND.clear();
            ChunkLoads.clear();
        });
        ServerTickEvents.END_SERVER_TICK.register(Expeditions::tick);
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity instanceof ServerPlayer player) {
                recordDeath(player);
            }
        });
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> ExpeditionCommands.register(dispatcher));
        ExpeditionMenu.register();
    }

    static ExpeditionData data() {
        return data;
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
        return Component.translatable("dungeonz.difficulty." + difficulty);
    }

    static int minGroupSize(Dungeon dungeon) {
        return Math.max(
            1,
            dungeon.getMinGroupSize()
        );
    }

    static boolean preparing(Guild guild) {
        return PREPARING.containsKey(guild.id);
    }

    static List<ItemStack> required(
        Dungeon dungeon,
        String difficulty
    ) {
        return DungeonHelper.getRequiredItemStackList(dungeon).getOrDefault(
            difficulty,
            List.of()
        );
    }

    static int cooldownSeconds(
        MinecraftServer server,
        Guild guild,
        String dungeon
    ) {
        ServerLevel level = ExpeditionPlots.level(server);
        ExpeditionData.Plot plot = data.findPlot(
            guild.id,
            dungeon
        );

        if (level == null || plot == null) {
            return 0;
        }

        DungeonPortalEntity entity = ExpeditionPlots.entity(
            level,
            plot.index()
        );

        if (entity == null) {
            return 0;
        }

        return (int) Math.max(
            0,
            (entity.getCooldownTime() - level.getGameTime() + TICK_INTERVAL - 1) / TICK_INTERVAL
        );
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
        if (member == null) {
            return text("problem.offline");
        }

        if (!member.isAlive()) {
            return text("problem.dead");
        }

        if (!nearPortal(
            member,
            portal
        )) {
            return text("problem.too_far");
        }

        Component refusal = GuildPortals.refusal(
            member,
            portal
        );

        if (refusal != null) {
            return refusal;
        }

        return GateCheck.passes(member) ? null : GateCheck.shortfall(false);
    }

    static boolean canPay(
        ServerPlayer player,
        Dungeon dungeon,
        String difficulty
    ) {
        return InventoryHelper.hasRequiredItemStacks(
            player.getInventory(),
            required(
                dungeon,
                difficulty
            )
        );
    }

    private static List<ServerPlayer> group(
        ServerPlayer starter,
        GlobalPos portal
    ) {
        return Guilds.partyMembers(starter.getUUID())
            .stream()
            .map(member -> starter.level().getServer().getPlayerList().getPlayer(member))
            .filter(member -> member != null && memberProblem(
                member,
                portal
            ) == null)
            .toList();
    }

    static Component startProblem(
        ServerPlayer starter,
        GlobalPos portal,
        Guild guild,
        Dungeon dungeon,
        String difficulty
    ) {
        if (preparing(guild)) {
            return text("problem.preparing");
        }

        if (data.run(guild.id) != null) {
            return text("problem.in_use");
        }

        PartyData.Party party = Parties.data().partyOf(starter.getUUID());

        if (party != null && !party.leader.equals(starter.getUUID())) {
            return text("problem.not_leader");
        }

        if (cooldownSeconds(
            starter.level().getServer(),
            guild,
            dungeon.getDungeonTypeId()
        ) > 0) {
            return text("problem.cooldown");
        }

        Component own = memberProblem(
            starter,
            portal
        );

        if (own != null) {
            return own;
        }

        return groupProblem(
            group(
                starter,
                portal
            ),
            dungeon,
            difficulty
        );
    }

    private static Component groupProblem(
        List<ServerPlayer> group,
        Dungeon dungeon,
        String difficulty
    ) {
        if (group.size() < minGroupSize(dungeon)) {
            return text(
                "problem.too_few",
                minGroupSize(dungeon)
            );
        }

        if (group.size() > dungeon.getMaxGroupSize()) {
            return text(
                "problem.too_many",
                dungeon.getMaxGroupSize()
            );
        }

        for (ServerPlayer member : group) {
            if (!canPay(
                member,
                dungeon,
                difficulty
            )) {
                return text(
                    "problem.member_cannot_pay",
                    member.getDisplayName()
                );
            }
        }

        return null;
    }

    static Component start(
        ServerPlayer starter,
        GlobalPos portal,
        Guild guild,
        Dungeon dungeon,
        String difficulty
    ) {
        Component problem = startProblem(
            starter,
            portal,
            guild,
            dungeon,
            difficulty
        );
        ServerLevel level = ExpeditionPlots.level(starter.level().getServer());

        if (problem != null || level == null) {
            return problem != null ? problem : text("problem.failed");
        }

        List<ServerPlayer> group = group(
            starter,
            portal
        );
        Preparation preparation = new Preparation(
            guild,
            portal,
            dungeon,
            difficulty,
            starter.getUUID(),
            group.stream().map(ServerPlayer::getUUID).toList(),
            data.plot(
                guild.id,
                dungeon.getDungeonTypeId()
            )
        );
        PREPARING.put(
            guild.id,
            preparation
        );

        tell(
            group,
            text(
                "preparing",
                dungeonName(dungeon.getDungeonTypeId())
            )
        );

        tellLeftOut(
            starter,
            portal
        );

        ChunkLoads.load(
            level,
            ExpeditionPlots.anchor(preparation.plot()),
            ready -> placePlot(
                level,
                preparation,
                ready
            )
        );

        return null;
    }

    private static void tellLeftOut(
        ServerPlayer starter,
        GlobalPos portal
    ) {
        for (UUID id : Guilds.partyMembers(starter.getUUID())) {
            ServerPlayer member = starter.level().getServer().getPlayerList().getPlayer(id);
            Component problem = member == null ? null : memberProblem(
                member,
                portal
            );

            if (problem != null) {
                member.sendSystemMessage(text(
                    "left_out",
                    problem
                ));

                starter.sendSystemMessage(text(
                    "member_left_out",
                    member.getDisplayName(),
                    problem
                ));
            }
        }
    }

    private static boolean current(Preparation preparation) {
        return PREPARING.get(preparation.guild().id) == preparation;
    }

    private static void placePlot(
        ServerLevel level,
        Preparation preparation,
        boolean ready
    ) {
        if (!current(preparation)) {
            return;
        }

        DungeonPortalEntity entity = ready ? ExpeditionPlots.place(
            level,
            preparation.plot(),
            preparation.dungeon()
        ) : null;

        if (entity == null) {
            fail(
                level,
                preparation,
                text("problem.failed")
            );

            return;
        }

        if (entity.isOnCooldown((int) level.getGameTime())) {
            fail(
                level,
                preparation,
                text("problem.cooldown")
            );

            return;
        }

        ChunkLoads.load(
            level,
            ExpeditionPlots.chunks(
                level,
                preparation.plot(),
                entity
            ),
            loaded -> build(
                level,
                preparation,
                entity,
                loaded
            )
        );
    }

    private static void build(
        ServerLevel level,
        Preparation preparation,
        DungeonPortalEntity entity,
        boolean loaded
    ) {
        if (!current(preparation)) {
            return;
        }

        if (!loaded || !generate(
            level,
            preparation.plot(),
            entity
        )) {
            fail(
                level,
                preparation,
                text("problem.failed")
            );

            return;
        }

        List<ServerPlayer> group = new ArrayList<>();

        for (UUID id : preparation.group()) {
            ServerPlayer member = level.getServer().getPlayerList().getPlayer(id);

            if (member == null) {
                continue;
            }

            Component problem = memberProblem(
                member,
                preparation.portal()
            );

            if (problem == null) {
                group.add(member);
            } else {
                member.sendSystemMessage(text(
                    "left_out",
                    problem
                ));
            }
        }

        Component problem = groupProblem(
            group,
            preparation.dungeon(),
            preparation.difficulty()
        );

        if (problem != null) {
            fail(
                level,
                preparation,
                problem
            );

            return;
        }

        PREPARING.remove(preparation.guild().id);

        DungeonPlacementHandler.refreshDungeon(
            level.getServer(),
            level,
            entity,
            preparation.dungeon(),
            preparation.difficulty()
        );

        entity.setChanged();

        data.add(new ExpeditionData.Run(
            preparation.guild().id,
            preparation.dungeon().getDungeonTypeId(),
            preparation.difficulty(),
            preparation.starter(),
            false,
            List.of(),
            level.getGameTime()
        ));

        for (ServerPlayer member : group) {
            enter(
                member,
                level,
                entity,
                preparation.portal(),
                preparation.plot()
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

    private static void fail(
        ServerLevel level,
        Preparation preparation,
        Component reason
    ) {
        PREPARING.remove(preparation.guild().id);

        tell(
            preparation.group()
                .stream()
                .map(id -> level.getServer().getPlayerList().getPlayer(id))
                .filter(Objects::nonNull)
                .toList(),
            text(
                "cancelled",
                reason
            )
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
        GlobalPos portal,
        int plot
    ) {
        Dungeon dungeon = entity.getDungeon();
        ServerLevel surface = player.level();

        InventoryHelper.decrementRequiredItemStacks(
            player.getInventory(),
            required(
                dungeon,
                entity.getDifficulty()
            )
        );

        BlockPos home = DungeonPortals.standingSpotNear(
            surface,
            portal.pos()
        );

        data.setReturnPoint(new ExpeditionData.ReturnPoint(
            player.getUUID(),
            GlobalPos.of(
                surface.dimension(),
                home
            ),
            player.getYRot()
        ));

        ((ServerPlayerAccess) player).setDungeonInfo(
            level,
            ExpeditionPlots.anchor(plot),
            home
        );

        if (!dungeon.isPositiveEffectsAllowed()) {
            player.removeAllEffects();
        }

        entity.joinDungeon(player.getUUID());

        entity.setChanged();

        ServerPlayer moved = player.teleport(new TeleportTransition(
            level,
            Vec3.atLowerCornerOf(ExpeditionPlots.origin(plot)).add(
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

    private static DungeonPortalEntity entityOf(
        MinecraftServer server,
        ExpeditionData.Run run
    ) {
        ServerLevel level = ExpeditionPlots.level(server);
        ExpeditionData.Plot plot = data.findPlot(
            run.guild,
            run.dungeon
        );

        return level == null || plot == null ? null : ExpeditionPlots.entity(
            level,
            plot.index()
        );
    }

    static boolean sharesParty(
        ServerPlayer player,
        ExpeditionData.Run run
    ) {
        DungeonPortalEntity entity = entityOf(
            player.level().getServer(),
            run
        );

        if (player.getUUID().equals(run.starter) || Parties.data().sameParty(
            player.getUUID(),
            run.starter
        )) {
            return true;
        }

        return entity != null && entity.getDungeonPlayerUuids()
            .stream()
            .anyMatch(member -> Parties.data().sameParty(
                player.getUUID(),
                member
            ));
    }

    static Component joinProblem(
        ServerPlayer player,
        GlobalPos portal,
        Guild guild
    ) {
        ExpeditionData.Run run = data.run(guild.id);
        DungeonPortalEntity entity = run == null ? null : entityOf(
            player.level().getServer(),
            run
        );

        if (entity == null || entity.getDungeon() == null || !sharesParty(
            player,
            run
        )) {
            return text("problem.in_use");
        }

        if (run.finished) {
            return text("problem.finished");
        }

        if (run.died.contains(player.getUUID()) || entity.getDeadDungeonPlayerUUIDs().contains(player.getUUID())) {
            return text("problem.died");
        }

        int taken = entity.getDungeonPlayerCount() + entity.getDeadDungeonPlayerUUIDs().size();

        if (taken >= entity.getDungeon().getMaxGroupSize()) {
            return text(
                "problem.too_many",
                entity.getDungeon().getMaxGroupSize()
            );
        }

        Component own = memberProblem(
            player,
            portal
        );

        if (own != null) {
            return own;
        }

        return canPay(
            player,
            entity.getDungeon(),
            run.difficulty
        ) ? null : text("problem.missing_items");
    }

    static Component join(
        ServerPlayer player,
        GlobalPos portal,
        Guild guild
    ) {
        Component problem = joinProblem(
            player,
            portal,
            guild
        );
        ServerLevel level = ExpeditionPlots.level(player.level().getServer());

        if (problem != null || level == null) {
            return problem != null ? problem : text("problem.failed");
        }

        int plot = data.findPlot(
            guild.id,
            data.run(guild.id).dungeon
        ).index();
        UUID id = player.getUUID();

        if (!JOINING.add(id)) {
            return null;
        }

        ChunkLoads.load(
            level,
            ExpeditionPlots.origin(plot),
            ready -> {
                JOINING.remove(id);

                if (!ready || level.getServer().getPlayerList().getPlayer(id) != player) {
                    return;
                }

                Component late = joinProblem(
                    player,
                    portal,
                    guild
                );
                DungeonPortalEntity entity = ExpeditionPlots.entity(
                    level,
                    plot
                );

                if (late != null || entity == null) {
                    player.sendSystemMessage(late != null ? late : text("problem.failed"));

                    return;
                }

                enter(
                    player,
                    level,
                    entity,
                    portal,
                    plot
                );
            }
        );

        return null;
    }

    public static void sendHome(ServerPlayer player) {
        UUID id = player.getUUID();

        if (data == null || !RETURNING.add(id)) {
            return;
        }

        leaveRuns(player);

        MinecraftServer server = player.level().getServer();
        ExpeditionData.ReturnPoint point = data.returnPoint(id);
        ServerLevel target = point == null ? null : server.getLevel(point.position().dimension());

        if (target == null) {
            sendToRespawn(player);

            return;
        }

        ChunkLoads.load(
            target,
            point.position().pos(),
            ready -> {
                if (!arriving(
                    player,
                    ready
                )) {
                    return;
                }

                ServerPlayer moved = player.teleport(new TeleportTransition(
                    target,
                    Vec3.atBottomCenterOf(point.position().pos()),
                    Vec3.ZERO,
                    point.yaw(),
                    0,
                    TeleportTransition.DO_NOTHING
                ));
                moved.setPortalCooldown();

                data.forgetReturnPoint(id);
            }
        );
    }

    private static void sendToRespawn(ServerPlayer player) {
        ServerPlayer.RespawnConfig config = player.getRespawnConfig();
        ServerLevel level = config == null ? null : player.level().getServer().getLevel(config.respawnData().dimension());

        if (level == null) {
            sendToSharedSpawn(player);

            return;
        }

        ChunkLoads.load(
            level,
            ChunkPos.rangeClosed(
                ChunkPos.containing(config.respawnData().pos()),
                RESPAWN_LOAD_RADIUS
            ).toList(),
            ready -> {
                if (!ready) {
                    RETURNING.remove(player.getUUID());

                    return;
                }

                Optional<Vec3> spot = respawnSpot(
                    level,
                    config
                );

                if (spot.isEmpty()) {
                    sendToSharedSpawn(player);

                    return;
                }

                if (arriving(
                    player,
                    true
                )) {
                    player.teleport(new TeleportTransition(
                        level,
                        spot.get(),
                        Vec3.ZERO,
                        config.respawnData().yaw(),
                        0,
                        TeleportTransition.DO_NOTHING
                    ));
                }
            }
        );
    }

    private static Optional<Vec3> respawnSpot(
        ServerLevel level,
        ServerPlayer.RespawnConfig config
    ) {
        BlockPos pos = config.respawnData().pos();
        BlockState state = level.getBlockState(pos);
        Block block = state.getBlock();

        if (block instanceof RespawnAnchorBlock
            && (config.forced() || state.getValue(RespawnAnchorBlock.CHARGE) > 0)
            && RespawnAnchorBlock.canSetSpawn(
                level,
                pos
            )) {
            return RespawnAnchorBlock.findStandUpPosition(
                EntityTypes.PLAYER,
                level,
                pos
            );
        }

        if (block instanceof AbstractBedBlock bed && bed.getBedRule(
            level,
            pos
        ).canSetSpawn(level)) {
            return AbstractBedBlock.findStandUpPosition(
                EntityTypes.PLAYER,
                level,
                pos,
                state.getValue(AbstractBedBlock.FACING),
                config.respawnData().yaw()
            );
        }

        BlockState above = level.getBlockState(pos.above());
        boolean open = config.forced()
            && block.isPossibleToRespawnInThis(state)
            && above.getBlock().isPossibleToRespawnInThis(above);

        return open ? Optional.of(new Vec3(
            pos.getX() + 0.5,
            pos.getY() + 0.1,
            pos.getZ() + 0.5
        )) : Optional.empty();
    }

    private static void sendToSharedSpawn(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        ServerLevel level = server.findRespawnDimension();
        LevelData.RespawnData respawn = server.getRespawnData();

        ChunkLoads.load(
            level,
            respawn.pos(),
            ready -> {
                if (!ready) {
                    RETURNING.remove(player.getUUID());

                    return;
                }

                PlayerSpawnFinder.findSpawn(
                    level,
                    respawn.pos()
                ).whenCompleteAsync(
                    (spot, error) -> {
                        if (arriving(
                            player,
                            error == null
                        )) {
                            player.teleport(new TeleportTransition(
                                level,
                                spot,
                                Vec3.ZERO,
                                respawn.yaw(),
                                respawn.pitch(),
                                TeleportTransition.DO_NOTHING
                            ));
                        }
                    },
                    server
                );
            }
        );
    }

    private static boolean arriving(
        ServerPlayer player,
        boolean ready
    ) {
        RETURNING.remove(player.getUUID());

        return ready && player.level().getServer().getPlayerList().getPlayer(player.getUUID()) == player && player.isAlive();
    }

    private static void leaveRuns(ServerPlayer player) {
        for (ExpeditionData.Run run : data.runs()) {
            DungeonPortalEntity entity = entityOf(
                player.level().getServer(),
                run
            );

            if (entity != null && entity.getDungeonPlayerUuids().contains(player.getUUID())) {
                entity.leaveDungeon(player.getUUID());
                entity.setChanged();

                if (entity.getDungeonPlayerCount() == 0) {
                    close(
                        player.level().getServer(),
                        run,
                        entity
                    );
                }
            }
        }
    }

    private static boolean listed(ServerPlayer player) {
        return data.runs()
            .stream()
            .map(run -> entityOf(
                player.level().getServer(),
                run
            ))
            .anyMatch(entity -> entity != null && entity.getDungeonPlayerUuids().contains(player.getUUID()));
    }

    static boolean leave(ServerPlayer player) {
        boolean inside = ExpeditionPlots.level(player.level().getServer()) == player.level();
        boolean member = listed(player);

        if (inside) {
            sendHome(player);
        } else if (member) {
            leaveRuns(player);
        }

        return inside || member;
    }

    private static void close(
        MinecraftServer server,
        ExpeditionData.Run run,
        DungeonPortalEntity entity
    ) {
        if (!run.finished && entity.getDungeon() != null) {
            entity.setCooldownTime(entity.getDungeon().getCooldown() + (int) server.overworld().getGameTime());

            entity.setChanged();
        }

        data.remove(run);
    }

    private static void evict(
        MinecraftServer server,
        ExpeditionData.Run run,
        DungeonPortalEntity entity
    ) {
        for (UUID id : List.copyOf(entity.getDungeonPlayerUuids())) {
            ServerPlayer player = server.getPlayerList().getPlayer(id);

            if (player != null) {
                sendHome(player);
            }
        }

        entity.getDungeonPlayerUuids().clear();

        entity.getDeadDungeonPlayerUUIDs().clear();

        close(
            server,
            run,
            entity
        );
    }

    static boolean end(
        MinecraftServer server,
        Guild guild
    ) {
        Preparation preparation = PREPARING.get(guild.id);
        ExpeditionData.Run run = data.run(guild.id);
        ServerLevel level = ExpeditionPlots.level(server);

        if (level == null) {
            return false;
        }

        if (preparation != null) {
            fail(
                level,
                preparation,
                text("problem.ended")
            );
        }

        for (ExpeditionData.Plot plot : data.plotsOf(guild.id)) {
            ExpeditionPlots.withEntity(
                level,
                plot.index(),
                entity -> {
                    boolean running = run != null && run.dungeon.equals(plot.dungeon()) && data.run(guild.id) == run;

                    if (entity == null) {
                        if (running) {
                            data.remove(run);
                        }

                        return;
                    }

                    if (running) {
                        evict(
                            server,
                            run,
                            entity
                        );
                    }

                    entity.setCooldownTime(0);

                    entity.setChanged();
                }
            );
        }

        return preparation != null || run != null;
    }

    public static void finish(
        ServerLevel level,
        BlockPos pos
    ) {
        if (data == null || level != ExpeditionPlots.level(level.getServer())) {
            return;
        }

        ExpeditionData.Plot plot = data.plotAt(ExpeditionPlots.indexAt(pos));
        ExpeditionData.Run run = plot == null ? null : data.run(plot.guild());

        if (run == null || run.finished || !run.dungeon.equals(plot.dungeon())) {
            return;
        }

        run.finished = true;

        data.setDirty();

        Guild guild = Guilds.data().byId(run.guild);
        DungeonPortalEntity entity = ExpeditionPlots.entity(
            level,
            plot.index()
        );

        if (guild == null || entity == null) {
            return;
        }

        Set<UUID> members = new LinkedHashSet<>(entity.getDungeonPlayerUuids());

        members.addAll(entity.getDeadDungeonPlayerUUIDs());

        Set<UUID> listeners = new LinkedHashSet<>(members);

        listeners.addAll(Guilds.partyMembers(run.starter));

        level.getServer()
            .getPlayerList()
            .getPlayers()
            .stream()
            .map(ServerPlayer::getUUID)
            .filter(guild::has)
            .forEach(listeners::add);

        Component message = text(
            "finished",
            guild.name,
            dungeonName(run.dungeon),
            difficultyName(run.difficulty)
        );

        for (UUID id : listeners) {
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(id);

            if (player != null) {
                player.sendSystemMessage(message);
            }
        }

        ExpeditionEvents.FINISHED.invoker().finished(
            guild,
            run.dungeon,
            run.difficulty,
            members
        );
    }

    private static void recordDeath(ServerPlayer player) {
        if (data == null) {
            return;
        }

        for (ExpeditionData.Run run : data.runs()) {
            DungeonPortalEntity entity = entityOf(
                player.level().getServer(),
                run
            );

            if (entity != null && entity.getDungeonPlayerUuids().contains(player.getUUID())) {
                run.died.add(player.getUUID());

                data.setDirty();
            }
        }
    }

    private static void tick(MinecraftServer server) {
        ChunkLoads.tick();

        CAVERN_BOUND.removeIf(id -> {
            ServerPlayer player = server.getPlayerList().getPlayer(id);

            return player == null || !ExpeditionMenu.touchingPortal(player);
        });

        if (data == null || server.getTickCount() % TICK_INTERVAL != 0) {
            return;
        }

        tickRuns(server);

        sendStraysHome(server);
    }

    private static void dropDeparted(MinecraftServer server) {
        ServerLevel level = ExpeditionPlots.level(server);

        if (level == null) {
            return;
        }

        for (ServerPlayer player : List.copyOf(server.getPlayerList().getPlayers())) {
            if (player.isAlive() && !player.isChangingDimension() && player.level() != level) {
                leaveRuns(player);
            }
        }
    }

    private static void tickRuns(MinecraftServer server) {
        dropDeparted(server);

        long now = server.overworld().getGameTime();

        for (ExpeditionData.Run run : data.runs()) {
            DungeonPortalEntity entity = entityOf(
                server,
                run
            );

            if (entity == null) {
                continue;
            }

            if (run.died.addAll(entity.getDeadDungeonPlayerUUIDs())) {
                data.setDirty();
            }

            if (entity.getDungeonPlayerCount() == 0) {
                close(
                    server,
                    run,
                    entity
                );
            } else if (entity.getDungeonPlayerUuids().stream().anyMatch(id -> server.getPlayerList().getPlayer(id) != null)) {
                run.lastOnline = now;

                data.setDirty();
            } else if (now - run.lastOnline >= EMPTY_LIMIT_TICKS) {
                evict(
                    server,
                    run,
                    entity
                );
            }
        }
    }

    private static void sendStraysHome(MinecraftServer server) {
        ServerLevel level = ExpeditionPlots.level(server);

        if (level == null) {
            return;
        }

        for (ServerPlayer player : List.copyOf(level.players())) {
            if (player.isAlive()
                && !player.isCreative()
                && !player.isSpectator()
                && data.returnPoint(player.getUUID()) != null
                && !listed(player)
                && !inUnloadedRun(player)) {
                sendHome(player);
            }
        }
    }

    private static boolean inUnloadedRun(ServerPlayer player) {
        ExpeditionData.Plot plot = data.plotAt(ExpeditionPlots.indexAt(((ServerPlayerAccess) player).getDungeonPortalBlockPos()));
        ExpeditionData.Run run = plot == null ? null : data.run(plot.guild());

        return run != null && run.dungeon.equals(plot.dungeon()) && entityOf(
            player.level().getServer(),
            run
        ) == null;
    }

    private record Preparation(
        Guild guild,
        GlobalPos portal,
        Dungeon dungeon,
        String difficulty,
        UUID starter,
        List<UUID> group,
        int plot
    ) {
    }
}
