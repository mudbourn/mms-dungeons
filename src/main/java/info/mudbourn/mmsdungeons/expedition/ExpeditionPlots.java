package info.mudbourn.mmsdungeons.expedition;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.dungeonz.DungeonzMain;
import net.dungeonz.block.entity.DungeonPortalEntity;
import net.dungeonz.dungeon.Dungeon;
import net.dungeonz.init.BlockInit;
import net.dungeonz.init.DimensionInit;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Util;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.pools.JigsawPlacement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.pools.alias.PoolAliasLookup;
import net.minecraft.world.level.levelgen.structure.structures.JigsawStructure;

final class ExpeditionPlots {

    private static final int SPACING = 72;
    private static final int ROW_Z = 2000;
    private static final int ORIGIN_SCALE = 16;
    private static final int ORIGIN_Y = 100;
    private static final int CHUNK_MARGIN = 16;
    private static final int SLOT = SPACING * ORIGIN_SCALE;
    static final int SLOT_CHUNKS = SectionPos.blockToSectionCoord(SLOT);
    private static final int JIGSAW_DEPTH = 64;
    private static final int JIGSAW_REACH = 512;

    private ExpeditionPlots() {
    }

    static ServerLevel level(MinecraftServer server) {
        return server.getLevel(DimensionInit.DUNGEON_WORLD);
    }

    static BlockPos anchor(int index) {
        return new BlockPos(
            SPACING * index,
            0,
            ROW_Z
        );
    }

    static BlockPos origin(int index) {
        BlockPos anchor = anchor(index);

        return new BlockPos(
            anchor.getX() * ORIGIN_SCALE,
            ORIGIN_Y,
            anchor.getZ() * ORIGIN_SCALE
        );
    }

    static AABB bounds(int index) {
        BlockPos origin = origin(index);
        int reach = SLOT / 2;

        return new AABB(
            origin.getX() - reach,
            Double.NEGATIVE_INFINITY,
            origin.getZ() - reach,
            origin.getX() + reach - 1,
            Double.POSITIVE_INFINITY,
            origin.getZ() + reach - 1
        );
    }

    static int indexCovering(BlockPos pos) {
        boolean plotSide = pos.getZ() > ROW_Z * ORIGIN_SCALE / 2;

        return plotSide ? Math.floorDiv(pos.getX() + SLOT / 2, SLOT) : 0;
    }

    static int indexAt(BlockPos pos) {
        boolean onRow = pos.getY() == 0 && pos.getZ() == ROW_Z && pos.getX() % SPACING == 0;

        return onRow ? pos.getX() / SPACING : 0;
    }

    static boolean loaded(
        ServerLevel level,
        int index
    ) {
        BlockPos anchor = anchor(index);

        return level.getChunkSource().getChunkNow(
            SectionPos.blockToSectionCoord(anchor.getX()),
            SectionPos.blockToSectionCoord(anchor.getZ())
        ) != null;
    }

    static DungeonPortalEntity entity(
        ServerLevel level,
        int index
    ) {
        BlockPos anchor = anchor(index);
        LevelChunk chunk = level.getChunkSource().getChunkNow(
            SectionPos.blockToSectionCoord(anchor.getX()),
            SectionPos.blockToSectionCoord(anchor.getZ())
        );

        return chunk != null && chunk.getBlockEntity(anchor) instanceof DungeonPortalEntity entity ? entity : null;
    }

    static DungeonPortalEntity place(
        ServerLevel level,
        int index,
        Dungeon dungeon
    ) {
        BlockPos anchor = anchor(index);

        level.setChunkForced(
            SectionPos.blockToSectionCoord(anchor.getX()),
            SectionPos.blockToSectionCoord(anchor.getZ()),
            true
        );

        level.removeBlock(
            anchor,
            false
        );

        level.setBlock(
            anchor,
            BlockInit.DUNGEON_PORTAL.defaultBlockState(),
            Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE
        );

        if (!(level.getBlockEntity(anchor) instanceof DungeonPortalEntity entity)) {
            return null;
        }

        entity.setDungeonType(dungeon.getDungeonTypeId());

        entity.setMinGroupSize(ExpeditionEntry.minGroupSize(dungeon));

        entity.setMaxGroupSize(dungeon.getMaxGroupSize());

        entity.setChanged();

        return entity;
    }

    static void release(
        ServerLevel level,
        int index
    ) {
        BlockPos anchor = anchor(index);

        level.setChunkForced(
            SectionPos.blockToSectionCoord(anchor.getX()),
            SectionPos.blockToSectionCoord(anchor.getZ()),
            false
        );
    }

    static Set<ChunkPos> chunks(
        int index,
        List<PoolElementStructurePiece> pieces
    ) {
        Set<ChunkPos> chunks = new HashSet<>();

        chunks.add(ChunkPos.containing(origin(index)));

        for (PoolElementStructurePiece piece : pieces) {
            cover(
                chunks,
                piece.getBoundingBox()
            );
        }

        return chunks;
    }

    private static void cover(
        Set<ChunkPos> chunks,
        BoundingBox box
    ) {
        for (int x = SectionPos.blockToSectionCoord(box.minX() - CHUNK_MARGIN); x <= SectionPos.blockToSectionCoord(box.maxX() + CHUNK_MARGIN); x++) {
            for (int z = SectionPos.blockToSectionCoord(box.minZ() - CHUNK_MARGIN); z <= SectionPos.blockToSectionCoord(box.maxZ() + CHUNK_MARGIN); z++) {
                chunks.add(new ChunkPos(
                    x,
                    z
                ));
            }
        }
    }

    static CompletableFuture<List<PoolElementStructurePiece>> assemble(
        ServerLevel level,
        int index,
        Dungeon dungeon
    ) {
        return CompletableFuture.supplyAsync(
            () -> pieces(
                level,
                index,
                dungeon
            ),
            Util.backgroundExecutor()
        );
    }

    private static List<PoolElementStructurePiece> pieces(
        ServerLevel level,
        int index,
        Dungeon dungeon
    ) {
        var pool = level.registryAccess()
            .lookupOrThrow(Registries.TEMPLATE_POOL)
            .get(ResourceKey.<StructureTemplatePool>create(
                Registries.TEMPLATE_POOL,
                dungeon.getStructurePoolId()
            ));

        if (pool.isEmpty()) {
            return List.of();
        }

        var generator = level.getChunkSource().getGenerator();
        var random = level.getChunkSource().randomState();
        BlockPos origin = origin(index);
        Structure.GenerationContext context = new Structure.GenerationContext(
            level.registryAccess(),
            generator,
            generator.getBiomeSource(),
            random.createClimateSampler(SamplerContext.EMPTY_UNCACHED),
            random,
            level.getStructureTemplateManager(),
            level.getSeed(),
            ChunkPos.containing(origin),
            level,
            biome -> true
        );

        return JigsawPlacement.addPieces(
            context,
            pool.get(),
            Optional.of(DungeonzMain.identifierOf("spawn")),
            JIGSAW_DEPTH,
            origin,
            false,
            Optional.empty(),
            new JigsawStructure.MaxDistance(JIGSAW_REACH),
            PoolAliasLookup.EMPTY,
            JigsawStructure.DEFAULT_DIMENSION_PADDING,
            JigsawStructure.DEFAULT_LIQUID_SETTINGS
        )
            .map(stub -> stub.getPiecesBuilder()
                .build()
                .pieces()
                .stream()
                .filter(piece -> piece instanceof PoolElementStructurePiece)
                .map(PoolElementStructurePiece.class::cast)
                .toList())
            .orElse(List.of());
    }
}
