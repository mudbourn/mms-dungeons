package info.mudbourn.mmsdungeons.dungeon;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import it.unimi.dsi.fastutil.objects.Object2LongMap;
import it.unimi.dsi.fastutil.objects.Object2LongOpenHashMap;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.levelgen.RandomState;

// Samples the dungeon's biome source over a square of chosen size without loading chunks, and reports each biome's share per region.
public final class BiomeCensus {

    private static final int DEFAULT_SIZE = 8192;
    private static final int DEFAULT_STEP = 32;
    private static final int Y_STEP = 8;
    private static final int SHOWN = 12;

    private record Band(String name, int minY, int maxY) {}

    private BiomeCensus() {
    }

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> registerCommand(dispatcher));
    }

    private static void registerCommand(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("biomecensus")
            .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
            .executes(ctx -> start(ctx.getSource(), DEFAULT_SIZE, DEFAULT_STEP))
            .then(Commands.argument("size", IntegerArgumentType.integer(64, 131072))
                .executes(ctx -> start(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "size"), DEFAULT_STEP))
                .then(Commands.argument("step", IntegerArgumentType.integer(4, 1024))
                    .executes(ctx -> start(
                        ctx.getSource(),
                        IntegerArgumentType.getInteger(ctx, "size"),
                        IntegerArgumentType.getInteger(ctx, "step")
                    )))));
    }

    private static int start(CommandSourceStack source, int size, int step) {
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
        RandomState state = level.getChunkSource().randomState();
        BiomeResolver resolver = level.getChunkSource().getGenerator().getBiomeSource().createUncachedResolver(state);
        int centerX = (int) source.getPosition().x;
        int centerZ = (int) source.getPosition().z;
        Path out = source.getServer().getServerDirectory().resolve("biome_census.txt");
        source.sendSuccess(() -> Component.literal("Sampling a " + size + " x " + size + " block square around " + centerX + ", " + centerZ + "..."), false);
        CompletableFuture
            .supplyAsync(() -> sample(resolver, bands, centerX, centerZ, size, step))
            .thenAcceptAsync(report -> finish(source, report, out), source.getServer());
        return 1;
    }

    private static List<String> sample(BiomeResolver resolver, List<Band> bands, int centerX, int centerZ, int size, int step) {
        int half = size / 2;
        List<String> lines = new ArrayList<>();
        lines.add("Biome census around " + centerX + ", " + centerZ + ", size " + size + " x " + size + ", step " + step + ", Y step " + Y_STEP);
        for (Band band : bands) {
            Object2LongMap<String> counts = new Object2LongOpenHashMap<>();
            long total = 0;
            for (int x = centerX - half; x <= centerX + half; x += step) {
                for (int z = centerZ - half; z <= centerZ + half; z += step) {
                    for (int y = band.minY(); y <= band.maxY(); y += Y_STEP) {
                        Holder<Biome> biome = resolver.getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(y), QuartPos.fromBlock(z));
                        counts.mergeLong(name(biome), 1L, Long::sum);
                        total++;
                    }
                }
            }
            lines.add(band.name() + " (Y " + band.minY() + ".." + band.maxY() + "), " + total + " samples");
            long sum = total;
            counts.object2LongEntrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .forEach(entry -> lines.add(String.format("  %6.2f%%  %s", 100.0 * entry.getLongValue() / sum, entry.getKey())));
        }
        return lines;
    }

    private static String name(Holder<Biome> biome) {
        return biome.unwrapKey().map(key -> key.identifier().toString()).orElse("unregistered");
    }

    private static void finish(CommandSourceStack source, List<String> report, Path out) {
        try {
            Files.write(out, report);
        } catch (IOException e) {
            source.sendFailure(Component.literal("Could not write the census to " + out + ": " + e.getMessage()));
        }
        int shown = 0;
        for (String line : report) {
            boolean header = !line.startsWith(" ");
            shown = header ? 0 : shown + 1;
            if (header || shown <= SHOWN) {
                source.sendSuccess(() -> Component.literal(line), false);
            }
        }
        source.sendSuccess(() -> Component.literal("Full census written to " + out.toAbsolutePath()), false);
    }
}
