package info.mudbourn.mmsdungeons.dungeon.floors;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;

// Writes which floors hold each allowed template and which templates no floor holds yet.
public final class FloorReport {

    private static final int TIERS = 4;

    private FloorReport() {
    }

    public static Path write(MinecraftServer server) throws IOException {
        List<String> lines = new ArrayList<>();
        lines.add("# Floor coverage");
        for (int tier = 1; tier <= TIERS; tier++) {
            FloorCatalog catalog = new FloorCatalog(server, tier);
            FloorCoverage coverage = FloorCoverage.load(FloorFiles.coverage(server, tier), tier, catalog.checklist());
            List<Identifier> missing = coverage.uncovered();
            lines.add("");
            lines.add("## Tier " + tier);
            lines.add("");
            lines.add(
                coverage.floors().size() - missing.size() + " of " + coverage.floors().size() + " templates covered."
            );
            lines.add("");
            lines.add("| Template | Floors |");
            lines.add("|---|---|");
            for (Map.Entry<Identifier, Set<Integer>> entry : coverage.floors().entrySet()) {
                List<String> labels = entry.getValue().stream().map(index -> "f" + index).toList();
                lines.add("| " + entry.getKey() + " | " + labels + " |");
            }
            lines.add("");
            lines.add("### Not covered");
            lines.add("");
            if (missing.isEmpty()) {
                lines.add("None.");
            }
            missing.forEach(id -> lines.add("- " + id));
        }
        Path file = FloorFiles.report(server);
        Files.createDirectories(file.getParent());
        Files.write(file, lines);
        return file;
    }
}
