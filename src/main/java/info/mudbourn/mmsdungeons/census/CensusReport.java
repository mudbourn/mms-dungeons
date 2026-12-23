package info.mudbourn.mmsdungeons.census;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

final class CensusReport {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final int SHOWN = 8;
    private static final double SMALLEST_CHANGE = 0.005;

    private static final class Section {
        String unit;
        Map<String, Double> values = new LinkedHashMap<>();
        transient Map<String, String> notes = new LinkedHashMap<>();
        transient List<String> remarks = new ArrayList<>();

        Section(String unit) {
            this.unit = unit;
        }
    }

    private static final class Saved {
        String area;
        Map<String, Section> sections = new LinkedHashMap<>();
    }

    private final Saved data = new Saved();

    CensusReport(String area) {
        data.area = area;
    }

    void section(
        String title,
        String unit
    ) {
        data.sections.put(
            title,
            new Section(unit)
        );
    }

    void value(
        String title,
        String key,
        double value,
        String note
    ) {
        Section section = data.sections.get(title);

        section.values.put(
            key,
            value
        );

        section.notes.put(
            key,
            note
        );
    }

    void remark(
        String title,
        String text
    ) {
        data.sections.get(title).remarks.add(text);
    }

    void save(Path file) throws IOException {
        Files.createDirectories(file.getParent());

        Files.writeString(
            file,
            GSON.toJson(data)
        );
    }

    List<String> lines(Path baselineFile) throws IOException {
        List<String> lines = new ArrayList<>();
        Saved baseline = null;

        lines.add("Seed census of " + data.area);

        if (Files.exists(baselineFile)) {
            baseline = GSON.fromJson(
                Files.readString(baselineFile),
                Saved.class
            );
        }

        if (baseline != null && !baseline.area.equals(data.area)) {
            lines.add("The baseline covers " + baseline.area + ", so changes are not shown");

            baseline = null;
        }

        for (Map.Entry<String, Section> entry : data.sections.entrySet()) {
            Section before = baseline == null ? null : baseline.sections.get(entry.getKey());

            describe(
                lines,
                entry.getKey(),
                entry.getValue(),
                before
            );
        }

        return lines;
    }

    static List<String> summary(List<String> lines) {
        List<String> summary = new ArrayList<>();
        int shown = 0;

        for (String line : lines) {
            boolean header = !line.startsWith(" ");

            shown = header ? 0 : shown + 1;

            if (header || shown <= SHOWN) {
                summary.add(line);
            }
        }

        return summary;
    }

    private static void describe(
        List<String> lines,
        String title,
        Section now,
        Section before
    ) {
        lines.add(title + " (" + now.unit + ")");

        now.values.entrySet().stream()
            .sorted(Map.Entry.<String, Double>comparingByValue().reversed())
            .forEach(entry -> {
                String note = now.notes.get(entry.getKey());
                String change = change(
                    entry.getKey(),
                    entry.getValue(),
                    before
                );

                lines.add(String.format(
                    "  %8.2f  %s%s%s",
                    entry.getValue(),
                    entry.getKey(),
                    note.isEmpty() ? "" : ", " + note,
                    change
                ));
            });

        if (before != null) {
            TreeSet<String> gone = new TreeSet<>(before.values.keySet());

            gone.removeAll(now.values.keySet());

            for (String key : gone) {
                lines.add(String.format(
                    "      gone  %s (was %.2f)",
                    key,
                    before.values.get(key)
                ));
            }
        }

        now.remarks.forEach(remark -> lines.add("  " + remark));
    }

    private static String change(
        String key,
        double value,
        Section before
    ) {
        if (before == null) {
            return "";
        }

        Double old = before.values.get(key);

        if (old == null) {
            return " (new)";
        }

        if (Math.abs(value - old) < SMALLEST_CHANGE) {
            return "";
        }

        return String.format(
            " (was %.2f)",
            old
        );
    }
}
