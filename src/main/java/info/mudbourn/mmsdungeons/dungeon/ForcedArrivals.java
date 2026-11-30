package info.mudbourn.mmsdungeons.dungeon;

import net.fabricmc.fabric.api.entity.event.v1.ServerEntityLevelChangeEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;

// Lands a player moved between the overworld and the dungeon without a dungeon portal on open floor going in, and at their spawn point coming out.
public final class ForcedArrivals {

    // Chunk radius loaded around the column before the arrival search runs.
    private static final int ARRIVAL_RADIUS = 2;

    private ForcedArrivals() {
    }

    public static void register() {
        ServerEntityLevelChangeEvents.AFTER_PLAYER_CHANGE_LEVEL.register(ForcedArrivals::onChange);
    }

    private static void onChange(ServerPlayer player, ServerLevel origin, ServerLevel destination) {
        if (DungeonPortals.takePortalMove(player)) {
            return;
        }
        boolean entering = origin.dimension() == Level.OVERWORLD && DungeonDimension.isDungeon(destination);
        boolean leaving = DungeonDimension.isDungeon(origin) && destination.dimension() == Level.OVERWORLD;
        if (entering) {
            BlockPos column = DungeonPortals.arrivalColumn(player.getBlockX(), player.getBlockZ());
            int x = column.getX();
            int z = column.getZ();
            destination.getChunkSource().addTicketAndLoadWithRadius(TicketType.PORTAL, new ChunkPos(x >> 4, z >> 4), ARRIVAL_RADIUS).whenCompleteAsync(
                (loaded, error) -> {
                    if (error == null && !player.hasDisconnected() && player.level() == destination) {
                        Vec3 spot = DungeonPortals.arrivalSpot(destination, x, z);
                        player.teleportTo(spot.x, spot.y, spot.z);
                    }
                },
                destination.getServer()
            );
        } else if (leaving) {
            TeleportTransition home = player.findRespawnPositionAndUseSpawnBlock(false, TeleportTransition.DO_NOTHING);
            if (home.newLevel() == destination) {
                player.teleportTo(home.position().x, home.position().y, home.position().z);
            } else {
                player.teleport(home);
            }
        }
    }
}
