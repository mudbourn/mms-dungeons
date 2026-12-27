package info.mudbourn.mmsdungeons.expedition;

import info.mudbourn.mmsdungeons.mixin.features.ChunkMapAccessor;
import info.mudbourn.mmsdungeons.mixin.features.EntityManagerAccessor;
import info.mudbourn.mmsdungeons.mixin.features.EntityStorageAccessor;
import info.mudbourn.mmsdungeons.mixin.features.SectionStorageAccessor;
import info.mudbourn.mmsdungeons.mixin.features.ServerLevelAccessor;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.storage.SimpleRegionStorage;

final class PlotDeletion {

    private static final int BATCH = 256;
    private static final int ANCHOR_RADIUS = 2;
    private static final int VIEW_MARGIN = 2;

    private static final Set<Integer> WRITING = new HashSet<>();

    private PlotDeletion() {
    }

    static List<Long> covered(
        ServerLevel level,
        int plot,
        List<Long> structure
    ) {
        ChunkPos origin = ChunkPos.containing(ExpeditionPlots.origin(plot));
        int minX = origin.x();
        int maxX = origin.x();
        int minZ = origin.z();
        int maxZ = origin.z();

        for (long packed : structure) {
            ChunkPos chunk = ChunkPos.unpack(packed);
            minX = Math.min(
                minX,
                chunk.x()
            );
            maxX = Math.max(
                maxX,
                chunk.x()
            );
            minZ = Math.min(
                minZ,
                chunk.z()
            );
            maxZ = Math.max(
                maxZ,
                chunk.z()
            );
        }

        int reach = level.getServer().getPlayerList().getViewDistance() + VIEW_MARGIN;
        int slot = ExpeditionPlots.SLOT_CHUNKS / 2;
        Set<Long> chunks = new LinkedHashSet<>(structure);

        for (int x = Math.max(minX - reach, origin.x() - slot); x < Math.min(maxX + reach + 1, origin.x() + slot); x++) {
            for (int z = minZ - reach; z <= maxZ + reach; z++) {
                chunks.add(ChunkPos.pack(
                    x,
                    z
                ));
            }
        }

        BlockPos anchor = ExpeditionPlots.anchor(plot);
        ChunkPos.rangeClosed(
            ChunkPos.containing(anchor),
            ANCHOR_RADIUS
        ).forEach(chunk -> chunks.add(chunk.pack()));

        return new ArrayList<>(chunks);
    }

    static void clear() {
        WRITING.clear();
    }

    static void tick(
        ServerLevel level,
        ExpeditionData data
    ) {
        for (ExpeditionData.Deletion deletion : data.deletions()) {
            if (WRITING.contains(deletion.plot)) {
                continue;
            }

            List<Long> batch = deletion.chunks.stream()
                .filter(chunk -> unloaded(
                    level,
                    chunk
                ))
                .limit(BATCH)
                .toList();

            if (batch.isEmpty()) {
                continue;
            }

            WRITING.add(deletion.plot);

            CompletableFuture.allOf(batch.stream()
                .map(chunk -> delete(
                    level,
                    ChunkPos.unpack(chunk)
                ))
                .toArray(CompletableFuture[]::new))
                .whenCompleteAsync(
                    (done, error) -> {
                        WRITING.remove(deletion.plot);

                        if (error == null) {
                            data.deleted(
                                deletion,
                                batch
                            );
                        }
                    },
                    level.getServer()
                );
        }
    }

    private static boolean unloaded(
        ServerLevel level,
        long chunk
    ) {
        ChunkMapAccessor map = (ChunkMapAccessor) level.getChunkSource().chunkMap;
        EntityManagerAccessor entities = (EntityManagerAccessor) ((ServerLevelAccessor) level).mmsDungeons$entityManager();

        return level.getChunkSource().chunkMap.getUpdatingChunkIfPresent(chunk) == null
            && map.mmsDungeons$visibleChunk(chunk) == null
            && !map.mmsDungeons$pendingUnloads().containsKey(chunk)
            && !entities.mmsDungeons$chunkLoadStatuses().containsKey(chunk);
    }

    private static CompletableFuture<Void> delete(
        ServerLevel level,
        ChunkPos chunk
    ) {
        EntityManagerAccessor entities = (EntityManagerAccessor) ((ServerLevelAccessor) level).mmsDungeons$entityManager();
        SimpleRegionStorage entityStorage = ((EntityStorageAccessor) entities.mmsDungeons$permanentStorage()).mmsDungeons$regionStorage();
        SimpleRegionStorage poiStorage = ((SectionStorageAccessor) level.getPoiManager()).mmsDungeons$regionStorage();

        return CompletableFuture.allOf(
            level.getChunkSource().chunkMap.write(
                chunk,
                (CompoundTag) null
            ),
            entityStorage.write(
                chunk,
                (CompoundTag) null
            ),
            poiStorage.write(
                chunk,
                (CompoundTag) null
            )
        );
    }
}
