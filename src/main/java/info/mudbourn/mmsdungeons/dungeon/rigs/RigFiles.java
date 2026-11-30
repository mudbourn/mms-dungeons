package info.mudbourn.mmsdungeons.dungeon.rigs;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.server.MinecraftServer;

// Locations and JSON helpers for the rig builder's files under run/mms_rigs.
public final class RigFiles {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private RigFiles() {
    }

    public static Path root(MinecraftServer server) {
        return server.getServerDirectory().resolve("mms_rigs");
    }

    public static Path coverage(MinecraftServer server, int tier) {
        return root(server).resolve("coverage_" + tier + ".json");
    }

    public static Path manifest(MinecraftServer server, RigLayer layer, int index) {
        return root(server).resolve(layer.id()).resolve("r" + index + ".json");
    }

    public static Path report(MinecraftServer server) {
        return root(server).resolve("coverage_report.md");
    }

    // The lowest rig number of this layer without a manifest.
    public static int nextIndex(MinecraftServer server, RigLayer layer) {
        int index = 0;
        while (Files.exists(manifest(server, layer, index))) {
            index++;
        }
        return index;
    }

    public static void writeJson(Path file, JsonElement json) throws IOException {
        Files.createDirectories(file.getParent());
        Files.writeString(file, GSON.toJson(json) + "\n");
    }

    public static JsonElement readJson(Path file) throws IOException {
        return GSON.fromJson(Files.readString(file), JsonElement.class);
    }
}
