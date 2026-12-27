package info.mudbourn.mmsdungeons.expedition;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.PlayerSpawnFinder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.AbstractBedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.phys.Vec3;

final class Homecoming {

    private static final int RESPAWN_LOAD_RADIUS = 1;

    private static final Set<UUID> RETURNING = new HashSet<>();

    private Homecoming() {
    }

    static void clear() {
        RETURNING.clear();
    }

    static boolean claim(ServerPlayer player) {
        return RETURNING.add(player.getUUID());
    }

    static void send(
        ServerPlayer player,
        ExpeditionData.ReturnPoint point,
        Consumer<UUID> arrived
    ) {
        ServerLevel from = player.level();
        MinecraftServer server = from.getServer();
        ServerLevel target = point == null ? null : server.getLevel(point.position().dimension());

        if (target == null) {
            sendToRespawn(
                player,
                from,
                arrived
            );

            return;
        }

        ChunkLoads.load(
            target,
            point.position().pos(),
            ready -> {
                if (!arriving(
                    player,
                    from,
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

                arrived.accept(player.getUUID());
            }
        );
    }

    private static void sendToRespawn(
        ServerPlayer player,
        ServerLevel from,
        Consumer<UUID> arrived
    ) {
        ServerPlayer.RespawnConfig config = player.getRespawnConfig();
        ServerLevel level = config == null ? null : player.level().getServer().getLevel(config.respawnData().dimension());

        if (level == null) {
            sendToSharedSpawn(
                player,
                from,
                arrived
            );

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
                    sendToSharedSpawn(
                        player,
                        from,
                        arrived
                    );

                    return;
                }

                if (arriving(
                    player,
                    from,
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

                    arrived.accept(player.getUUID());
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

    private static void sendToSharedSpawn(
        ServerPlayer player,
        ServerLevel from,
        Consumer<UUID> arrived
    ) {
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
                            from,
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

                            arrived.accept(player.getUUID());
                        }
                    },
                    server
                );
            }
        );
    }

    private static boolean arriving(
        ServerPlayer player,
        ServerLevel from,
        boolean ready
    ) {
        RETURNING.remove(player.getUUID());

        return ready
            && player.level().getServer().getPlayerList().getPlayer(player.getUUID()) == player
            && player.isAlive()
            && player.level() == from;
    }
}
