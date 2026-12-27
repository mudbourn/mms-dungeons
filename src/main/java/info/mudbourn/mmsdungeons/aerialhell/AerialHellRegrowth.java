package info.mudbourn.mmsdungeons.aerialhell;

import com.mojang.brigadier.context.CommandContext;
import fr.factionbedrock.aerialhell.Registry.Worldgen.AerialHellDimensions;
import info.mudbourn.mmsdungeons.config.FeaturesConfig;
import info.mudbourn.mmsdungeons.corpse.Drifting;
import info.mudbourn.mmsdungeons.corpse.Trips;
import info.mudbourn.mmsdungeons.dungeon.PortalLinks;
import info.mudbourn.mmsdungeons.expedition.ExpeditionProgress;
import info.mudbourn.mmsdungeons.expedition.Expeditions;
import info.mudbourn.mmsdungeons.guild.Guilds;
import java.io.IOException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import xaero.pac.common.claims.player.api.IPlayerClaimPosListAPI;
import xaero.pac.common.claims.player.api.IPlayerDimensionClaimsAPI;
import xaero.pac.common.server.api.OpenPACServerAPI;
import xaero.pac.common.server.claims.api.IServerClaimsManagerAPI;

public final class AerialHellRegrowth {

    private static final Logger LOG = LoggerFactory.getLogger("mms_dungeons/regrowth");

    private static final int TICK_INTERVAL = 20;
    private static final long HOUR_MILLIS = 3_600_000L;
    private static final long DAY_MILLIS = 24 * HOUR_MILLIS;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm z");

    private static final Map<UUID, Warning> TOLD = new HashMap<>();

    private static RegrowthData data;

    private enum Warning {
        DAY,
        HOUR,
        DUE
    }

    private AerialHellRegrowth() {
    }

    public static void register() {
        ServerLifecycleEvents.SERVER_STARTING.register(AerialHellRegrowth::starting);
        ServerLifecycleEvents.SERVER_STARTED.register(AerialHellRegrowth::started);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            data = null;
            TOLD.clear();
            AerialHellWaking.clear();
        });
        ServerTickEvents.END_SERVER_TICK.register(AerialHellRegrowth::tick);
        ServerPlayConnectionEvents.JOIN.register((listener, sender, server) -> AerialHellWaking.joined(listener.getPlayer()));
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> dispatcher.register(
            Commands.literal("aerialhellregrow")
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("now").executes(AerialHellRegrowth::now))
                .then(Commands.literal("status").executes(AerialHellRegrowth::status))
        ));
    }

    public static int generation() {
        return data == null ? 0 : data.generation();
    }

    public static long seed() {
        return data.seed();
    }

    public static long due() {
        return data.due();
    }

    static RegrowthData data() {
        return data;
    }

    private static void starting(MinecraftServer server) {
        data = RegrowthData.get(server);

        long latest = nextDue();

        if (data.due() == 0 || data.due() > latest) {
            data.setDue(latest);
            server.getDataStorage().saveAndJoin();
        }

        if (data.deleting() || System.currentTimeMillis() >= data.due()) {
            regrow(server);
        }
    }

    private static void regrow(MinecraftServer server) {
        data.setDeleting(true);
        server.getDataStorage().saveAndJoin();

        try {
            AerialHellDeletion.delete(server);
        } catch (IOException | RuntimeException e) {
            LOG.error("Could not delete Aerial Hell, starting with what is there", e);
            data.setDeleting(false);
            server.getDataStorage().saveAndJoin();

            return;
        }

        data.regrown(
            new SecureRandom().nextLong(),
            nextDue()
        );
        server.getDataStorage().saveAndJoin();
        LOG.info("Aerial Hell regrown");
    }

    private static long nextDue() {
        return System.currentTimeMillis() + (long) (FeaturesConfig.get().aerialRegrowDays * DAY_MILLIS);
    }

    private static void started(MinecraftServer server) {
        if (!data.cleanup()) {
            return;
        }

        Drifting.driftAll(
            server,
            AerialHellDimensions.AERIAL_HELL_DIMENSION
        );
        Expeditions.forgetAerialPositions();
        PortalLinks.get(server).forgetSurfaces(AerialHellDimensions.AERIAL_HELL_DIMENSION);
        Guilds.forgetPortals(AerialHellDimensions.AERIAL_HELL_DIMENSION);
        Trips.forgetGround(server);

        unclaim(server);

        server.overworld().getDataStorage().saveAndJoin();

        data.cleaned();
        server.getDataStorage().saveAndJoin();
    }

    private static void unclaim(MinecraftServer server) {
        Identifier dimension = AerialHellDimensions.AERIAL_HELL_DIMENSION.identifier();
        IServerClaimsManagerAPI claims = OpenPACServerAPI.get(server).getServerClaimsManager();
        List<ChunkPos> claimed = claims.getPlayerInfoStream()
            .map(info -> info.getDimension(dimension))
            .filter(Objects::nonNull)
            .flatMap(IPlayerDimensionClaimsAPI::getStream)
            .flatMap(IPlayerClaimPosListAPI::getStream)
            .toList();

        for (ChunkPos chunk : claimed) {
            claims.unclaim(
                dimension,
                chunk.x(),
                chunk.z()
            );
        }
    }

    private static void tick(MinecraftServer server) {
        if (data == null || server.getTickCount() % TICK_INTERVAL != 0) {
            return;
        }

        TOLD.keySet().removeIf(id -> {
            ServerPlayer player = server.getPlayerList().getPlayer(id);

            return player == null || !inAerialHell(player);
        });

        ExpeditionProgress progress = ExpeditionProgress.get(server);
        Warning warning = warning(data.due() - System.currentTimeMillis());

        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (!inAerialHell(player)) {
                continue;
            }

            if (!progress.aerialVisited(player.getUUID())) {
                progress.visitAerial(player.getUUID());
                player.sendSystemMessage(text("first_trip"));
            }

            if (warning != null && TOLD.put(
                player.getUUID(),
                warning
            ) != warning) {
                player.sendSystemMessage(text(switch (warning) {
                    case DAY -> "warning.day";
                    case HOUR -> "warning.hour";
                    case DUE -> "warning.due";
                }));
            }
        }
    }

    private static boolean inAerialHell(ServerPlayer player) {
        return player.level().dimension().equals(AerialHellDimensions.AERIAL_HELL_DIMENSION);
    }

    private static Warning warning(long left) {
        if (left <= 0) {
            return Warning.DUE;
        }

        if (left <= HOUR_MILLIS) {
            return Warning.HOUR;
        }

        return left <= DAY_MILLIS ? Warning.DAY : null;
    }

    static Component text(String key) {
        return Component.translatable("gui.mms_dungeons.regrowth." + key);
    }

    private static int now(CommandContext<CommandSourceStack> context) {
        data.setDue(System.currentTimeMillis());
        context.getSource().getServer().getDataStorage().saveAndJoin();
        context.getSource().sendSuccess(
            () -> Component.literal("Aerial Hell regrows at the next server start"),
            true
        );

        return 1;
    }

    private static int status(CommandContext<CommandSourceStack> context) {
        String date = DATE.format(Instant.ofEpochMilli(data.due()).atZone(ZoneId.systemDefault()));
        String message = System.currentTimeMillis() >= data.due()
            ? "Aerial Hell is due and regrows at the next server start (due since " + date + ")"
            : "Aerial Hell regrows at the first server start after " + date;

        context.getSource().sendSuccess(
            () -> Component.literal(message),
            false
        );

        return 1;
    }
}
