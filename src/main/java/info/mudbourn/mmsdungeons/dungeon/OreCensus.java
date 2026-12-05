package info.mudbourn.mmsdungeons.dungeon;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;

public final class OreCensus {

    private static final int DEFAULT_RADIUS = 32;
    private static final int BATCH = 256;
    private static final int Y_BAND = 16;
    private static final int SECTION = 16;
    private static final int SECTION_VOLUME = SECTION * SECTION * SECTION;
    private static final int MIN_BITS = 4;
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
        int missing;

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
            .then(Commands.argument("radius", IntegerArgumentType.integer(1, 256))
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
        List<ChunkPos> chunks = new ArrayList<>();
        for (int x = centerX - radius; x <= centerX + radius; x++) {
            for (int z = centerZ - radius; z <= centerZ + radius; z++) {
                chunks.add(new ChunkPos(x, z));
            }
        }
        Path out = source.getServer().getServerDirectory().resolve("ore_census.txt");
        source.sendSuccess(() -> Component.literal("Reading " + chunks.size() + " saved dungeon chunks around chunk " + centerX + ", " + centerZ + "..."), false);
        Census census = new Census();
        readBatch(level.getChunkSource().chunkMap, chunks, 0, census, bands)
            .thenApply(done -> report(census, bands, centerX, centerZ, radius))
            .whenCompleteAsync((report, error) -> {
                if (error != null) {
                    source.sendFailure(Component.literal("The ore census failed: " + error.getMessage()));
                    return;
                }
                finish(source, report, out);
            }, source.getServer());
        return 1;
    }

    private static CompletableFuture<Void> readBatch(ChunkMap storage, List<ChunkPos> chunks, int from, Census census, List<Band> bands) {
        if (from >= chunks.size()) {
            return CompletableFuture.completedFuture(null);
        }
        int to = Math.min(from + BATCH, chunks.size());
        List<CompletableFuture<Optional<CompoundTag>>> reads = new ArrayList<>();
        for (ChunkPos pos : chunks.subList(from, to)) {
            reads.add(storage.read(pos));
        }
        return CompletableFuture.allOf(reads.toArray(CompletableFuture[]::new))
            .thenAcceptAsync(done -> {
                for (CompletableFuture<Optional<CompoundTag>> read : reads) {
                    Optional<CompoundTag> tag = read.join();
                    if (tag.isPresent() && "minecraft:full".equals(tag.get().getStringOr("Status", ""))) {
                        census.read++;
                        count(tag.get(), census, bands);
                    } else {
                        census.missing++;
                    }
                }
            })
            .thenCompose(done -> readBatch(storage, chunks, to, census, bands));
    }

    private static void count(CompoundTag chunk, Census census, List<Band> bands) {
        Map<Integer, String[]> sections = new HashMap<>();
        ListTag list = chunk.getListOrEmpty("sections");
        for (int i = 0; i < list.size(); i++) {
            CompoundTag section = list.getCompoundOrEmpty(i);
            String[] blocks = decode(section.getCompoundOrEmpty("block_states"));
            if (blocks != null) {
                sections.put(section.getIntOr("Y", 0), blocks);
            }
        }
        for (Map.Entry<Integer, String[]> entry : sections.entrySet()) {
            int baseY = entry.getKey() * SECTION;
            String[] blocks = entry.getValue();
            for (int index = 0; index < SECTION_VOLUME; index++) {
                int y = baseY + (index >> 8);
                Band band = bandOf(bands, y);
                if (band == null) {
                    continue;
                }
                String name = blocks[index];
                int bandBottom = Math.floorDiv(y, Y_BAND) * Y_BAND;
                Tally region = census.region(band.name());
                Tally layer = census.layer(band.name(), bandBottom);
                region.blocks++;
                layer.blocks++;
                if (isAir(name)) {
                    region.air++;
                    layer.air++;
                } else if (isOre(name)) {
                    boolean exposed = exposed(sections, index & 15, y, index >> 4 & 15);
                    region.ore(name, exposed);
                    layer.ore(name, exposed);
                }
            }
        }
    }

    private static String[] decode(CompoundTag states) {
        ListTag palette = states.getListOrEmpty("palette");
        if (palette.size() == 0) {
            return null;
        }
        String[] names = new String[palette.size()];
        for (int i = 0; i < names.length; i++) {
            names[i] = palette.getCompoundOrEmpty(i).getStringOr("Name", "minecraft:air");
        }
        String[] blocks = new String[SECTION_VOLUME];
        long[] data = states.getLongArray("data").orElse(null);
        if (names.length == 1 || data == null) {
            Arrays.fill(blocks, names[0]);
            return blocks;
        }
        int bits = Math.max(MIN_BITS, 32 - Integer.numberOfLeadingZeros(names.length - 1));
        int perLong = 64 / bits;
        long mask = (1L << bits) - 1;
        for (int index = 0; index < SECTION_VOLUME; index++) {
            int word = index / perLong;
            if (word >= data.length) {
                return null;
            }
            int value = (int) (data[word] >>> (index % perLong * bits) & mask);
            blocks[index] = value < names.length ? names[value] : names[0];
        }
        return blocks;
    }

    private static boolean exposed(Map<Integer, String[]> sections, int x, int y, int z) {
        for (int[] side : SIDES) {
            int nx = x + side[0];
            int nz = z + side[2];
            if (nx < 0 || nx >= SECTION || nz < 0 || nz >= SECTION) {
                continue;
            }
            int ny = y + side[1];
            String[] blocks = sections.get(Math.floorDiv(ny, SECTION));
            if (blocks != null && isAir(blocks[(Math.floorMod(ny, SECTION) << 8) | (nz << 4) | nx])) {
                return true;
            }
        }
        return false;
    }

    private static Band bandOf(List<Band> bands, int y) {
        for (Band band : bands) {
            if (y >= band.minY() && y <= band.maxY()) {
                return band;
            }
        }
        return null;
    }

    private static boolean isAir(String name) {
        return name.equals("minecraft:air") || name.equals("minecraft:cave_air");
    }

    private static boolean isOre(String name) {
        String path = name.substring(name.indexOf(':') + 1);
        return path.endsWith("_ore") || path.startsWith("ore_") || path.contains("_ore_") || path.equals("ore");
    }

    private static List<String> report(Census census, List<Band> bands, int centerX, int centerZ, int radius) {
        List<String> lines = new ArrayList<>();
        lines.add("Ore census around chunk " + centerX + ", " + centerZ + ", radius " + radius + " chunks, "
            + census.read + " generated chunks read, " + census.missing + " not generated");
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
