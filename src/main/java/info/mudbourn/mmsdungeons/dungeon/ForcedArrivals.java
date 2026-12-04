package info.mudbourn.mmsdungeons.dungeon;

import net.fabricmc.fabric.api.entity.event.v1.ServerEntityLevelChangeEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.TeleportTransition;

// Lands a player moved between the overworld and the dungeon without a dungeon portal on open floor going in, and at their spawn point coming out.
public final class ForcedArrivals {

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
            DungeonPortals.sendToArrival(player, destination, player.getBlockX(), player.getBlockZ(), () -> { });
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
