package info.mudbourn.mmsdungeons.expedition;

import fr.factionbedrock.aerialhell.Registry.AerialHellBlocks;
import fr.factionbedrock.aerialhell.Registry.Worldgen.AerialHellDimensions;
import fr.factionbedrock.aerialhell.World.AerialHellTeleporter;
import info.mudbourn.mmsdungeons.dungeon.DungeonPortals;
import info.mudbourn.mmsdungeons.dungeon.GateCheck;
import info.mudbourn.mmsdungeons.guild.GuildPortals;
import info.mudbourn.mmsdungeons.guild.Guild;
import info.mudbourn.mmsdungeons.guild.Guilds;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;

public final class AerialHellEntry {

    private static final int ARRIVAL_LOAD_RADIUS = 2;

    private static final Set<UUID> MOVING = new HashSet<>();

    public record Home(
        GlobalPos position,
        float yaw
    ) {
    }

    private AerialHellEntry() {
    }

    public static Home home(UUID player) {
        ExpeditionData data = Expeditions.data();
        ExpeditionData.ReturnPoint point = data == null ? null : data.aerialReturn(player);

        return point == null ? null : new Home(
            point.position(),
            point.yaw()
        );
    }

    public static void sendToRespawn(ServerPlayer player) {
        if (player.getRespawnConfig() != null && Homecoming.claim(player)) {
            Homecoming.send(
                player,
                null,
                id -> {
                }
            );
        }
    }

    static void clear() {
        MOVING.clear();
    }

    static Component lockedReason(
        ServerPlayer player,
        GlobalPos portal
    ) {
        Guild owner = GuildPortals.ownerOf(portal);

        if (owner != null && owner.isPublic && Guilds.data().guildOf(player.getUUID()) == null) {
            return Expeditions.text("locked.private_guild");
        }

        return ExpeditionProgress.get(player.level().getServer()).aerialEarned(player.getUUID())
            ? null
            : Expeditions.text("locked.aerial");
    }

    static List<ServerPlayer> group(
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

    private static Component memberProblem(
        ServerPlayer member,
        GlobalPos portal
    ) {
        Component problem = ExpeditionEntry.memberProblem(
            member,
            portal
        );

        if (problem != null) {
            return problem;
        }

        return Expeditions.data().runOf(member.getUUID()) == null ? null : Expeditions.text("problem.busy");
    }

    static Component problem(
        ServerPlayer starter,
        GlobalPos portal
    ) {
        Component leader = ExpeditionEntry.leaderProblem(starter);

        if (leader != null) {
            return leader;
        }

        Component locked = lockedReason(
            starter,
            portal
        );

        if (locked != null) {
            return locked;
        }

        Component own = memberProblem(
            starter,
            portal
        );

        if (own != null) {
            return own;
        }

        for (ServerPlayer member : group(
            starter,
            portal
        )) {
            Component memberLocked = lockedReason(
                member,
                portal
            );

            if (memberLocked != null) {
                return Expeditions.text(
                    "problem.aerial_locked",
                    member.getDisplayName(),
                    memberLocked
                );
            }

            if (!GateCheck.passesDeep(member)) {
                return Expeditions.text(
                    "problem.aerial_gear",
                    member.getDisplayName()
                );
            }
        }

        return null;
    }

    static Component enter(
        ServerPlayer starter,
        GlobalPos portal
    ) {
        Component problem = problem(
            starter,
            portal
        );
        MinecraftServer server = starter.level().getServer();
        ServerLevel aerial = server.getLevel(AerialHellDimensions.AERIAL_HELL_DIMENSION);

        if (problem != null || aerial == null) {
            return problem != null ? problem : Expeditions.text("problem.failed");
        }

        List<ServerPlayer> group = group(
            starter,
            portal
        );

        if (group.stream().anyMatch(member -> MOVING.contains(member.getUUID()))) {
            return null;
        }

        group.forEach(member -> MOVING.add(member.getUUID()));

        BlockPos saved = Expeditions.data().arrival(portal);
        BlockPos target = saved != null ? saved : under(
            aerial.getWorldBorder(),
            portal.pos()
        );

        ChunkLoads.load(
            aerial,
            ChunkPos.rangeClosed(
                ChunkPos.containing(target),
                ARRIVAL_LOAD_RADIUS
            ).toList(),
            ready -> arrive(
                aerial,
                portal,
                target,
                group,
                ready
            )
        );

        return null;
    }

    private static BlockPos under(
        WorldBorder border,
        BlockPos portal
    ) {
        return BlockPos.containing(border.clampVec3ToBound(Vec3.atLowerCornerOf(portal)));
    }

    private static void arrive(
        ServerLevel aerial,
        GlobalPos portal,
        BlockPos target,
        List<ServerPlayer> group,
        boolean ready
    ) {
        group.forEach(member -> MOVING.remove(member.getUUID()));

        BlockPos arrival = ready ? arrivalPortal(
            aerial,
            portal,
            target
        ) : null;

        for (ServerPlayer member : group) {
            if (aerial.getServer().getPlayerList().getPlayer(member.getUUID()) != member) {
                continue;
            }

            Component problem = arrival == null ? Expeditions.text("problem.failed") : memberProblem(
                member,
                portal
            );

            if (problem != null) {
                member.sendSystemMessage(problem);

                continue;
            }

            send(
                member,
                aerial,
                portal,
                arrival
            );
        }
    }

    private static BlockPos arrivalPortal(
        ServerLevel aerial,
        GlobalPos portal,
        BlockPos target
    ) {
        if (aerial.getBlockState(target).is(AerialHellBlocks.AERIAL_HELL_PORTAL)) {
            return target;
        }

        BlockPos built = new AerialHellTeleporter(aerial)
            .createPortal(
                target,
                Direction.Axis.X
            )
            .map(rectangle -> rectangle.minCorner)
            .orElse(null);

        if (built != null) {
            Expeditions.data().setArrival(
                portal,
                built
            );
        }

        return built;
    }

    private static void send(
        ServerPlayer player,
        ServerLevel aerial,
        GlobalPos portal,
        BlockPos arrival
    ) {
        ServerLevel surface = player.level();
        BlockPos home = DungeonPortals.standingSpotNear(
            surface,
            portal.pos()
        );

        Expeditions.data().setAerialReturn(new ExpeditionData.ReturnPoint(
            player.getUUID(),
            GlobalPos.of(
                surface.dimension(),
                home
            ),
            player.getYRot()
        ));

        ServerPlayer moved = player.teleport(new TeleportTransition(
            aerial,
            Vec3.atBottomCenterOf(arrival),
            Vec3.ZERO,
            player.getYRot(),
            0,
            TeleportTransition.DO_NOTHING
        ));
        moved.setPortalCooldown();
    }

    public static boolean sendBack(ServerPlayer player) {
        ExpeditionData data = Expeditions.data();
        ExpeditionData.ReturnPoint point = data == null ? null : data.aerialReturn(player.getUUID());

        if (point == null) {
            return false;
        }

        if (Homecoming.claim(player)) {
            Homecoming.send(
                player,
                point,
                data::forgetAerialReturn
            );
        }

        return true;
    }

    static void tick(MinecraftServer server) {
        for (ExpeditionData.ReturnPoint point : Expeditions.data().aerialReturns()) {
            ServerPlayer player = server.getPlayerList().getPlayer(point.player());

            if (player != null
                && player.isAlive()
                && !player.isChangingDimension()
                && !player.level().dimension().equals(AerialHellDimensions.AERIAL_HELL_DIMENSION)) {
                Expeditions.data().forgetAerialReturn(point.player());
            }
        }
    }
}
