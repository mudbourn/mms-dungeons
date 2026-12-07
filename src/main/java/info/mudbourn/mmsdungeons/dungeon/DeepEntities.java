package info.mudbourn.mmsdungeons.dungeon;

import com.mojang.serialization.Codec;
import info.mudbourn.mmsdungeons.MmsDungeons;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

public final class DeepEntities {

    private static final int STAMP_INTERVAL = 20;
    private static final Component AWAY = Component.literal("The Deep Region rebuilt while you were away. You wake up on the surface.");

    public static AttachmentType<Integer> GENERATION;

    private static final List<Entity> LEFT_BEHIND = new ArrayList<>();
    // Set on a worldgen thread while a structure places its blocks and entities.
    private static final ThreadLocal<Boolean> GENERATING = ThreadLocal.withInitial(() -> false);

    private DeepEntities() {
    }

    public static void register() {
        GENERATION = AttachmentRegistry.<Integer>builder()
            .persistent(Codec.INT)
            .buildAndRegister(MmsDungeons.id("dungeon_generation"));
        ServerEntityEvents.ENTITY_LOAD.register(DeepEntities::onLoad);
        ServerTickEvents.END_SERVER_TICK.register(DeepEntities::tick);
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> onJoin(handler.player));
    }

    public static void generating(boolean on) {
        GENERATING.set(on);
    }

    // Template entities are read from NBT too, so they take the current generation instead of the legacy one.
    public static void stampLegacy(Entity entity) {
        if (!(entity instanceof Player) && DungeonDimension.isDungeon(entity.level()) && !entity.hasAttached(GENERATION)) {
            entity.setAttached(GENERATION, GENERATING.get() ? DungeonGeneration.current() : 0);
        }
    }

    private static void onLoad(Entity entity, ServerLevel level) {
        if (entity instanceof Player || !DungeonDimension.isDungeon(level)) {
            return;
        }
        Integer stamp = entity.getAttached(GENERATION);
        int now = DungeonGeneration.current();
        if (stamp != null && stamp < now && (entity.getY() < DungeonDimension.SANCTUARY_BOTTOM || stamp < DungeonGeneration.wiped())) {
            LEFT_BEHIND.add(entity);
        } else if (stamp == null || stamp != now) {
            entity.setAttached(GENERATION, now);
        }
    }

    private static void tick(MinecraftServer server) {
        List<Entity> leftBehind = List.copyOf(LEFT_BEHIND);
        LEFT_BEHIND.clear();
        for (Entity entity : leftBehind) {
            if (!entity.isRemoved()) {
                entity.discard();
            }
        }
        if (server.getTickCount() % STAMP_INTERVAL != 0) {
            return;
        }
        int now = DungeonGeneration.current();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            Integer stamp = player.getAttached(GENERATION);
            if (DungeonDimension.isDungeon(player.level()) && (stamp == null || stamp != now)) {
                player.setAttached(GENERATION, now);
            }
        }
    }

    private static void onJoin(ServerPlayer player) {
        if (!DungeonDimension.isDungeon(player.level())) {
            return;
        }
        Integer stamp = player.getAttached(GENERATION);
        int stamped = stamp == null ? 0 : stamp;
        boolean stale = stamped < DungeonGeneration.current()
            && (player.getY() < DungeonDimension.SANCTUARY_BOTTOM || stamped < DungeonGeneration.wiped());
        if (stale || DeepRebuild.isClosed()) {
            DeepRebuild.evacuate(player);
            player.sendSystemMessage(stale ? AWAY : DeepRebuild.CLOSED);
        }
    }
}
