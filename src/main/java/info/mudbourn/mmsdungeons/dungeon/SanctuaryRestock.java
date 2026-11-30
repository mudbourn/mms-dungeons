package info.mudbourn.mmsdungeons.dungeon;

import com.mojang.serialization.Codec;
import info.mudbourn.mmsdungeons.MmsDungeons;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;

// Refills the looted chests and barrels of Sanctuary labyrinths with their own loot table once per Deep Region rebuild, as each chunk next loads.
public final class SanctuaryRestock {

    private static AttachmentType<Identifier> TABLE;
    private static AttachmentType<Integer> STOCKED;

    private SanctuaryRestock() {
    }

    public static void register() {
        TABLE = AttachmentRegistry.<Identifier>builder()
            .persistent(Identifier.CODEC)
            .buildAndRegister(MmsDungeons.id("restock_table"));
        STOCKED = AttachmentRegistry.<Integer>builder()
            .persistent(Codec.INT)
            .buildAndRegister(MmsDungeons.id("restocked_generation"));
        ServerChunkEvents.CHUNK_LOAD.register((level, chunk, generated) -> {
            if (DungeonDimension.isDungeon(level)) {
                level.getServer().execute(() -> restock(level, chunk));
            }
        });
    }

    private static void restock(ServerLevel level, LevelChunk chunk) {
        if (level.getChunkSource().getChunkNow(chunk.getPos().x(), chunk.getPos().z()) != chunk) {
            return;
        }
        LabyrinthSites.Site site = LabyrinthSites.siteAt(chunk.getPos().getMinBlockX(), chunk.getPos().getMinBlockZ());
        if (site == null || !LabyrinthSites.present(site, DddRuin.Level.SANCTUARY)) {
            return;
        }
        int current = DungeonGeneration.current();
        for (BlockEntity entity : chunk.getBlockEntities().values()) {
            int y = entity.getBlockPos().getY();
            if (!(entity instanceof RandomizableContainer container) || y < DddRuin.Level.SANCTUARY.minY() || y > DddRuin.Level.SANCTUARY.maxY()) {
                continue;
            }
            if (container.getLootTable() != null && !entity.hasAttached(TABLE)) {
                entity.setAttached(TABLE, container.getLootTable().identifier());
            }
            Identifier table = entity.getAttached(TABLE);
            Integer stocked = entity.getAttached(STOCKED);
            if (table == null || stocked != null && stocked == current) {
                continue;
            }
            if (stocked != null && container.getLootTable() == null) {
                container.clearContent();
                container.setLootTable(ResourceKey.create(Registries.LOOT_TABLE, table), level.getRandom().nextLong());
            }
            entity.setAttached(STOCKED, current);
            entity.setChanged();
        }
    }
}
