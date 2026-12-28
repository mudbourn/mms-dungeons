package info.mudbourn.mmsdungeons.expedition;

import info.mudbourn.mmsdungeons.net.RunLeavePayload;
import info.mudbourn.mmsdungeons.net.RunLoadingPayload;
import info.mudbourn.mmsdungeons.net.RunLoadingPayload.Stage;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

public final class RunLoading {

    private static final int SEND_TICKS = 4;
    private static final int SETTLE_TICKS = 10;
    private static final int ARRIVAL_LIMIT_TICKS = 800;

    private static final Map<UUID, Wait> WAITING = new HashMap<>();

    private RunLoading() {
    }

    private static final class Wait {

        private final ExpeditionData.Run run;
        private boolean entered;
        private int age;

        private Wait(ExpeditionData.Run run) {
            this.run = run;
        }
    }

    static void register() {
        PayloadTypeRegistry.clientboundPlay().register(
            RunLoadingPayload.TYPE,
            RunLoadingPayload.CODEC
        );

        PayloadTypeRegistry.serverboundPlay().register(
            RunLeavePayload.TYPE,
            RunLeavePayload.CODEC
        );

        ServerPlayNetworking.registerGlobalReceiver(
            RunLeavePayload.TYPE,
            (payload, context) -> leave(context.player())
        );

        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> WAITING.remove(handler.getPlayer().getUUID()));
    }

    static void clear() {
        WAITING.clear();
    }

    public static boolean waiting(ServerPlayer player) {
        return WAITING.containsKey(player.getUUID());
    }

    public static void loaded(ServerPlayer player) {
        Wait wait = WAITING.get(player.getUUID());

        if (wait != null && wait.entered) {
            WAITING.remove(player.getUUID());
        }
    }

    static void begin(
        ServerPlayer player,
        ExpeditionData.Run run
    ) {
        if (waiting(player) || !ServerPlayNetworking.canSend(
            player,
            RunLoadingPayload.TYPE
        )) {
            return;
        }

        Wait wait = new Wait(run);
        WAITING.put(
            player.getUUID(),
            wait
        );

        send(
            player,
            wait
        );
    }

    static void entered(ServerPlayer player) {
        Wait wait = WAITING.get(player.getUUID());

        if (wait != null) {
            wait.entered = true;
            wait.age = 0;
        }
    }

    static void tick(MinecraftServer server) {
        for (UUID id : List.copyOf(WAITING.keySet())) {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            Wait wait = WAITING.get(id);
            boolean cancelled = Expeditions.data().run(wait.run.id) != wait.run || !wait.run.inside.contains(id);
            wait.age++;

            if (player == null) {
                WAITING.remove(id);
            } else if (cancelled || wait.entered && wait.age >= ARRIVAL_LIMIT_TICKS) {
                WAITING.remove(id);

                send(
                    player,
                    wait.run,
                    Stage.CLOSED
                );
            } else if (wait.age % SEND_TICKS == 0) {
                send(
                    player,
                    wait
                );
            }
        }
    }

    private static void leave(ServerPlayer player) {
        Wait wait = WAITING.get(player.getUUID());

        if (wait != null && !wait.entered) {
            Expeditions.leave(player);
        }
    }

    private static void send(
        ServerPlayer player,
        Wait wait
    ) {
        send(
            player,
            wait.run,
            stage(
                player,
                wait
            )
        );
    }

    private static void send(
        ServerPlayer player,
        ExpeditionData.Run run,
        Stage stage
    ) {
        ServerPlayNetworking.send(
            player,
            new RunLoadingPayload(
                stage,
                RunBuild.progress(run),
                run.dungeon,
                run.difficulty
            )
        );
    }

    private static Stage stage(
        ServerPlayer player,
        Wait wait
    ) {
        if (!wait.entered) {
            return RunBuild.placing(wait.run) ? Stage.BUILDING : Stage.CLEARING;
        }

        boolean done = wait.age >= SETTLE_TICKS && RunBuild.finished(wait.run) && chunksSent(
            player,
            wait.run
        );

        return done ? Stage.DONE : Stage.FILLING;
    }

    private static boolean chunksSent(
        ServerPlayer player,
        ExpeditionData.Run run
    ) {
        return run.chunks.stream().noneMatch(chunk -> player.connection.chunkSender.isPending(chunk));
    }
}
