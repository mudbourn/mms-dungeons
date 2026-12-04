package info.mudbourn.mmsdungeons.mobs.fangsnclaws;

import com.mojang.serialization.Codec;
import info.mudbourn.mmsdungeons.dungeon.DddPlacement;
import info.mudbourn.mmsdungeons.dungeon.DungeonDimension;
import info.mudbourn.mmsdungeons.mobs.fangsnclaws.entity.Mimic;
import java.util.ArrayList;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.storage.loot.LootTable;

// Swaps a share of the unopened labyrinth chests for Mimics the first time each dungeon chunk
// loads. A saved mark on the chunk keeps it to once, so chunks generated before this ran get their turn too.
public final class MimicChests {

    private static final float SHARE = 0.35f;

    private static AttachmentType<Boolean> SWAPPED;

    private MimicChests() {
    }

    public static void register() {
        SWAPPED = AttachmentRegistry.<Boolean>builder()
            .persistent(Codec.BOOL)
            .buildAndRegister(FangsNClaws.id("mimics_swapped"));
        ServerChunkEvents.CHUNK_LOAD.register((level, chunk, generated) -> {
            if (DungeonDimension.isDungeon(level) && !chunk.hasAttached(SWAPPED)) {
                level.getServer().execute(() -> swap(level, chunk));
            }
        });
    }

    private static void swap(ServerLevel level, LevelChunk chunk) {
        if (level.getChunkSource().getChunkNow(chunk.getPos().x(), chunk.getPos().z()) != chunk) {
            return;
        }
        if (chunk.hasAttached(SWAPPED)) {
            return;
        }
        chunk.setAttached(SWAPPED, true);
        chunk.markUnsaved();
        for (BlockEntity entity : new ArrayList<>(chunk.getBlockEntities().values())) {
            if (entity instanceof ChestBlockEntity chest && fromLabyrinth(chest) && level.getRandom().nextFloat() < SHARE) {
                replace(level, entity.getBlockPos());
            }
        }
    }

    // Whether a chest still holds an unrolled labyrinth loot table, which marks it as part of a Deadly Deadly Dungeon
    // piece without looking up the structure, whose start may sit in a chunk that is not loaded.
    private static boolean fromLabyrinth(ChestBlockEntity chest) {
        ResourceKey<LootTable> table = chest.getLootTable();
        return table != null && DddPlacement.isPlacedDdd(table.identifier());
    }

    private static void replace(ServerLevel level, BlockPos pos) {
        Mimic mimic = FangsNClawsMobs.MIMIC.create(level, EntitySpawnReason.STRUCTURE);
        if (mimic == null) {
            return;
        }
        mimic.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0.0f, 0.0f);
        mimic.consumeChest(pos);
        level.addFreshEntity(mimic);
    }
}
