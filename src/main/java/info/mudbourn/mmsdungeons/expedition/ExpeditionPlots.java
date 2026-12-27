package info.mudbourn.mmsdungeons.expedition;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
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
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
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
    private static final int EDGE_VALUES = 6;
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

        if (!level.getBlockState(anchor).is(BlockInit.DUNGEON_PORTAL)) {
            level.setBlock(
                anchor,
                BlockInit.DUNGEON_PORTAL.defaultBlockState(),
                Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE
            );
        }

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
        ServerLevel level,
        int index,
        DungeonPortalEntity entity
    ) {
        Set<ChunkPos> chunks = new HashSet<>();

        chunks.add(ChunkPos.containing(origin(index)));

        if (entity.isDungeonStructureGenerated()) {
            List<Integer> edges = entity.getDungeonEdgeList();

            for (int start = 0; start + EDGE_VALUES <= edges.size(); start += EDGE_VALUES) {
                cover(
                    chunks,
                    edges.get(start),
                    edges.get(start + 2),
                    edges.get(start + 3),
                    edges.get(start + 5)
                );
            }
        } else {
            for (BoundingBox box : pieceBoxes(
                level,
                index,
                entity.getDungeon()
            )) {
                cover(
                    chunks,
                    box.minX(),
                    box.minZ(),
                    box.maxX(),
                    box.maxZ()
                );
            }
        }

        return chunks;
    }

    private static void cover(
        Set<ChunkPos> chunks,
        int minX,
        int minZ,
        int maxX,
        int maxZ
    ) {
        for (int x = SectionPos.blockToSectionCoord(minX - CHUNK_MARGIN); x <= SectionPos.blockToSectionCoord(maxX + CHUNK_MARGIN); x++) {
            for (int z = SectionPos.blockToSectionCoord(minZ - CHUNK_MARGIN); z <= SectionPos.blockToSectionCoord(maxZ + CHUNK_MARGIN); z++) {
                chunks.add(new ChunkPos(
                    x,
                    z
                ));
            }
        }
    }

    private static List<BoundingBox> pieceBoxes(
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
                .map(StructurePiece::getBoundingBox)
                .toList())
            .orElse(List.of());
    }
}
