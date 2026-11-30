package info.mudbourn.mmsdungeons.dungeon.rigs;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;

// Writes which rig floors hold each allowed template and which templates no floor holds yet.
public final class RigReport {

    private static final int TIERS = 4;

    private RigReport() {
    }

    public static Path write(MinecraftServer server) throws IOException {
        List<String> lines = new ArrayList<>();
        lines.add("# Rig coverage");
        for (int tier = 1; tier <= TIERS; tier++) {
            FloorCatalog catalog = new FloorCatalog(server, tier);
            FloorCoverage coverage = FloorCoverage.load(RigFiles.coverage(server, tier), tier, catalog.checklist());
            List<Identifier> missing = coverage.uncovered();
            lines.add("");
            lines.add("## Tier " + tier);
            lines.add("");
            lines.add(
                coverage.floors().size() - missing.size() + " of " + coverage.floors().size() + " templates covered."
            );
            lines.add("");
            lines.add("| Template | Rig floors |");
            lines.add("|---|---|");
            for (Map.Entry<Identifier, Set<String>> entry : coverage.floors().entrySet()) {
                lines.add("| " + entry.getKey() + " | " + String.join(", ", entry.getValue()) + " |");
            }
            lines.add("");
            lines.add("### Not covered");
            lines.add("");
            if (missing.isEmpty()) {
                lines.add("None.");
            }
            missing.forEach(id -> lines.add("- " + id));
        }
        Path file = RigFiles.report(server);
        Files.createDirectories(file.getParent());
        Files.write(file, lines);
        return file;
    }
}
