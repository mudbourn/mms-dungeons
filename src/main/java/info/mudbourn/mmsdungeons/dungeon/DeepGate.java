package info.mudbourn.mmsdungeons.dungeon;

import info.mudbourn.mmsdungeons.expedition.ExpeditionProgress;
import info.mudbourn.mmsdungeons.expedition.GuildsmanRanks;
import info.mudbourn.mmsdungeons.expedition.RunResult;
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
                holdToRank(player);
                continue;
            }
            Integer passedAt = PASSED_AT.get(player.getUUID());
            if (!unguilded && passedAt != null && now - passedAt < GRACE_TICKS) {
                holdToRank(player);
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

    private static void holdToRank(ServerPlayer player) {
        int region = DungeonDimension.region(player.getBlockY());
        int rank = GuildsmanRanks.of(
            player.level().getServer(),
            player.getUUID()
        ).rank();

        if (region <= rank) {
            return;
        }

        RegionLift.lift(
            player,
            rank
        );
        player.sendSystemMessage(
            Component.translatable(
                "gui.mms_dungeons.region.rank_needed",
                RunResult.Tier.ofRank(region).label()
            ),
            true
        );
    }
}
