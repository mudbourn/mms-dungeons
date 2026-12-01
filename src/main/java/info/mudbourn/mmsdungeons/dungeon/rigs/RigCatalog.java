package info.mudbourn.mmsdungeons.dungeon.rigs;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import info.mudbourn.mmsdungeons.MmsDungeons;
import info.mudbourn.mmsdungeons.dungeon.DddRuin;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

// The rigs saved under the server's mms_rigs folder, read once per server start, and the tile templates they paste.
public final class RigCatalog {

    public record Opening(BlockPos pos, Direction facing) {
    }

    public record Rig(RigLayer layer, int index, int height, List<BoundingBox> boxes, List<Opening> openings) {
    }

    private static final Logger LOG = LoggerFactory.getLogger(MmsDungeons.MOD_ID);
    private static final Pattern MANIFEST = Pattern.compile("r(\\d+)\\.json");

    private static volatile Map<RigLayer, List<Rig>> rigs = Map.of();
    private static final Map<Identifier, Optional<StructureTemplate>> TILES = new ConcurrentHashMap<>();

    private RigCatalog() {
    }

    public static void register() {
        ServerLifecycleEvents.SERVER_STARTING.register(RigCatalog::refresh);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            rigs = Map.of();
            TILES.clear();
        });
    }

    // Reads every rig manifest, outside any lock, and swaps the result in whole.
    private static void refresh(MinecraftServer server) {
        Map<RigLayer, List<Rig>> read = new EnumMap<>(RigLayer.class);
        for (RigLayer layer : RigLayer.values()) {
            read.put(layer, List.copyOf(load(server, layer)));
        }
        TILES.clear();
        rigs = read;
    }

    // The usable rigs of a layer, lowest number first.
    public static List<Rig> of(RigLayer layer) {
        return rigs.getOrDefault(layer, List.of());
    }

    // A tile template, loaded outside any lock of ours and then shared.
    public static Optional<StructureTemplate> tile(StructureTemplateManager templates, Identifier id) {
        Optional<StructureTemplate> known = TILES.get(id);
        if (known != null) {
            return known;
        }
        Optional<StructureTemplate> loaded = templates.get(id);
        Optional<StructureTemplate> raced = TILES.putIfAbsent(id, loaded);
        return raced != null ? raced : loaded;
    }

    private static List<Rig> load(MinecraftServer server, RigLayer layer) {
        DddRuin.Level level = levelOf(layer);
        int room = level.maxY() - level.minY() + 1;
        List<Rig> found = new ArrayList<>();
        Path folder = RigFiles.root(server).resolve(layer.id());
        if (!Files.isDirectory(folder)) {
            return found;
        }
        try (DirectoryStream<Path> files = Files.newDirectoryStream(folder)) {
            for (Path file : files) {
                Matcher match = MANIFEST.matcher(file.getFileName().toString());
                if (!match.matches()) {
                    continue;
                }
                Rig rig = read(layer, Integer.parseInt(match.group(1)), file);
                if (rig != null && rig.height() <= room) {
                    found.add(rig);
                }
            }
        } catch (IOException e) {
            LOG.warn("Could not list the {} rigs", layer.id(), e);
        }
        found.sort(Comparator.comparingInt(Rig::index));
        return found;
    }

    private static Rig read(RigLayer layer, int index, Path file) {
        try {
            JsonObject root = RigFiles.readJson(file).getAsJsonObject();
            if (!root.has("boxes") || !root.has("openings")) {
                return null;
            }
            List<BoundingBox> boxes = new ArrayList<>();
            for (JsonElement entry : root.getAsJsonArray("boxes")) {
                JsonArray v = entry.getAsJsonArray();
                boxes.add(new BoundingBox(
                    v.get(0).getAsInt(),
                    v.get(1).getAsInt(),
                    v.get(2).getAsInt(),
                    v.get(3).getAsInt(),
                    v.get(4).getAsInt(),
                    v.get(5).getAsInt()
                ));
            }
            List<Opening> openings = new ArrayList<>();
            for (JsonElement entry : root.getAsJsonArray("openings")) {
                JsonObject opening = entry.getAsJsonObject();
                JsonArray p = opening.getAsJsonArray("pos");
                Direction facing = Direction.byName(opening.get("facing").getAsString());
                if (facing != null) {
                    openings.add(new Opening(
                        new BlockPos(p.get(0).getAsInt(), p.get(1).getAsInt(), p.get(2).getAsInt()),
                        facing
                    ));
                }
            }
            return new Rig(layer, index, root.get("height").getAsInt(), boxes, openings);
        } catch (IOException | RuntimeException e) {
            LOG.warn("Could not read rig {}", file, e);
            return null;
        }
    }

    private static DddRuin.Level levelOf(RigLayer layer) {
        for (DddRuin.Level level : DddRuin.Level.values()) {
            if (level.getSerializedName().equals(layer.id())) {
                return level;
            }
        }
        throw new IllegalStateException(layer.id());
    }
}
