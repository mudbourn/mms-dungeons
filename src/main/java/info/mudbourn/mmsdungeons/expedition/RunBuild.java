package info.mudbourn.mmsdungeons.expedition;

import info.mudbourn.mmsdungeons.MmsDungeons;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import net.dungeonz.block.DungeonGateBlock;
import net.dungeonz.block.entity.DungeonGateEntity;
import net.dungeonz.block.entity.DungeonPortalEntity;
import net.dungeonz.block.entity.DungeonSpawnerEntity;
import net.dungeonz.dungeon.Dungeon;
import net.dungeonz.init.BlockInit;
import net.dungeonz.util.InventoryHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.pools.SinglePoolElement;
import net.minecraft.world.phys.AABB;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

final class RunBuild {

    private static final Logger LOG = LoggerFactory.getLogger(MmsDungeons.MOD_ID);
    private static final String BOSS_PIECE = "boss";
    private static final long TICK_TARGET = TimeUnit.MILLISECONDS.toNanos(40);
    private static final long LEAST_BUDGET = TimeUnit.MILLISECONDS.toNanos(5);
    private static final long MOST_BUDGET = TimeUnit.MILLISECONDS.toNanos(30);
    private static final int LOAD_TIMEOUT_TICKS = 1200;
    private static final int LARGEST_POCKET = 24;
    private static final float LOADED = 0.25F;
    private static final float PLACED = 0.6F;
    private static final float OPENED = 0.7F;
    private static final float FILLED = 0.9F;
    private static final int KEEP = -1;
    private static final int CLEAR = 0;

    private static final List<RunBuild> BUILDS = new ArrayList<>();

    private static long tickStart;

    private final ServerLevel level;
    private final ExpeditionData.Run run;
    private final Dungeon dungeon;
    private final DungeonPortalEntity entity;
    private final CompletableFuture<List<PoolElementStructurePiece>> assembly;

    private final Deque<Runnable> steps = new ArrayDeque<>();
    private final Map<BlockPos, Marker> markers = new LinkedHashMap<>();
    private final Map<BlockPos, Integer> spawners = new HashMap<>();
    private final List<BlockPos> chests = new ArrayList<>();
    private final Set<BoundingBox> lootRooms = new LinkedHashSet<>();
    private final List<BlockPos> exits = new ArrayList<>();
    private final List<BlockPos> gates = new ArrayList<>();
    private final List<BlockPos> powered = new ArrayList<>();

    private Set<ChunkPos> chunks = Set.of();
    private boolean loaded;
    private int age;
    private int loadedChunks;
    private int stageSteps = 1;
    private float stageStart;
    private float stageEnd = LOADED;

    private record Marker(
        int id,
        BoundingBox room
    ) {
    }

    private RunBuild(
        ServerLevel level,
        ExpeditionData.Run run,
        Dungeon dungeon,
        DungeonPortalEntity entity
    ) {
        this.level = level;
        this.run = run;
        this.dungeon = dungeon;
        this.entity = entity;
        this.assembly = ExpeditionPlots.assemble(
            level,
            run.plot,
            dungeon
        );
    }

    static void start(
        ServerLevel level,
        ExpeditionData.Run run,
        Dungeon dungeon,
        DungeonPortalEntity entity
    ) {
        BUILDS.add(new RunBuild(
            level,
            run,
            dungeon,
            entity
        ));
    }

    static void tickStarted() {
        tickStart = System.nanoTime();
    }

    static void tick() {
        for (RunBuild build : List.copyOf(BUILDS)) {
            build.keepLoaded();
        }

        long now = System.nanoTime();
        long deadline = now + Math.clamp(
            TICK_TARGET - (now - tickStart),
            LEAST_BUDGET,
            MOST_BUDGET
        );
        boolean worked = true;

        while (worked) {
            worked = false;

            for (RunBuild build : List.copyOf(BUILDS)) {
                if (System.nanoTime() >= deadline) {
                    return;
                }

                worked |= build.step();
            }
        }
    }

    static void finishOpened() {
        for (RunBuild build : List.copyOf(BUILDS)) {
            while (build.run.ready && build.step()) {
            }
        }
    }

    static void clear() {
        BUILDS.clear();
    }

    static float progress(ExpeditionData.Run run) {
        for (RunBuild build : BUILDS) {
            if (build.run == run) {
                return build.progress();
            }
        }

        return run.ready ? FILLED : 0.0F;
    }

    static boolean placing(ExpeditionData.Run run) {
        return BUILDS.stream().anyMatch(build -> build.run == run && build.loaded);
    }

    static boolean finished(ExpeditionData.Run run) {
        return BUILDS.stream().noneMatch(build -> build.run == run);
    }

    private float progress() {
        float done = loaded
            ? 1.0F - (float) steps.size() / stageSteps
            : (float) loadedChunks / Math.max(
                1,
                chunks.size()
            );

        return stageStart + (stageEnd - stageStart) * done;
    }

    private boolean alive() {
        return Expeditions.data() != null && Expeditions.data().run(run.id) == run;
    }

    private void fail() {
        ExpeditionEntry.fail(
            level.getServer(),
            run,
            Expeditions.text("problem.failed")
        );
    }

    // Chunks

    private void keepLoaded() {
        if (!alive()) {
            BUILDS.remove(this);

            return;
        }

        if (chunks.isEmpty()) {
            plan();

            return;
        }

        age++;

        if (age % ChunkLoads.TICKET_REFRESH_TICKS == 0) {
            ChunkLoads.ticket(
                level,
                chunks
            );
        }

        if (loaded) {
            return;
        }

        loadedChunks = (int) chunks.stream()
            .filter(chunk -> ChunkLoads.loaded(
                level,
                chunk
            ))
            .count();

        if (loadedChunks == chunks.size()) {
            loaded = true;
            queuePieces();
        } else if (age >= LOAD_TIMEOUT_TICKS) {
            fail();
        }
    }

    private void plan() {
        if (!assembly.isDone()) {
            return;
        }

        if (assembly.isCompletedExceptionally() || assembly.join().isEmpty()) {
            LOG.error(
                "No layout for dungeon {}",
                run.dungeon,
                assembly.isCompletedExceptionally() ? assembly.exceptionNow() : null
            );

            fail();

            return;
        }

        chunks = ExpeditionPlots.chunks(
            run.plot,
            assembly.join()
        );

        run.rooms.clear();
        run.bossRooms.clear();

        for (PoolElementStructurePiece piece : assembly.join()) {
            run.rooms.add(piece.getBoundingBox());

            if (piece.getElement() instanceof SinglePoolElement element && element.getTemplateLocation().getPath().contains(BOSS_PIECE)) {
                run.bossRooms.add(piece.getBoundingBox());
            }
        }

        ExpeditionEntry.record(
            level.getServer(),
            run,
            chunks
        );

        ChunkLoads.ticket(
            level,
            chunks
        );
    }

    // Steps

    private boolean step() {
        if (!loaded || !alive()) {
            return false;
        }

        Runnable step = steps.poll();

        if (step == null) {
            BUILDS.remove(this);

            return false;
        }

        try {
            step.run();
        } catch (RuntimeException exception) {
            LOG.error(
                "Failed to build dungeon {}",
                run.dungeon,
                exception
            );

            if (!run.ready) {
                fail();
            }
        }

        return true;
    }

    private void queue(
        List<Runnable> added,
        float end
    ) {
        steps.addAll(added);

        stageSteps = Math.max(
            1,
            steps.size()
        );
        stageStart = stageEnd;
        stageEnd = end;
    }

    // Blocks

    private void queuePieces() {
        List<Runnable> placing = new ArrayList<>();

        for (PoolElementStructurePiece piece : assembly.join()) {
            BoundingBox box = piece.getBoundingBox();

            for (BoundingBox column : columns(box)) {
                placing.add(() -> place(
                    piece,
                    column
                ));
            }

            placing.add(() -> close(box));
        }

        placing.add(this::queueBlocks);

        queue(
            placing,
            PLACED
        );
    }

    private static List<BoundingBox> columns(BoundingBox box) {
        List<BoundingBox> columns = new ArrayList<>();

        for (int x = SectionPos.blockToSectionCoord(box.minX()); x <= SectionPos.blockToSectionCoord(box.maxX()); x++) {
            for (int z = SectionPos.blockToSectionCoord(box.minZ()); z <= SectionPos.blockToSectionCoord(box.maxZ()); z++) {
                columns.add(new BoundingBox(
                    Math.max(
                        box.minX(),
                        SectionPos.sectionToBlockCoord(x)
                    ),
                    box.minY(),
                    Math.max(
                        box.minZ(),
                        SectionPos.sectionToBlockCoord(z)
                    ),
                    Math.min(
                        box.maxX(),
                        SectionPos.sectionToBlockCoord(
                            x,
                            SectionPos.SECTION_MAX_INDEX
                        )
                    ),
                    box.maxY(),
                    Math.min(
                        box.maxZ(),
                        SectionPos.sectionToBlockCoord(
                            z,
                            SectionPos.SECTION_MAX_INDEX
                        )
                    )
                ));
            }
        }

        return columns;
    }

    private void place(
        PoolElementStructurePiece piece,
        BoundingBox column
    ) {
        piece.place(
            level,
            level.structureManager(),
            level.getChunkSource().getGenerator(),
            level.getRandom(),
            column,
            ExpeditionPlots.origin(run.plot),
            false
        );

        for (BlockPos pos : BlockPos.betweenClosed(
            column.minX(),
            column.minY(),
            column.minZ(),
            column.maxX(),
            column.maxY(),
            column.maxZ()
        )) {
            BlockState state = level.getBlockState(pos);

            if (!state.isAir()) {
                file(
                    pos.immutable(),
                    state,
                    piece.getBoundingBox()
                );
            }
        }
    }

    private void file(
        BlockPos pos,
        BlockState state,
        BoundingBox room
    ) {
        int id = BuiltInRegistries.BLOCK.getId(state.getBlock());

        if (dungeon.containsBlockId(id)) {
            markers.put(
                pos,
                new Marker(
                    id,
                    room
                )
            );
        } else if (dungeon.getBossBlockId() == id) {
            entity.setBossBlockPos(pos);
        } else if (state.is(Blocks.CHEST) || state.is(Blocks.BARREL) || state.is(Blocks.TRAPPED_CHEST)) {
            chests.add(pos);
            lootRooms.add(room);
        } else if (dungeon.getExitBlockId() == id) {
            exits.add(pos);
        } else if (dungeon.getBossLootBlockId() == id) {
            entity.setBossLootBlockPos(pos);
            lootRooms.add(room);
        } else if (level.getBlockEntity(pos) instanceof DungeonSpawnerEntity spawner) {
            spawners.put(
                pos,
                spawner.getLogic().getEntityId()
            );
        } else if (state.is(BlockInit.DUNGEON_GATE)) {
            gates.add(pos);
            fileGate(
                pos,
                room
            );
        } else if (state.hasProperty(BlockStateProperties.POWERED) && !state.is(Blocks.OBSERVER)) {
            powered.add(pos);
        }
    }

    private void fileGate(
        BlockPos pos,
        BoundingBox room
    ) {
        if (level.getBlockEntity(pos) instanceof DungeonGateEntity gate && gate.getUnlockItem() == null) {
            gate.addDungeonEdge(
                room.minX(),
                room.minY(),
                room.minZ()
            );

            gate.addDungeonEdge(
                room.maxX(),
                room.maxY(),
                room.maxZ()
            );

            gate.setChanged();
        }
    }

    private void close(BoundingBox box) {
        entity.addDungeonEdge(
            box.minX(),
            box.minY(),
            box.minZ()
        );

        entity.addDungeonEdge(
            box.maxX(),
            box.maxY(),
            box.maxZ()
        );

        for (Entity left : level.getEntities(
            null,
            AABB.of(box)
        )) {
            if (left instanceof LivingEntity || left instanceof ItemEntity || left instanceof Projectile) {
                left.discard();
            }
        }
    }

    private void queueBlocks() {
        entity.setExitPosList(exits);

        entity.setDifficulty(run.difficulty);

        entity.setDungeonStructureGenerated();

        entity.setChanged();

        List<Runnable> changes = new ArrayList<>();

        markers.forEach((pos, marker) -> changes.add(() -> replace(
            pos,
            marker.id()
        )));

        changes.add(() -> replace(
            entity.getBossBlockPos(),
            dungeon.getBossBlockId()
        ));

        exits.forEach(pos -> changes.add(() -> set(
            pos,
            dungeon.getExitBlockId()
        )));

        gates.forEach(pos -> changes.add(() -> openGate(pos)));

        if (dungeon.getBossLootBlockId() != KEEP) {
            changes.add(() -> set(
                entity.getBossLootBlockPos(),
                dungeon.getBossLootBlockId()
            ));
        }

        spawners.forEach((pos, id) -> changes.add(() -> readySpawner(
            pos,
            id
        )));

        powered.forEach(pos -> changes.add(() -> power(pos)));

        List<String> tables = dungeon.getDifficultyLootTableIdMap().getOrDefault(
            run.difficulty,
            List.of()
        );

        if (!tables.isEmpty()) {
            chests.forEach(pos -> changes.add(() -> InventoryHelper.fillInventoryWithLoot(
                level.getServer(),
                level,
                pos,
                tables.get(level.getRandom().nextInt(tables.size()))
            )));
        }

        changes.add(this::open);

        queue(
            changes,
            OPENED
        );
    }

    private void replace(
        BlockPos pos,
        int id
    ) {
        int replacement = dungeon.getBlockIdBlockReplacementMap().getOrDefault(
            id,
            KEEP
        );

        if (replacement == CLEAR) {
            level.removeBlock(
                pos,
                false
            );
        } else if (replacement != KEEP) {
            setDefault(
                pos,
                replacement
            );
        }
    }

    private void set(
        BlockPos pos,
        int id
    ) {
        int replacement = dungeon.getBlockIdBlockReplacementMap().getOrDefault(
            id,
            KEEP
        );

        setDefault(
            pos,
            replacement == KEEP ? id : replacement
        );
    }

    private void setDefault(
        BlockPos pos,
        int id
    ) {
        level.setBlockAndUpdate(
            pos,
            BuiltInRegistries.BLOCK.byId(id).defaultBlockState()
        );
    }

    private void openGate(BlockPos pos) {
        BlockState state = level.getBlockState(pos);

        if (state.is(BlockInit.DUNGEON_GATE)) {
            level.setBlockAndUpdate(
                pos,
                state.setValue(
                    DungeonGateBlock.ENABLED,
                    true
                )
            );
        }
    }

    private void readySpawner(
        BlockPos pos,
        int id
    ) {
        if (level.getBlockEntity(pos) instanceof DungeonSpawnerEntity spawner) {
            spawner.getLogic().setDungeonInfo(
                dungeon,
                run.difficulty,
                dungeon.getSpawnerEntityIdMap().getOrDefault(
                    id,
                    0
                ),
                MobSets.spawner(
                    run,
                    BuiltInRegistries.ENTITY_TYPE.byId(id)
                )
            );

            spawner.setChanged();
        }
    }

    private void power(BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        Block block = state.getBlock();

        level.updateNeighborsAt(
            pos,
            block
        );

        if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            level.updateNeighborsAt(
                pos.relative(state.getValue(BlockStateProperties.HORIZONTAL_FACING).getOpposite()),
                block
            );
        }
    }

    // Opening and mobs

    private void open() {
        if (ExpeditionEntry.open(
            level,
            run,
            dungeon,
            entity
        )) {
            RunScoring.countRooms(
                run,
                lootRooms
            );

            queueMobs();
        }
    }

    private void queueMobs() {
        List<Runnable> spawning = new ArrayList<>();
        boolean barrels = chests.stream().noneMatch(pos -> RunSpawns.isChest(level.getBlockState(pos)));

        for (BlockPos pos : chests) {
            spawning.add(() -> {
                if (barrels) {
                    RunSpawns.barrelToChest(
                        level,
                        pos
                    );
                }

                RunScoring.countLoot(
                    run,
                    level,
                    pos
                );

                RunSpawns.placeMimic(
                    level,
                    pos,
                    dungeon,
                    run
                );

                RunScoring.countChest(
                    run,
                    level,
                    pos
                );
            });
        }

        spawns().forEach(spawn -> spawning.add(() -> RunSpawns.spawnMob(
            level,
            run,
            dungeon,
            spawn
        )));

        queue(
            spawning,
            FILLED
        );
    }

    private List<RunPacks.Spawn> spawns() {
        List<RunPacks.Marker> places = new ArrayList<>();
        List<BoundingBox> bossPieces = bossPieces();

        markers.forEach((pos, marker) -> {
            List<EntityType<?>> types = dungeon.getBlockIdEntityMap().getOrDefault(
                marker.id(),
                List.of()
            );
            float chance = dungeon.getBlockIdEntitySpawnChanceMap()
                .getOrDefault(
                    marker.id(),
                    new HashMap<>()
                )
                .getOrDefault(
                    run.difficulty,
                    0.0F
                );

            if (!types.isEmpty() && chance > 0.0F && !sealed(pos)) {
                places.add(new RunPacks.Marker(
                    pos,
                    bossPieces.contains(marker.room()) ? bossPieces.getFirst() : marker.room(),
                    types.get(level.getRandom().nextInt(types.size()))
                ));
            }
        });

        return RunPacks.plan(
            run,
            places,
            assembly.join().getFirst().getBoundingBox(),
            entity.getBossBlockPos(),
            level.getRandom()
        );
    }

    private List<BoundingBox> bossPieces() {
        BlockPos boss = entity.getBossBlockPos();

        return run.bossRooms.stream()
            .sorted(Comparator.comparing(box -> !box.isInside(boss)))
            .toList();
    }

    private boolean sealed(BlockPos marker) {
        Set<BlockPos> pocket = new HashSet<>(Set.of(marker));
        Deque<BlockPos> open = new ArrayDeque<>(pocket);

        while (!open.isEmpty()) {
            BlockPos pos = open.poll();

            for (Direction side : Direction.values()) {
                BlockPos next = pos.relative(side);

                if (pocket.contains(next) || level.getBlockState(next).isCollisionShapeFullBlock(
                    level,
                    next
                )) {
                    continue;
                }

                if (pocket.size() == LARGEST_POCKET) {
                    return false;
                }

                pocket.add(next);
                open.add(next);
            }
        }

        return true;
    }
}
