package info.mudbourn.mmsdungeons.dungeon.floors;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.server.MinecraftServer;

// Locations and JSON helpers for the floor builder's files under run/mms_floors.
public final class FloorFiles {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private FloorFiles() {
    }

    public static Path root(MinecraftServer server) {
        return server.getServerDirectory().resolve("mms_floors");
    }

    public static Path coverage(MinecraftServer server, int tier) {
        return root(server).resolve("coverage_" + tier + ".json");
    }

    public static Path manifest(MinecraftServer server, int tier, int index) {
        return root(server).resolve("t" + tier).resolve("f" + index + ".json");
    }

    public static Path report(MinecraftServer server) {
        return root(server).resolve("coverage_report.md");
    }

    // The lowest floor number of this tier without a manifest.
    public static int nextIndex(MinecraftServer server, int tier) {
        int index = 0;
        while (Files.exists(manifest(server, tier, index))) {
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
