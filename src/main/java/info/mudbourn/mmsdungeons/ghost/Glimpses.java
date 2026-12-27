package info.mudbourn.mmsdungeons.ghost;

import info.mudbourn.mmsdungeons.mixin.features.ChunkMapAccessor;
import info.mudbourn.mmsdungeons.mixin.features.TrackedEntityAccessor;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

public final class Glimpses {

    private static final int LENGTH_TICKS = 20;
    private static final int LEAST_GAP_TICKS = 200;
    private static final int GAP_SPREAD_TICKS = 201;

    private static final Map<UUID, Glimpse> GLIMPSES = new HashMap<>();

    private record Glimpse(
        long next,
        long until
    ) {
    }

    private Glimpses() {
    }

    public static boolean showing(ServerPlayer ghost) {
        Glimpse glimpse = GLIMPSES.get(ghost.getUUID());

        return glimpse != null && glimpse.until() > ghost.level().getGameTime();
    }

    static void tick(ServerPlayer ghost) {
        long now = ghost.level().getGameTime();
        Glimpse glimpse = GLIMPSES.computeIfAbsent(
            ghost.getUUID(),
            id -> new Glimpse(
                now + gap(ghost),
                0
            )
        );

        if (now >= glimpse.next()) {
            show(ghost);
        } else if (now == glimpse.until()) {
            refresh(ghost);
        }
    }

    static void show(ServerPlayer ghost) {
        if (showing(ghost)) {
            return;
        }

        long now = ghost.level().getGameTime();

        GLIMPSES.put(
            ghost.getUUID(),
            new Glimpse(
                now + gap(ghost),
                now + LENGTH_TICKS
            )
        );

        refresh(ghost);
    }

    static void forget(UUID ghost) {
        GLIMPSES.remove(ghost);
    }

    static void clear() {
        GLIMPSES.clear();
    }

    static void refresh(ServerPlayer player) {
        ServerLevel level = player.level();
        ChunkMapAccessor chunks = (ChunkMapAccessor) level.getChunkSource().chunkMap;
        Object tracked = chunks.mmsDungeons$entityMap().get(player.getId());

        if (tracked != null) {
            ((TrackedEntityAccessor) tracked).mmsDungeons$updatePlayers(level.players());
        }
    }

    private static int gap(ServerPlayer ghost) {
        return LEAST_GAP_TICKS + ghost.getRandom().nextInt(GAP_SPREAD_TICKS);
    }
}
