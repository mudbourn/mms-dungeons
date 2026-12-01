package info.mudbourn.mmsdungeons.dungeon.rigs;

import info.mudbourn.mmsdungeons.dungeon.DungeonDimension;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

// Builds, saves and records rigs one after another in the command's level, one step of work for each server tick.
public final class RigBuilder {

    private static final int LOAD_RADIUS = 8;
    private static final int ATTEMPTS = 5;
    private static final int REROLL = 1000;

    private static volatile RigBuilder active;

    @FunctionalInterface
    private interface Step {

        void run() throws IOException;
    }

    private final CommandSourceStack source;
    private final MinecraftServer server;
    private final ServerLevel level;
    private final RigLayer layer;
    private final int count;
    private final long seed;
    private final Map<Integer, FloorCatalog> catalogs = new HashMap<>();
    private final Map<Integer, FloorCoverage> coverages = new HashMap<>();
    private final Deque<Step> steps = new ArrayDeque<>();
    private int failed;
    private int done;
    private int index;
    private BlockPos origin;
    private ChunkPos center;
    private List<BoundingBox> boxes;
    private boolean[] inside;
    private Path folder;

    private RigBuilder(CommandSourceStack source, RigLayer layer, int count, long seed) {
        this.source = source;
        this.server = source.getServer();
        this.level = source.getLevel();
        this.layer = layer;
        this.count = count;
        this.seed = seed;
    }

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            RigBuilder builder = active;
            if (builder != null) {
                builder.tick();
            }
        });
    }

    public static void start(CommandSourceStack source, RigLayer layer, int count, long seed) {
        if (DungeonDimension.isDungeon(source.getLevel())) {
            source.sendFailure(Component.literal("Rigs are built in another dimension, not the dungeon."));
            return;
        }
        if (active != null) {
            source.sendFailure(Component.literal("A rig build is already running."));
            return;
        }
        RigBuilder builder = new RigBuilder(source, layer, count, seed);
        active = builder;
        builder.next(0);
    }

    private void tick() {
        Step step = steps.poll();
        if (step == null) {
            return;
        }
        level.getChunkSource().addTicketWithRadius(TicketType.PORTAL, center, LOAD_RADIUS);
        try {
            step.run();
        } catch (Exception e) {
            steps.clear();
            failed++;
            source.sendFailure(Component.literal("Rig " + layer.id() + "/r" + index + " failed: " + e));
        }
        if (steps.isEmpty()) {
            level.getChunkSource().removeTicketWithRadius(TicketType.PORTAL, center, LOAD_RADIUS);
            next(done + 1);
        }
    }

    private void next(int next) {
        done = next;
        if (done == count) {
            active = null;
            String summary = "Done. " + failed + " failed. " + uncoveredSummary()
                + " Restart the server for new rigs to take effect.";
            source.sendSuccess(() -> Component.literal(summary), false);
            return;
        }
        index = RigFiles.nextIndex(server, layer);
        long rigSeed = seed + done;
        Archetype archetype = Archetype.of(rigSeed);
        List<RigFloor> floors;
        try {
            floors = plan(rigSeed, archetype);
        } catch (Exception e) {
            failed++;
            source.sendFailure(Component.literal("Rig " + layer.id() + "/r" + index + " failed: " + e.getMessage()));
            next(done + 1);
            return;
        }
        origin = RigPlacer.origin(index);
        center = ChunkPos.containing(origin.offset(FloorSlots.SIZE / 2, 0, FloorSlots.SIZE / 2));
        level.getChunkSource()
            .addTicketAndLoadWithRadius(TicketType.PORTAL, center, LOAD_RADIUS)
            .whenCompleteAsync((result, error) -> {
                if (error != null) {
                    failed++;
                    source.sendFailure(Component.literal("Rig " + layer.id() + "/r" + index + " failed: " + error));
                    level.getChunkSource().removeTicketWithRadius(TicketType.PORTAL, center, LOAD_RADIUS);
                    next(done + 1);
                    return;
                }
                queueSteps(rigSeed, archetype, floors);
            }, server);
    }

    private List<RigFloor> plan(long rigSeed, Archetype archetype) throws IOException {
        List<RigFloor> floors = new ArrayList<>();
        Map<Integer, Set<Identifier>> held = new HashMap<>();
        for (int f = 0; f < layer.floors(); f++) {
            int tier = layer.tier(f);
            RigFloor floor = null;
            for (int attempt = 0; attempt < ATTEMPTS && (floor == null || !floor.walled().isEmpty()); attempt++) {
                long floorSeed = rigSeed * 8 + f + (long) REROLL * attempt;
                RigFloor tried = layoutFloor(f, floorSeed, archetype, held.getOrDefault(tier, Set.of()));
                if (tried != null && (floor == null || tried.walled().size() < floor.walled().size())) {
                    floor = tried;
                }
            }
            if (floor == null) {
                throw new IllegalStateException(
                    "floor " + f + " has an unconnected stairwell after " + ATTEMPTS + " tries"
                );
            }
            floors.add(floor);
            held.computeIfAbsent(tier, key -> new HashSet<>()).addAll(floor.keptIds());
        }
        return floors;
    }

    private RigFloor layoutFloor(
        int f,
        long floorSeed,
        Archetype archetype,
        Set<Identifier> held
    ) throws IOException {
        int tier = layer.tier(f);
        boolean ground = f == 0;
        FloorCatalog catalog = catalog(tier);
        FloorCoverage coverage = coverage(tier);
        boolean top = f == layer.floors() - 1
            && layer.spare() >= RigPlacer.EXTRA
            && coverage.uncovered().stream().anyMatch(id -> id.getPath().endsWith(FloorLayout.TOP_ONLY));
        Set<Identifier> covered = new HashSet<>(coverage.covered());
        covered.addAll(held);
        FloorLayout layout = new FloorLayout(
            catalog,
            RandomSource.create(floorSeed),
            covered,
            top,
            FloorSlots.entries(ground),
            ground,
            archetype
        );
        List<FloorPiece> pieces = layout.build();
        boolean[] kept = FloorPruner.prune(pieces);
        if (!RigFloor.unconnected(pieces, kept, FloorSlots.required(ground)).isEmpty()) {
            return null;
        }
        List<FloorSlots.Entry> walled = ground
            ? List.of()
            : RigFloor.unconnected(pieces, kept, FloorSlots.landingEntries());
        List<FloorSlots.Entry> walledCore = ground
            ? RigFloor.unconnected(pieces, kept, FloorSlots.coreEntries())
            : List.of();
        return new RigFloor(
            tier,
            floorSeed,
            top,
            catalog,
            pieces,
            kept,
            FloorPruner.openings(pieces, kept),
            walled,
            walledCore
        );
    }

    private void queueSteps(long rigSeed, Archetype archetype, List<RigFloor> floors) {
        int height = RigPlacer.height(layer, floors.get(floors.size() - 1).top());
        for (int x = 0; x < RigPlacer.TILES; x++) {
            for (int z = 0; z < RigPlacer.TILES; z++) {
                int tileX = x;
                int tileZ = z;
                steps.add(() -> RigPlacer.clearColumn(level, origin, height, tileX, tileZ));
            }
        }
        for (int f = 0; f < floors.size(); f++) {
            RigFloor floor = floors.get(f);
            BlockPos floorOrigin = origin.above(f * FloorSlots.HEIGHT);
            steps.add(() -> {
                RigPlacer.placeFloor(
                    level,
                    floor.catalog(),
                    floor.pieces(),
                    floor.kept(),
                    floorOrigin,
                    RandomSource.create(floor.seed())
                );
                RigPlacer.resolveJoins(level, floorOrigin, FloorPruner.joins(floor.pieces(), floor.kept()));
            });
        }
        steps.add(() -> {
            placeCore(floors);
            boxes = RigBoxes.of(floors, RigCore.box(level));
            inside = RigPlacer.insideMask(height, boxes);
        });
        for (int x = 0; x < RigPlacer.TILES; x++) {
            for (int z = 0; z < RigPlacer.TILES; z++) {
                int tileX = x;
                int tileZ = z;
                steps.add(() -> RigPlacer.voidColumn(level, origin, height, inside, tileX, tileZ));
            }
        }
        steps.add(() -> inside = null);
        for (int x = 0; x < RigPlacer.TILES; x++) {
            for (int z = 0; z < RigPlacer.TILES; z++) {
                int tileX = x;
                int tileZ = z;
                steps.add(() -> folder = RigPlacer.saveColumn(level, layer, index, origin, height, tileX, tileZ));
            }
        }
        steps.add(() -> finish(rigSeed, archetype, floors, height));
    }

    private void placeCore(List<RigFloor> floors) {
        RigCore.place(level, origin);
        for (int landing : RigCore.landings(floors.size())) {
            Set<Direction> walled = new HashSet<>();
            floors.get(landing / FloorSlots.HEIGHT).walled().forEach(entry -> walled.add(entry.facing()));
            RigCore.landing(level, origin, landing, walled);
        }
        RigCore.wallTips(level, origin, floors.get(0).walledCore());
        if (floors.size() == 2) {
            RigCore.sealRoof(level, origin);
        }
        RigStairwells.build(level, origin, floors.size());
    }

    private void finish(long rigSeed, Archetype archetype, List<RigFloor> floors, int height) throws IOException {
        RigFiles.writeJson(
            RigFiles.manifest(server, layer, index),
            RigManifest.build(layer, rigSeed, archetype, height, floors, boxes)
        );
        record(index, floors);
        int pieces = 0;
        for (RigFloor floor : floors) {
            pieces += floor.keptIds().size();
        }
        String message = layer.id() + "/r" + index + " (" + archetype.id() + "): " + pieces + " pieces on "
            + floors.size() + " floors. Tiles in " + folder;
        source.sendSuccess(() -> Component.literal(message), false);
    }

    private void record(int index, List<RigFloor> floors) throws IOException {
        for (int f = 0; f < floors.size(); f++) {
            FloorCoverage coverage = coverage(floors.get(f).tier());
            coverage.record(layer.id() + "/r" + index + "/f" + f, floors.get(f).keptIds());
        }
        for (int tier : coverages.keySet()) {
            coverages.get(tier).save(RigFiles.coverage(server, tier));
        }
    }

    private String uncoveredSummary() {
        StringBuilder text = new StringBuilder();
        Set<Integer> tiers = new TreeSet<>();
        for (int f = 0; f < layer.floors(); f++) {
            tiers.add(layer.tier(f));
        }
        for (int tier : tiers) {
            if (coverages.containsKey(tier)) {
                text.append("Tier ").append(tier).append(": ")
                    .append(coverages.get(tier).uncovered().size()).append(" uncovered. ");
            }
        }
        return text.toString().trim();
    }

    private FloorCatalog catalog(int tier) {
        return catalogs.computeIfAbsent(tier, key -> new FloorCatalog(server, key));
    }

    private FloorCoverage coverage(int tier) throws IOException {
        FloorCoverage coverage = coverages.get(tier);
        if (coverage == null) {
            coverage = FloorCoverage.load(RigFiles.coverage(server, tier), tier, catalog(tier).checklist());
            coverages.put(tier, coverage);
        }
        return coverage;
    }
}
