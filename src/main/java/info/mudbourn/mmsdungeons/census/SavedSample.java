package info.mudbourn.mmsdungeons.census;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.QuartPos;
import net.minecraft.core.SectionPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.visitors.CollectFields;
import net.minecraft.nbt.visitors.FieldSelector;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.SimpleBitStorage;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.BiomeResolver;

final class SavedSample {

    private static final int BATCH = 64;
    private static final int CELLS = 64;
    private static final int CELL = 2;
    private static final int CELL_INDEX = CELL << 4 | CELL << 2 | CELL;
    private static final int REGION_BITS = 5;
    private static final int REGION_BLOCKS = 512;

    private static final class Region {
        int saved;
        int changed;
    }

    private final CensusArea area;
    private final BiomeResolver resolver;
    private final StructureSample structures;
    private final Map<String, Integer> swaps = new HashMap<>();
    private final Map<ChunkPos, Region> regions = new HashMap<>();
    private final Map<String, List<String>> kept = new TreeMap<>();
    private final Map<String, List<String>> outdated = new TreeMap<>();
    private final Map<String, List<String>> missing = new TreeMap<>();
    private int saved;
    private int changed;
    private int unreadable;

    SavedSample(CensusArea area) {
        ServerLevel level = area.level();

        this.area = area;
        this.resolver = level.getChunkSource()
            .getGenerator()
            .getBiomeSource()
            .createUncachedResolver(level.getChunkSource().randomState());
        this.structures = new StructureSample(level);
    }

    List<String> run() {
        int total = area.chunks();

        for (int start = 0; start < total; start += BATCH) {
            Map<ChunkPos, CompletableFuture<CompoundTag>> batch = new HashMap<>();

            int end = Math.min(
                total,
                start + BATCH
            );

            for (int index = start; index < end; index++) {
                ChunkPos pos = area.chunk(index);

                batch.put(
                    pos,
                    read(pos)
                );
            }

            batch.forEach((pos, tag) -> check(
                pos,
                tag.join()
            ));
        }

        return report();
    }

    private CompletableFuture<CompoundTag> read(ChunkPos pos) {
        CollectFields fields = new CollectFields(
            new FieldSelector(
                StringTag.TYPE,
                "Status"
            ),
            new FieldSelector(
                ListTag.TYPE,
                "sections"
            ),
            new FieldSelector(
                "structures",
                CompoundTag.TYPE,
                "starts"
            )
        );

        return area.level()
            .getChunkSource()
            .chunkScanner()
            .scanChunk(
                pos,
                fields
            )
            .handle((done, error) -> {
                if (error != null) {
                    return null;
                }

                return fields.getResult() instanceof CompoundTag tag ? tag : new CompoundTag();
            });
    }

    private void check(
        ChunkPos pos,
        CompoundTag tag
    ) {
        if (tag == null) {
            unreadable++;

            return;
        }

        if (!tag.getStringOr(
            "Status",
            ""
        ).equals("minecraft:full")) {
            return;
        }

        Region region = regions.computeIfAbsent(
            new ChunkPos(
                pos.x() >> REGION_BITS,
                pos.z() >> REGION_BITS
            ),
            key -> new Region()
        );

        saved++;

        region.saved++;

        if (biomesChanged(
            pos,
            tag.getListOrEmpty("sections")
        )) {
            changed++;

            region.changed++;
        }

        compareStructures(
            pos,
            tag.getCompoundOrEmpty("structures").getCompoundOrEmpty("starts")
        );
    }

    private boolean biomesChanged(
        ChunkPos pos,
        ListTag sections
    ) {
        Map<String, Integer> found = new HashMap<>();
        int compared = 0;
        int different = 0;

        for (int index = 0; index < sections.size(); index++) {
            CompoundTag section = sections.getCompoundOrEmpty(index);
            String old = savedBiome(section.getCompoundOrEmpty("biomes"));

            if (old.isEmpty()) {
                continue;
            }

            int blockY = SectionPos.sectionToBlockCoord(section.getByteOr(
                "Y",
                (byte) 0
            ));

            String now = CensusArea.name(resolver.getNoiseBiome(
                QuartPos.fromBlock(pos.getMinBlockX()) + CELL,
                QuartPos.fromBlock(blockY) + CELL,
                QuartPos.fromBlock(pos.getMinBlockZ()) + CELL
            ));

            compared++;

            if (!old.equals(now)) {
                different++;

                found.merge(
                    old + " -> " + now,
                    1,
                    Integer::sum
                );
            }
        }

        if (different == 0 || different * 2 < compared) {
            return false;
        }

        String main = found.entrySet()
            .stream()
            .max(Map.Entry.comparingByValue())
            .orElseThrow()
            .getKey();

        swaps.merge(
            main,
            1,
            Integer::sum
        );

        return true;
    }

    private static String savedBiome(CompoundTag biomes) {
        ListTag palette = biomes.getListOrEmpty("palette");
        long[] data = biomes.getLongArray("data").orElse(null);
        int entry = 0;

        if (data != null && palette.size() > 1) {
            entry = new SimpleBitStorage(
                Mth.ceillog2(palette.size()),
                CELLS,
                data
            ).get(CELL_INDEX);
        }

        return palette.getStringOr(
            entry,
            ""
        );
    }

    private void compareStructures(
        ChunkPos pos,
        CompoundTag starts
    ) {
        TreeSet<String> before = new TreeSet<>();
        TreeSet<String> now = new TreeSet<>();
        String place = pos.getMiddleBlockX() + " " + pos.getMiddleBlockZ();

        structures.startsAt(pos).forEach(structure -> now.add(CensusArea.name(structure)));

        for (String name : starts.keySet()) {
            String id = starts.getCompoundOrEmpty(name).getStringOr(
                "id",
                "INVALID"
            );

            if (!id.equals("INVALID")) {
                before.add(name);
            }
        }

        for (String name : before) {
            add(
                now.contains(name) ? kept : outdated,
                name,
                place
            );
        }

        now.removeAll(before);

        for (String name : now) {
            add(
                missing,
                name,
                place
            );
        }
    }

    private static void add(
        Map<String, List<String>> places,
        String name,
        String place
    ) {
        places.computeIfAbsent(
            name,
            key -> new ArrayList<>()
        ).add(place);
    }

    private List<String> report() {
        List<String> lines = new ArrayList<>();

        lines.add("Saved chunks of " + area.level().dimension().identifier() + " around " + area.centerX() + ", " + area.centerZ() + ", size " + area.size());

        lines.add(saved + " finished chunks saved, " + changed + " with a different biome than the seed gives now, " + unreadable + " unreadable");

        lines.add("Biome changes, saved -> now (chunks)");

        swaps.entrySet()
            .stream()
            .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
            .forEach(entry -> lines.add("  " + entry.getValue() + "  " + entry.getKey()));

        lines.add("Areas with changed biomes (changed of saved chunks, block corners)");

        regions.entrySet()
            .stream()
            .filter(entry -> entry.getValue().changed > 0)
            .sorted((a, b) -> Integer.compare(
                b.getValue().changed,
                a.getValue().changed
            ))
            .forEach(entry -> lines.add(region(
                entry.getKey(),
                entry.getValue()
            )));

        structures(
            lines,
            "Saved structures the seed no longer places there (block x z)",
            outdated
        );

        structures(
            lines,
            "Structures the seed places now that the saved chunks lack (block x z)",
            missing
        );

        structures(
            lines,
            "Saved structures that still match the seed (block x z)",
            kept
        );

        return lines;
    }

    private static String region(
        ChunkPos pos,
        Region region
    ) {
        int x = pos.x() * REGION_BLOCKS;
        int z = pos.z() * REGION_BLOCKS;

        return "  " + region.changed + " of " + region.saved + "  " + x + " " + z + " to " + (x + REGION_BLOCKS - 1) + " " + (z + REGION_BLOCKS - 1);
    }

    private static void structures(
        List<String> lines,
        String title,
        Map<String, List<String>> places
    ) {
        lines.add(title);

        places.forEach((name, spots) -> lines.add("  " + spots.size() + "  " + name + ": " + String.join(
            ", ",
            spots
        )));
    }
}
