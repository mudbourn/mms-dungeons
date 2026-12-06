package info.mudbourn.mmsdungeons.dungeon;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.GenerationChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.StaticCache2D;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkPyramid;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.status.ChunkStep;
import net.minecraft.world.level.chunk.status.WorldGenContext;

public final class OreCensus {

    private static final int DEFAULT_RADIUS = 16;
    private static final int TILE = 16;
    private static final int Y_BAND = 16;
    private static final int[][] SIDES = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};

    private record Band(String name, int minY, int maxY) {}

    private static final class Tally {
        long blocks;
        long air;
        final Map<String, long[]> ores = new TreeMap<>();

        void ore(String name, boolean exposed) {
            long[] counts = ores.computeIfAbsent(name, key -> new long[2]);
            counts[0]++;
            if (exposed) {
                counts[1]++;
            }
        }
    }

    private static final class Census {
        final Map<String, Tally> regions = new HashMap<>();
        final Map<String, TreeMap<Integer, Tally>> layers = new HashMap<>();
        int read;

        Tally region(String name) {
            return regions.computeIfAbsent(name, key -> new Tally());
        }

        Tally layer(String region, int bandBottom) {
            return layers.computeIfAbsent(region, key -> new TreeMap<>()).computeIfAbsent(bandBottom, key -> new Tally());
        }
    }

    private OreCensus() {
    }

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> registerCommand(dispatcher));
    }

    private static void registerCommand(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("orecensus")
            .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
            .executes(ctx -> start(ctx.getSource(), DEFAULT_RADIUS))
            .then(Commands.argument("radius", IntegerArgumentType.integer(1, 64))
                .executes(ctx -> start(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "radius")))));
    }

    private static int start(CommandSourceStack source, int radius) {
        ServerLevel level = source.getServer().getLevel(DungeonDimension.LEVEL);
        if (level == null) {
            source.sendFailure(Component.literal("The dungeon dimension is not loaded."));
            return 0;
        }
        List<Band> bands = List.of(
            new Band("Sanctuary", DungeonDimension.SANCTUARY_BOTTOM, level.getMaxY()),
            new Band("Deep", DungeonDimension.PERICULUM_TOP + 1, DungeonDimension.SANCTUARY_BOTTOM - 1),
            new Band("Periculum", level.getMinY(), DungeonDimension.PERICULUM_TOP)
        );
        int centerX = ((int) Math.floor(source.getPosition().x)) >> 4;
        int centerZ = ((int) Math.floor(source.getPosition().z)) >> 4;
        Path out = source.getServer().getServerDirectory().resolve("ore_census.txt");
        int side = 2 * radius + 1;
        source.sendSuccess(() -> Component.literal("Generating " + side * side + " dungeon chunks from the seed around chunk " + centerX + ", " + centerZ + ", none of them saved..."), false);
        WorldGenContext context = new WorldGenContext(
            level,
            level.getChunkSource().getGenerator(),
            level.getStructureTemplateManager(),
            level.getChunkSource().getLightEngine(),
            source.getServer(),
            pos -> {}
        );
        CompletableFuture
            .supplyAsync(() -> {
                Census census = new Census();
                for (int tileX = centerX - radius; tileX <= centerX + radius; tileX += TILE) {
                    for (int tileZ = centerZ - radius; tileZ <= centerZ + radius; tileZ += TILE) {
                        new Tile(level, context, tileX, tileZ,
                            Math.min(tileX + TILE - 1, centerX + radius),
                            Math.min(tileZ + TILE - 1, centerZ + radius)).run(census, bands);
                    }
                }
                return report(census, bands, centerX, centerZ, radius);
            }, Executors.newSingleThreadExecutor(Thread.ofPlatform().name("mms-ore-census").daemon().factory()))
            .whenCompleteAsync((report, error) -> {
                if (error != null) {
                    source.sendFailure(Component.literal("The ore census failed: " + error.getMessage()));
                    return;
                }
                finish(source, report, out);
            }, source.getServer());
        return 1;
    }

    private static final class Holder extends GenerationChunkHolder {
        final ProtoChunk chunk;

        Holder(ServerLevel level, ChunkPos pos) {
            super(pos);
            chunk = new ProtoChunk(pos, UpgradeData.EMPTY, level, level.palettedContainerFactory(), null);
            chunk.setPersistedStatus(ChunkStatus.STRUCTURE_REFERENCES);
        }

        @Override
        public ChunkAccess getChunkIfPresentUnchecked(ChunkStatus status) {
            return chunk;
        }

        @Override
        public ChunkAccess getChunkIfPresent(ChunkStatus status) {
            return chunk;
        }

        @Override
        public ChunkAccess getLatestChunk() {
            return chunk;
        }

        @Override
        protected void addSaveDependency(CompletableFuture<?> sync) {
        }

        @Override
        public int getTicketLevel() {
            return 0;
        }

        @Override
        public int getQueueLevel() {
            return 0;
        }
    }

    private static final class Tile {
        final ServerLevel level;
        final WorldGenContext context;
        final int minX;
        final int minZ;
        final int maxX;
        final int maxZ;
        final Map<Long, Holder> holders = new HashMap<>();

        Tile(ServerLevel level, WorldGenContext context, int minX, int minZ, int maxX, int maxZ) {
            this.level = level;
            this.context = context;
            this.minX = minX;
            this.minZ = minZ;
            this.maxX = maxX;
            this.maxZ = maxZ;
        }

        Holder holder(int x, int z) {
            return holders.computeIfAbsent(ChunkPos.pack(x, z), key -> new Holder(level, new ChunkPos(x, z)));
        }

        void step(ChunkStatus status, int margin, boolean parallel) {
            ChunkStep step = ChunkPyramid.GENERATION_PYRAMID.getStepTo(status);
            int reach = step.getAccumulatedRadiusOf(ChunkStatus.EMPTY);
            List<CompletableFuture<ChunkAccess>> pending = new ArrayList<>();
            for (int x = minX - margin; x <= maxX + margin; x++) {
                for (int z = minZ - margin; z <= maxZ + margin; z++) {
                    StaticCache2D<GenerationChunkHolder> cache = StaticCache2D.create(x, z, reach, this::holder);
                    CompletableFuture<ChunkAccess> done = step.apply(context, cache, holder(x, z).chunk);
                    if (parallel) {
                        pending.add(done);
                    } else {
                        done.join();
                    }
                }
            }
            CompletableFuture.allOf(pending.toArray(CompletableFuture[]::new)).join();
        }

        void run(Census census, List<Band> bands) {
            step(ChunkStatus.BIOMES, 3, true);
            step(ChunkStatus.TERRAIN, 2, true);
            step(ChunkStatus.FEATURES, 1, false);
            for (int x = minX; x <= maxX; x++) {
                for (int z = minZ; z <= maxZ; z++) {
                    census.read++;
                    count(x, z, census, bands);
                }
            }
        }

        BlockState at(int x, int y, int z) {
            Holder holder = holders.get(ChunkPos.pack(x >> 4, z >> 4));
            return holder == null ? null : holder.chunk.getBlockState(new BlockPos(x, y, z));
        }

        void count(int chunkX, int chunkZ, Census census, List<Band> bands) {
            ProtoChunk chunk = holders.get(ChunkPos.pack(chunkX, chunkZ)).chunk;
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            for (Band band : bands) {
                Tally region = census.region(band.name());
                for (int y = band.minY(); y <= band.maxY(); y++) {
                    Tally layer = census.layer(band.name(), Math.floorDiv(y, Y_BAND) * Y_BAND);
                    for (int dx = 0; dx < 16; dx++) {
                        for (int dz = 0; dz < 16; dz++) {
                            int x = (chunkX << 4) + dx;
                            int z = (chunkZ << 4) + dz;
                            BlockState state = chunk.getBlockState(pos.set(x, y, z));
                            region.blocks++;
                            layer.blocks++;
                            if (state.isAir()) {
                                region.air++;
                                layer.air++;
                            } else {
                                String name = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
                                if (isOre(name)) {
                                    boolean exposed = exposed(x, y, z);
                                    region.ore(name, exposed);
                                    layer.ore(name, exposed);
                                }
                            }
                        }
                    }
                }
            }
        }

        boolean exposed(int x, int y, int z) {
            for (int[] side : SIDES) {
                BlockState next = at(x + side[0], y + side[1], z + side[2]);
                if (next != null && next.isAir()) {
                    return true;
                }
            }
            return false;
        }
    }

    private static Band bandOf(List<Band> bands, int y) {
        for (Band band : bands) {
            if (y >= band.minY() && y <= band.maxY()) {
                return band;
            }
        }
        return null;
    }

    private static boolean isOre(String name) {
        String path = name.substring(name.indexOf(':') + 1);
        return path.endsWith("_ore") || path.startsWith("ore_") || path.contains("_ore_") || path.equals("ore");
    }

    private static List<String> report(Census census, List<Band> bands, int centerX, int centerZ, int radius) {
        List<String> lines = new ArrayList<>();
        lines.add("Ore census around chunk " + centerX + ", " + centerZ + ", radius " + radius + " chunks, "
            + census.read + " chunks generated from the seed");
        for (Band band : bands) {
            Tally region = census.regions.get(band.name());
            if (region == null) {
                continue;
            }
            lines.add(band.name() + " (Y " + band.minY() + ".." + band.maxY() + "), " + region.blocks + " blocks, "
                + percent(region.air, region.blocks) + " air");
            lines.add("  ore, total, per million blocks, exposed, exposed share");
            region.ores.entrySet().stream()
                .sorted((a, b) -> Long.compare(b.getValue()[0], a.getValue()[0]))
                .forEach(entry -> lines.add(oreLine("  ", entry.getKey(), entry.getValue(), region.blocks)));
            TreeMap<Integer, Tally> layers = census.layers.get(band.name());
            for (Map.Entry<Integer, Tally> entry : layers.descendingMap().entrySet()) {
                Tally layer = entry.getValue();
                lines.add("  Y " + entry.getKey() + ".." + (entry.getKey() + Y_BAND - 1) + ", " + percent(layer.air, layer.blocks) + " air");
                layer.ores.entrySet().stream()
                    .sorted((a, b) -> Long.compare(b.getValue()[0], a.getValue()[0]))
                    .forEach(ore -> lines.add(oreLine("    ", ore.getKey(), ore.getValue(), layer.blocks)));
            }
        }
        return lines;
    }

    private static String oreLine(String indent, String name, long[] counts, long blocks) {
        return String.format("%s%s, %d, %.1f, %d, %s", indent, name, counts[0], 1_000_000.0 * counts[0] / blocks, counts[1], percent(counts[1], counts[0]));
    }

    private static String percent(long part, long whole) {
        return whole == 0 ? "0%" : String.format("%.1f%%", 100.0 * part / whole);
    }

    private static void finish(CommandSourceStack source, List<String> report, Path out) {
        try {
            Files.write(out, report);
        } catch (IOException e) {
            source.sendFailure(Component.literal("Could not write the census to " + out + ": " + e.getMessage()));
        }
        for (String line : report) {
            if (!line.startsWith("    ")) {
                source.sendSuccess(() -> Component.literal(line), false);
            }
        }
        source.sendSuccess(() -> Component.literal("Full census written to " + out.toAbsolutePath()), false);
    }
}
