package info.mudbourn.mmsdungeons.ghost;

import info.mudbourn.mmsdungeons.config.FeaturesConfig;
import info.mudbourn.mmsdungeons.expedition.Expeditions;
import info.mudbourn.mmsdungeons.net.GhostHelpPayload;
import info.mudbourn.mmsdungeons.net.GhostSyncPayload;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class Ghosts {

    private static final String TAG = "mms_dungeons.ghost";
    private static final int SYNC_INTERVAL_TICKS = 10;
    private static final double PULL_SPEED = 0.6;
    private static final double MOVED_DISTANCE_SQR = 0.0001;

    private static final Set<UUID> SYNCED = new HashSet<>();
    private static final Map<UUID, Vec3> LAST_POSITIONS = new HashMap<>();

    private Ghosts() {
    }

    public static void register() {
        GhostSounds.register();

        PayloadTypeRegistry.clientboundPlay().register(
            GhostSyncPayload.TYPE,
            GhostSyncPayload.CODEC
        );
        PayloadTypeRegistry.serverboundPlay().register(
            GhostHelpPayload.TYPE,
            GhostHelpPayload.CODEC
        );
        ServerPlayNetworking.registerGlobalReceiver(
            GhostHelpPayload.TYPE,
            (payload, context) -> context.server().execute(() -> GhostHelps.use(
                context.player(),
                payload.help()
            ))
        );

        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity instanceof ServerPlayer player) {
                Expeditions.ghostOrEnd(player);
            }
        });
        ServerPlayerEvents.AFTER_RESPAWN.register((old, player, alive) -> embody(player));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> SYNCED.remove(handler.player.getUUID()));
        ServerTickEvents.END_SERVER_TICK.register(Ghosts::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            SYNCED.clear();
            LAST_POSITIONS.clear();
            Glimpses.clear();
            GhostHelps.clear();
        });
    }

    public static boolean isGhost(Player player) {
        if (player.level().isClientSide()) {
            return GhostView.isGhost(player.getUUID());
        }

        return player.entityTags().contains(TAG);
    }

    public static <T extends Player> List<T> withoutGhosts(List<T> players) {
        for (T player : players) {
            if (isGhost(player)) {
                return players.stream()
                    .filter(other -> !isGhost(other))
                    .toList();
            }
        }

        return players;
    }

    public static float chargeShare(ServerPlayer player) {
        Expeditions.Haunt haunt = Expeditions.hauntOf(player.getUUID());
        Haunting.Ghost ghost = haunt == null ? null : haunt.haunting().ghost(player.getUUID());

        if (ghost == null) {
            return 0.0F;
        }

        long left = Math.max(
            0,
            ghost.readyAt() - now(player.level().getServer())
        );

        return 1.0F - Math.min(
            1.0F,
            (float) left / GhostHelps.rechargeTicks()
        );
    }

    static long now(MinecraftServer server) {
        return server.overworld().getGameTime();
    }

    private static void tick(MinecraftServer server) {
        server.getPlayerList().getPlayers().forEach(Ghosts::embody);

        GhostHelps.tick(server);

        Set<UUID> synced = new HashSet<>();
        boolean syncing = server.getTickCount() % SYNC_INTERVAL_TICKS == 0;

        for (Expeditions.Haunt haunt : Expeditions.haunts()) {
            if (haunt.haunting().ghosts().isEmpty()) {
                continue;
            }

            List<ServerPlayer> members = haunt.members()
                .stream()
                .map(server.getPlayerList()::getPlayer)
                .filter(Objects::nonNull)
                .toList();

            haunt(
                server,
                haunt,
                members
            );

            for (ServerPlayer member : members) {
                synced.add(member.getUUID());

                if (syncing || !SYNCED.contains(member.getUUID())) {
                    sync(
                        member,
                        haunt
                    );
                }
            }
        }

        for (UUID id : SYNCED) {
            ServerPlayer player = server.getPlayerList().getPlayer(id);

            if (player != null && !synced.contains(id)) {
                ServerPlayNetworking.send(
                    player,
                    new GhostSyncPayload(
                        List.of(),
                        List.of(),
                        0,
                        GhostHelps.rechargeTicks()
                    )
                );
            }
        }

        SYNCED.clear();
        SYNCED.addAll(synced);
    }

    private static void haunt(
        MinecraftServer server,
        Expeditions.Haunt haunt,
        List<ServerPlayer> members
    ) {
        ServerLevel level = Expeditions.dungeonLevel(server);
        List<ServerPlayer> living = new ArrayList<>();

        for (ServerPlayer member : members) {
            if (!haunt.haunting().isGhost(member.getUUID()) && member.isAlive() && member.level() == level) {
                living.add(member);
            }
        }

        for (ServerPlayer member : living) {
            Vec3 last = LAST_POSITIONS.put(
                member.getUUID(),
                member.position()
            );

            if (last != null && last.distanceToSqr(member.position()) > MOVED_DISTANCE_SQR) {
                haunt.haunting().moved(now(server));

                Expeditions.hauntChanged();
            }
        }

        for (ServerPlayer member : members) {
            if (haunt.haunting().isGhost(member.getUUID()) && member.isAlive() && member.level() == level) {
                Glimpses.tick(member);

                pull(
                    member,
                    haunt.bounds(),
                    living
                );
            }
        }
    }

    private static void pull(
        ServerPlayer ghost,
        AABB bounds,
        List<ServerPlayer> living
    ) {
        ServerLevel level = ghost.level();
        Vec3 pos = ghost.position();
        Vec3 inside = new Vec3(
            Mth.clamp(
                pos.x,
                bounds.minX,
                bounds.maxX
            ),
            Mth.clamp(
                pos.y,
                level.getMinY(),
                level.getMaxY()
            ),
            Mth.clamp(
                pos.z,
                bounds.minZ,
                bounds.maxZ
            )
        );

        if (!inside.equals(pos)) {
            ghost.teleportTo(
                inside.x,
                inside.y,
                inside.z
            );

            return;
        }

        ServerPlayer nearest = null;

        for (ServerPlayer member : living) {
            if (nearest == null || member.distanceToSqr(ghost) < nearest.distanceToSqr(ghost)) {
                nearest = member;
            }
        }

        if (nearest == null) {
            return;
        }

        double range = FeaturesConfig.get().ghostRange;
        double distance = nearest.distanceTo(ghost);

        if (distance > 2.0 * range) {
            ghost.teleportTo(
                nearest.getX(),
                nearest.getY(),
                nearest.getZ()
            );
        } else if (distance > range) {
            double speed = Math.min(
                PULL_SPEED,
                0.2 + (distance - range) * 0.05
            );

            ghost.setDeltaMovement(nearest.position().subtract(pos).normalize().scale(speed));
            ghost.connection.send(new ClientboundSetEntityMotionPacket(ghost));
        }
    }

    private static void sync(
        ServerPlayer member,
        Expeditions.Haunt haunt
    ) {
        Haunting.Ghost ghost = haunt.haunting().ghost(member.getUUID());
        long left = ghost == null ? 0 : Math.max(
            0,
            ghost.readyAt() - now(member.level().getServer())
        );

        ServerPlayNetworking.send(
            member,
            new GhostSyncPayload(
                List.copyOf(haunt.haunting().ghosts()),
                GhostHelps.glowing(haunt.run()),
                (int) left,
                GhostHelps.rechargeTicks()
            )
        );
    }

    private static void embody(ServerPlayer player) {
        boolean ghost = Expeditions.isGhost(player);

        if (ghost && player.isAlive()) {
            haunted(player);
        } else if (!ghost && player.entityTags().contains(TAG)) {
            restore(player);
        }
    }

    private static void haunted(ServerPlayer player) {
        if (!player.entityTags().contains(TAG)) {
            player.addTag(TAG);
            player.stopRiding();
            player.stopUsingItem();
            player.closeContainer();

            changed(player);
        }

        player.setSilent(true);
        player.blocksBuilding = false;
        player.fallDistance = 0.0;
        player.clearFire();
        player.setAirSupply(player.getMaxAirSupply());

        if (!player.getActiveEffects().isEmpty()) {
            player.removeAllEffects();
        }

        Abilities abilities = player.getAbilities();

        if (!abilities.mayfly || !abilities.flying || !abilities.invulnerable) {
            abilities.mayfly = true;
            abilities.flying = true;
            abilities.invulnerable = true;

            player.onUpdateAbilities();
        }
    }

    private static void restore(ServerPlayer player) {
        player.removeTag(TAG);
        player.setSilent(false);
        player.blocksBuilding = true;
        player.gameMode.getGameModeForPlayer().updatePlayerAbilities(player.getAbilities());
        player.onUpdateAbilities();

        Glimpses.forget(player.getUUID());

        changed(player);
    }

    private static void changed(ServerPlayer player) {
        ServerLevel level = player.level();

        Glimpses.refresh(player);

        for (ServerPlayer other : level.players()) {
            if (other != player && isGhost(other)) {
                Glimpses.refresh(other);
            }
        }

        level.getWaypointManager().remakeConnections(player);
        level.getWaypointManager().updatePlayer(player);
    }
}
