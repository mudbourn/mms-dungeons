package info.mudbourn.mmsdungeons.dungeon.floors;

import java.io.IOException;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;

// Builds, saves and records floors one after another in the command's level.
public final class FloorBuilder {

    private static final int LOAD_RADIUS = 8;

    private final CommandSourceStack source;
    private final MinecraftServer server;
    private final ServerLevel level;
    private final int count;
    private final long seed;
    private final FloorCatalog catalog;
    private final FloorCoverage coverage;

    private FloorBuilder(CommandSourceStack source, int count, int tier, long seed) throws IOException {
        this.source = source;
        this.server = source.getServer();
        this.level = source.getLevel();
        this.count = count;
        this.seed = seed;
        this.catalog = new FloorCatalog(server, tier);
        this.coverage = FloorCoverage.load(FloorFiles.coverage(server, tier), tier, catalog.checklist());
    }

    public static void start(CommandSourceStack source, int count, int tier, long seed) {
        try {
            new FloorBuilder(source, count, tier, seed).next(0);
        } catch (Exception e) {
            source.sendFailure(Component.literal("Floor build failed: " + e));
        }
    }

    private void next(int done) {
        if (done == count) {
            String doneMessage = "Done. " + coverage.uncovered().size()
                + " templates of tier " + catalog.tier() + " still uncovered.";
            source.sendSuccess(() -> Component.literal(doneMessage), false);
            return;
        }
        int index = FloorFiles.nextIndex(server, catalog.tier());
        long floorSeed = seed + done;
        boolean top = coverage.uncovered().stream().anyMatch(id -> id.getPath().endsWith(FloorLayout.TOP_ONLY));
        FloorLayout layout = new FloorLayout(catalog, RandomSource.create(floorSeed), coverage.covered(), top);
        List<FloorPiece> pieces = layout.build();
        boolean[] kept = FloorPruner.prune(pieces);
        if (!any(kept)) {
            source.sendFailure(Component.literal("Floor " + index + " kept no pieces."));
            return;
        }
        BlockPos origin = FloorPlacer.origin(index);
        ChunkPos center = ChunkPos.containing(origin.offset(FloorSlots.SIZE / 2, 0, FloorSlots.SIZE / 2));
        level.getChunkSource()
            .addTicketAndLoadWithRadius(TicketType.PORTAL, center, LOAD_RADIUS)
            .whenCompleteAsync((result, error) -> {
                try {
                    if (error != null) {
                        throw new IllegalStateException(error);
                    }
                    finish(done, index, floorSeed, top, pieces, kept, origin);
                } catch (Exception e) {
                    source.sendFailure(Component.literal("Floor " + index + " failed: " + e));
                    return;
                } finally {
                    level.getChunkSource().removeTicketWithRadius(TicketType.PORTAL, center, LOAD_RADIUS);
                }
                next(done + 1);
        }, server);
    }

    private void finish(
        int done,
        int index,
        long floorSeed,
        boolean top,
        List<FloorPiece> pieces,
        boolean[] kept,
        BlockPos origin
    ) throws IOException {
        int tier = catalog.tier();
        int height = FloorPlacer.height(top);
        List<FloorPruner.Opening> sealed = FloorPruner.openings(pieces, kept);
        FloorPlacer.clear(level, origin, height);
        FloorPlacer.place(level, catalog, pieces, kept, origin, RandomSource.create(floorSeed));
        FloorPlacer.resolveJoins(level, origin, FloorPruner.joins(pieces, kept));
        Path folder = FloorPlacer.saveTiles(level, tier, index, origin, height);
        FloorFiles.writeJson(
            FloorFiles.manifest(server, tier, index),
            FloorManifest.build(tier, floorSeed, top, pieces, kept, sealed)
        );
        coverage.record(index, keptIds(pieces, kept));
        coverage.save(FloorFiles.coverage(server, tier));
        int total = count(kept);
        int columns = columns(pieces, kept);
        int uncovered = coverage.uncovered().size();
        String message = "Floor t" + tier + "/f" + index + ": " + total + " pieces, " + sealed.size()
            + " sealed doorways, " + columns + " of 144 chunk columns used, " + uncovered
            + " uncovered. Tiles in " + folder;
        source.sendSuccess(() -> Component.literal(message), false);
    }

    private static boolean any(boolean[] kept) {
        return count(kept) > 0;
    }

    private static int count(boolean[] kept) {
        int total = 0;
        for (boolean value : kept) {
            total += value ? 1 : 0;
        }
        return total;
    }

    private static Set<Identifier> keptIds(List<FloorPiece> pieces, boolean[] kept) {
        Set<Identifier> ids = new HashSet<>();
        for (int i = 0; i < pieces.size(); i++) {
            if (kept[i]) {
                ids.add(pieces.get(i).id());
            }
        }
        return ids;
    }

    private static int columns(List<FloorPiece> pieces, boolean[] kept) {
        Set<Integer> cells = new HashSet<>();
        int width = FloorSlots.SIZE / 16;
        for (int i = 0; i < pieces.size(); i++) {
            if (!kept[i]) {
                continue;
            }
            for (int cx = pieces.get(i).box().minX() >> 4; cx <= pieces.get(i).box().maxX() >> 4; cx++) {
                for (int cz = pieces.get(i).box().minZ() >> 4; cz <= pieces.get(i).box().maxZ() >> 4; cz++) {
                    cells.add(cx * width + cz);
                }
            }
        }
        return cells.size();
    }
}
