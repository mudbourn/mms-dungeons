package info.mudbourn.mmsdungeons.guild;

import info.mudbourn.mmseconomy.economy.Billing;
import info.mudbourn.mmsdungeons.config.GuildsConfig;
import info.mudbourn.mmsdungeons.expedition.ExpeditionEvents;
import info.mudbourn.mmsdungeons.party.PartyData;
import info.mudbourn.mmsdungeons.party.Parties;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.commands.Commands;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import xaero.pac.common.event.api.v2.OPACServerAddonRegister;

public final class Guilds {

    private static final int DAY_CHECK_TICKS = 20;

    private static GuildData data;
    private static MinecraftServer running;

    private Guilds() {
    }

    public static void register() {
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            running = server;
            data = server.overworld().getDataStorage().computeIfAbsent(GuildData.TYPE);
        });

        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            data = null;
            running = null;
            GuildNetworking.forgetAll();
        });

        OPACServerAddonRegister.EVENT.register((server, permissions, parties, trackers) -> {
            parties.register(
                GuildPartySystem.NAME,
                new GuildPartySystem()
            );

            GuildClaims.applyServerSettings();
        });

        ExpeditionEvents.FINISHED.register(Guilds::expeditionFinished);

        GuildBlocks.register();

        GuildNetworking.register();

        GuildMenu.register();

        GuildClaims.register();

        GuildAccounts.register();

        GuildPortals.register();

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            masterSeen(handler.player.getUUID());
            Paydays.onJoin(handler.player);
        });

        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            masterSeen(handler.player.getUUID());
            Paydays.onLeave(handler.player);
        });

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
            GuildCommands.register(dispatcher));

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (data != null && server.getTickCount() % DAY_CHECK_TICKS == 0 && data.lastDay != Billing.today(server)) {
                Paydays.dayChange(
                    server,
                    data
                );

                BountyService.dayChange(
                    server,
                    data
                );
            }
        });
    }

    private static void expeditionFinished(
        Guild guild,
        String dungeon,
        String difficulty,
        Set<UUID> members
    ) {
        if (data == null) {
            return;
        }

        guild.recordClear(
            dungeon,
            difficulty
        );
        data.setDirty();

        BountyService.expeditionFinished(
            running,
            data,
            dungeon,
            difficulty,
            members
        );
    }

    public static GuildData data() {
        return data;
    }

    public static List<UUID> partyMembers(UUID player) {
        PartyData parties = Parties.data();
        PartyData.Party party = parties == null ? null : parties.partyOf(player);

        return party == null ? List.of(player) : new ArrayList<>(party.members);
    }

    public static String nameOf(UUID player) {
        PartyData parties = Parties.data();

        return parties == null ? player.toString() : parties.nameOf(player);
    }

    public static boolean isAdmin(ServerPlayer player) {
        return Commands.hasPermission(Commands.LEVEL_GAMEMASTERS).test(player.createCommandSourceStack());
    }

    static GuildRank rankOf(
        ServerPlayer player,
        Guild guild
    ) {
        if (guild.isPublic && isAdmin(player)) {
            return GuildRank.GUILDMASTER;
        }

        return guild.rank(player.getUUID());
    }

    static boolean allowed(
        ServerPlayer player,
        Guild guild,
        GuildRank needed
    ) {
        GuildRank rank = rankOf(
            player,
            guild
        );

        return rank != null && rank.atLeast(needed);
    }

    static long absenceLeft(Guild guild) {
        long allowed = TimeUnit.DAYS.toMillis(GuildsConfig.get().absentMasterDays);

        return guild.masterSeen + allowed - System.currentTimeMillis();
    }

    static boolean canSucceed(
        ServerPlayer player,
        Guild guild
    ) {
        return !guild.isPublic
            && guild.rank(player.getUUID()) == GuildRank.OFFICER
            && guild.master != null
            && player.level().getServer().getPlayerList().getPlayer(guild.master) == null
            && absenceLeft(guild) <= 0;
    }

    private static void masterSeen(UUID player) {
        if (data == null) {
            return;
        }

        for (Guild guild : data.guilds) {
            if (player.equals(guild.master)) {
                guild.masterSeen = System.currentTimeMillis();
                data.setDirty();
            }
        }
    }
}
