package info.mudbourn.mmsdungeons.census;

import it.unimi.dsi.fastutil.objects.Object2LongMap;
import it.unimi.dsi.fastutil.objects.Object2LongOpenHashMap;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;
import java.util.stream.IntStream;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;

final class BiomeSample {

    private static final int Y_STEP = 16;
    private static final float HARSH_TEMPERATURE_GAP = 0.7F;
    private static final String SURFACE = "Surface biomes";
    private static final String BORDERS = "Harsh surface borders";
    private static final String TERRAIN = "Terrain";

    private record Column(
        int height,
        Holder<Biome> biome
    ) {}

    private final CensusArea area;
    private final CensusReport report;
    private final ChunkGenerator generator;
    private final RandomState state;
    private final BiomeResolver resolver;
    private final TreeSet<String> seen = new TreeSet<>();

    BiomeSample(
        CensusArea area,
        CensusReport report
    ) {
        this.area = area;
        this.report = report;
        this.generator = area.level().getChunkSource().getGenerator();
        this.state = area.level().getChunkSource().randomState();
        this.resolver = generator.getBiomeSource().createUncachedResolver(state);
    }

    void run() {
        if (area.hasOpenSurface()) {
            surface();
        }

        for (CensusArea.Band band : CensusArea.bands(area.level())) {
            volume(band);
        }
    }

    private Holder<Biome> biome(
        int x,
        int y,
        int z
    ) {
        return resolver.getNoiseBiome(
            QuartPos.fromBlock(x),
            QuartPos.fromBlock(y),
            QuartPos.fromBlock(z)
        );
    }

    private void volume(CensusArea.Band band) {
        Map<Holder<Biome>, LongAdder> found = new ConcurrentHashMap<>();
        Object2LongMap<String> counts = new Object2LongOpenHashMap<>();
        String title = "Biomes, " + band.name() + " Y " + band.minY() + " to " + band.maxY();
        int columns = area.columns();

        IntStream.range(
            0,
            columns * columns
        )
            .parallel()
            .forEach(column -> {
                int x = area.columnX(column % columns);
                int z = area.columnZ(column / columns);

                for (int y = band.minY(); y <= band.maxY(); y += Y_STEP) {
                    Holder<Biome> biome = biome(
                        x,
                        y,
                        z
                    );

                    found.computeIfAbsent(
                        biome,
                        key -> new LongAdder()
                    ).increment();
                }
            });

        found.forEach((biome, samples) -> counts.put(
            CensusArea.name(biome),
            samples.sum()
        ));

        shares(
            title,
            counts,
            counts.values().longStream().sum()
        );

        seen.addAll(counts.keySet());

        TreeSet<String> missing = new TreeSet<>();

        generator.getBiomeSource().possibleBiomes().forEach(biome -> missing.add(CensusArea.name(biome)));

        missing.removeAll(seen);

        if (!missing.isEmpty()) {
            report.remark(
                title,
                "Possible in this dimension but not found so far: " + String.join(
                    ", ",
                    missing
                )
            );
        }
    }

    private Column column(int index) {
        int columns = area.columns();
        int x = area.columnX(index % columns);
        int z = area.columnZ(index / columns);
        int height = generator.getBaseHeight(
            x,
            z,
            Heightmap.Types.OCEAN_FLOOR_WG,
            area.level(),
            state
        );

        if (height <= area.level().getMinY()) {
            return new Column(
                height,
                null
            );
        }

        int surface = Math.max(
            height,
            generator.getSeaLevel()
        );

        return new Column(
            height,
            biome(
                x,
                surface,
                z
            )
        );
    }

    private void surface() {
        Object2LongMap<String> counts = new Object2LongOpenHashMap<>();
        Object2LongMap<String> mods = new Object2LongOpenHashMap<>();
        Object2LongMap<String> runs = new Object2LongOpenHashMap<>();
        Object2LongMap<String> heightSums = new Object2LongOpenHashMap<>();
        Object2LongMap<String> harsh = new Object2LongOpenHashMap<>();
        int columns = area.columns();
        int seaLevel = generator.getSeaLevel();
        List<Column> samples = IntStream.range(
            0,
            columns * columns
        )
            .parallel()
            .mapToObj(this::column)
            .toList();
        int[] heights = new int[samples.size()];
        int land = 0;
        long underwater = 0;
        long borders = 0;

        for (int row = 0; row < columns; row++) {
            Holder<Biome> previous = null;

            for (int column = 0; column < columns; column++) {
                Column sample = samples.get(row * columns + column);
                Holder<Biome> biome = sample.biome();
                int height = sample.height();

                if (biome == null) {
                    previous = null;

                    continue;
                }

                String name = CensusArea.name(biome);

                heights[land++] = height;

                underwater += height < seaLevel ? 1 : 0;

                count(
                    counts,
                    name
                );

                count(
                    mods,
                    name.substring(
                        0,
                        Math.max(
                            0,
                            name.indexOf(':')
                        )
                    )
                );

                heightSums.mergeLong(
                    name,
                    height,
                    Long::sum
                );

                if (!biome.equals(previous)) {
                    count(
                        runs,
                        name
                    );
                }

                if (previous != null && !biome.equals(previous)) {
                    borders++;

                    if (isHarsh(
                        previous,
                        biome
                    )) {
                        count(
                            harsh,
                            pair(
                                CensusArea.name(previous),
                                name
                            )
                        );
                    }
                }

                previous = biome;
            }
        }

        terrain(
            Arrays.copyOf(
                heights,
                land
            ),
            underwater,
            heights.length
        );

        shares(
            "Surface biomes by mod",
            mods,
            land
        );

        report.section(
            SURFACE,
            "percent of the surface"
        );

        for (Object2LongMap.Entry<String> entry : counts.object2LongEntrySet()) {
            String name = entry.getKey();
            long hits = entry.getLongValue();

            report.value(
                SURFACE,
                name,
                100.0 * hits / land,
                "about " + hits * area.step() / runs.getLong(name) + " blocks across, mean ground Y " + heightSums.getLong(name) / hits
            );
        }

        shares(
            BORDERS,
            harsh,
            borders
        );

        report.remark(
            BORDERS,
            "Share of all biome borders where the base temperature jumps by " + HARSH_TEMPERATURE_GAP + " or more"
        );

        seen.addAll(counts.keySet());
    }

    private void terrain(
        int[] heights,
        long underwater,
        int columns
    ) {
        report.section(
            TERRAIN,
            "ground Y, or percent where stated"
        );

        if (heights.length == 0) {
            report.remark(
                TERRAIN,
                "No ground found"
            );

            return;
        }

        Arrays.sort(heights);

        for (int percentile : new int[] {5, 25, 50, 75, 95}) {
            report.value(
                TERRAIN,
                percentile + "% of the ground is at or below this Y",
                heights[(heights.length - 1) * percentile / 100],
                ""
            );
        }

        report.value(
            TERRAIN,
            "percent of the ground under sea level",
            100.0 * underwater / heights.length,
            ""
        );

        report.value(
            TERRAIN,
            "percent of columns with no ground",
            100.0 * (columns - heights.length) / columns,
            ""
        );
    }

    private void shares(
        String title,
        Object2LongMap<String> counts,
        long total
    ) {
        report.section(
            title,
            "percent"
        );

        for (Object2LongMap.Entry<String> entry : counts.object2LongEntrySet()) {
            report.value(
                title,
                entry.getKey(),
                100.0 * entry.getLongValue() / total,
                ""
            );
        }
    }

    private static boolean isHarsh(
        Holder<Biome> a,
        Holder<Biome> b
    ) {
        return Math.abs(a.value().getBaseTemperature() - b.value().getBaseTemperature()) >= HARSH_TEMPERATURE_GAP;
    }

    private static String pair(
        String a,
        String b
    ) {
        return a.compareTo(b) < 0 ? a + " | " + b : b + " | " + a;
    }

    private static void count(
        Object2LongMap<String> counts,
        String name
    ) {
        counts.mergeLong(
            name,
            1L,
            Long::sum
        );
    }
}
