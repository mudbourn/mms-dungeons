package info.mudbourn.mmsdungeons.client.expedition;

import info.mudbourn.mmsdungeons.net.RunLoadingPayload;
import info.mudbourn.mmsdungeons.net.RunLoadingPayload.Stage;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.LevelLoadTracker;
import net.minecraft.client.player.LocalPlayer;

public final class RunLoadingView {

    private static final int TURNS = 4;
    private static final float TURN_DEGREES = 360.0F / TURNS;
    private static final int LEAST_TURN_TICKS = 5;
    private static final int MOST_TURN_TICKS = 60;
    private static final int LIMIT_TICKS = 600;

    private static RunLoadingPayload state;
    private static boolean arrived;
    private static int arrivedTicks;
    private static int turnTicks;
    private static int turnsLeft;
    private static float turned;

    private RunLoadingView() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(
            RunLoadingPayload.TYPE,
            (payload, context) -> context.client().execute(() -> receive(
                context.client(),
                payload
            ))
        );

        ClientTickEvents.END_CLIENT_TICK.register(RunLoadingView::tick);

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clear());
    }

    public static boolean ready() {
        return state == null;
    }

    static RunLoadingPayload state() {
        return state;
    }

    static boolean hasArrived() {
        return arrived;
    }

    static void arrive() {
        arrived = true;
    }

    static float progress() {
        if (state == null) {
            return 1.0F;
        }

        return state.stage() == Stage.DONE
            ? 1.0F - (1.0F - state.progress()) * turnsLeft / TURNS
            : state.progress();
    }

    private static void clear() {
        state = null;
        arrived = false;
        arrivedTicks = 0;
        turnTicks = 0;
        turnsLeft = TURNS;
        turned = 0.0F;
    }

    private static void receive(
        Minecraft client,
        RunLoadingPayload payload
    ) {
        if (payload.stage() == Stage.CLOSED) {
            finish(client);

            return;
        }

        if (state == null) {
            if (payload.stage() == Stage.DONE || payload.stage() == Stage.FILLING) {
                return;
            }

            clear();
        } else if (state.stage() != Stage.DONE && payload.stage() == Stage.DONE) {
            turnsLeft = TURNS;
            turnTicks = 0;
        }

        state = payload;

        if (!arrived && !(client.gui.screen() instanceof RunLoadingScreen)) {
            client.setScreenAndShow(new RunLoadingScreen(new LevelLoadTracker()));
        }
    }

    private static void finish(Minecraft client) {
        boolean waiting = !arrived && client.gui.screen() instanceof RunLoadingScreen;

        if (client.player != null) {
            turn(
                client.player,
                -turned
            );
        }

        clear();

        if (waiting) {
            client.gui.setScreen(null);
        }
    }

    private static void tick(Minecraft client) {
        if (state == null || !arrived || client.player == null) {
            return;
        }

        arrivedTicks++;
        turnTicks++;

        if (arrivedTicks >= LIMIT_TICKS) {
            finish(client);

            return;
        }

        boolean drawn = turnTicks >= LEAST_TURN_TICKS && client.levelRenderer.hasRenderedAllSections();

        if (!drawn && turnTicks < MOST_TURN_TICKS) {
            return;
        }

        if (state.stage() == Stage.DONE) {
            turnsLeft--;
        }

        if (turnsLeft <= 0) {
            finish(client);

            return;
        }

        turnTicks = 0;

        turn(
            client.player,
            TURN_DEGREES
        );
    }

    private static void turn(
        LocalPlayer player,
        float degrees
    ) {
        turned += degrees;

        float yaw = player.getYRot() + degrees;

        player.setYRot(yaw);

        player.yRotO = yaw;

        player.setYHeadRot(yaw);

        player.yHeadRotO = yaw;
    }
}
