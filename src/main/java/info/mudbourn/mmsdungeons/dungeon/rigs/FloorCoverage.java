package info.mudbourn.mmsdungeons.dungeon.rigs;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import net.minecraft.resources.Identifier;

// The persistent checklist of which rig floors hold each allowed template of one tier.
public final class FloorCoverage {

    private final int tier;
    private final Map<Identifier, Set<String>> floors = new TreeMap<>();

    private FloorCoverage(int tier) {
        this.tier = tier;
    }

    // Loads the saved checklist and adds any template it does not list yet.
    public static FloorCoverage load(Path file, int tier, List<Identifier> allowed) throws IOException {
        FloorCoverage coverage = new FloorCoverage(tier);
        for (Identifier id : allowed) {
            coverage.floors.put(id, new TreeSet<>());
        }
        if (Files.exists(file)) {
            JsonObject saved = RigFiles.readJson(file).getAsJsonObject().getAsJsonObject("templates");
            for (Map.Entry<String, JsonElement> entry : saved.entrySet()) {
                Set<String> held = coverage.floors.get(Identifier.parse(entry.getKey()));
                if (held != null) {
                    entry.getValue().getAsJsonArray().forEach(index -> held.add(index.getAsString()));
                }
            }
        }
        return coverage;
    }

    public Set<Identifier> covered() {
        Set<Identifier> covered = new HashSet<>();
        floors.forEach((id, held) -> {
            if (!held.isEmpty()) {
                covered.add(id);
            }
        });
        return covered;
    }

    public List<Identifier> uncovered() {
        return floors.entrySet()
            .stream()
            .filter(entry -> entry.getValue().isEmpty())
            .map(Map.Entry::getKey)
            .toList();
    }

    public Map<Identifier, Set<String>> floors() {
        return floors;
    }

    public void record(String floor, Collection<Identifier> ids) {
        for (Identifier id : ids) {
            Set<String> held = floors.get(id);
            if (held != null) {
                held.add(floor);
            }
        }
    }

    public void save(Path file) throws IOException {
        JsonObject templates = new JsonObject();
        floors.forEach((id, held) -> {
            JsonArray array = new JsonArray();
            held.forEach(array::add);
            templates.add(id.toString(), array);
        });
        JsonObject root = new JsonObject();
        root.addProperty("tier", tier);
        root.add("templates", templates);
        RigFiles.writeJson(file, root);
    }
}
