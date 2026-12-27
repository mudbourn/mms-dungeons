package info.mudbourn.mmsdungeons.dungeon;

import info.mudbourn.mmsdungeons.expedition.ExpeditionProgress;
import info.mudbourn.mmsdungeons.guild.Guilds;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

public final class DeepGate {

    private static final int CHECK_INTERVAL = 10;
    private static final int GRACE_TICKS = 600;
    private static final Map<UUID, Integer> PASSED_AT = new HashMap<>();

    private DeepGate() {
    }

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(DeepGate::tick);
    }

    private static void tick(MinecraftServer server) {
        if (server.getTickCount() % CHECK_INTERVAL != 0) {
            return;
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (!(player.level() instanceof ServerLevel level)
                || !DungeonDimension.isDungeon(level)
                || player.getBlockY() >= DungeonDimension.SANCTUARY_BOTTOM
                || player.isCreative()
                || player.isSpectator()) {
                continue;
            }
            int now = server.getTickCount();
            boolean unguilded = ExpeditionProgress.get(server).councilVisitor(player.getUUID())
                && Guilds.data().guildOf(player.getUUID()) == null;

            if (!unguilded && GateCheck.passesDeep(player)) {
                PASSED_AT.put(player.getUUID(), now);
                continue;
            }
            Integer passedAt = PASSED_AT.get(player.getUUID());
            if (!unguilded && passedAt != null && now - passedAt < GRACE_TICKS) {
                continue;
            }
            DungeonPortals.sendToArrival(player, level, player.getBlockX(), player.getBlockZ(), () -> {
                player.resetFallDistance();
                player.sendSystemMessage(
                    unguilded
                        ? Component.translatable("gui.mms_dungeons.private_guild_needed")
                        : GateCheck.shortfall(true),
                    true
                );
            });
        }
    }
}
