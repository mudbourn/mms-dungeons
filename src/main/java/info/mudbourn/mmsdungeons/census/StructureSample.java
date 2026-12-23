package info.mudbourn.mmsdungeons.census;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.stream.IntStream;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.StructureStart;

final class StructureSample {

    private static final String STARTS = "Structures";
    private static final String SPOTS = "Structure spots used";

    private static final class Found {
        int count;
        ChunkPos nearest;
        long nearestDistance = Long.MAX_VALUE;
    }

    private static final class Spots {
        int tried;
        int used;
    }

    private final ServerLevel level;
    private final ChunkGenerator generator;
    private final ChunkGeneratorStructureState state;
    private final Registry<Structure> structures;
    private final Map<String, Spots> spots = new HashMap<>();

    StructureSample(ServerLevel level) {
        this.level = level;
        this.generator = level.getChunkSource().getGenerator();
        this.state = level.getChunkSource().getGeneratorState();
        this.structures = level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
    }

    List<Holder<Structure>> startsAt(ChunkPos pos) {
        if (setsAt(pos).isEmpty()) {
            return List.of();
        }

        ProtoChunk chunk = new ProtoChunk(
            pos,
            UpgradeData.EMPTY,
            level,
            level.palettedContainerFactory(),
            null
        );

        generator.createStructures(
            level.registryAccess(),
            state,
            level.structureManager(),
            chunk,
            level.getStructureTemplateManager(),
            level.dimension()
        );

        return chunk.getAllStarts()
            .values()
            .stream()
            .filter(StructureStart::isValid)
            .map(start -> structures.wrapAsHolder(start.getStructure()))
            .toList();
    }

    private List<Holder<StructureSet>> setsAt(ChunkPos pos) {
        return state.possibleStructureSets()
            .stream()
            .filter(set -> set.value().placement().isStructureChunk(
                state,
                pos.x(),
                pos.z()
            ))
            .toList();
    }

    void run(
        CensusArea area,
        CensusReport report
    ) {
        Map<String, Found> found = new HashMap<>();
        int chunks = area.chunks();

        state.ensureStructuresGenerated();

        List<List<Holder<Structure>>> starts = IntStream.range(
            0,
            chunks
        )
            .parallel()
            .mapToObj(index -> startsAt(area.chunk(index)))
            .toList();

        for (int index = 0; index < chunks; index++) {
            ChunkPos pos = area.chunk(index);

            for (Holder<Structure> structure : starts.get(index)) {
                record(
                    found.computeIfAbsent(
                        CensusArea.name(structure),
                        key -> new Found()
                    ),
                    pos,
                    area
                );
            }

            tally(
                pos,
                starts.get(index)
            );
        }

        write(
            report,
            found,
            chunks
        );
    }

    private void tally(
        ChunkPos pos,
        List<Holder<Structure>> starts
    ) {
        for (Holder<StructureSet> set : setsAt(pos)) {
            Spots tally = spots.computeIfAbsent(
                CensusArea.name(set),
                key -> new Spots()
            );

            boolean used = set.value()
                .structures()
                .stream()
                .anyMatch(entry -> starts.contains(entry.structure()));

            tally.tried++;

            tally.used += used ? 1 : 0;
        }
    }

    private static void record(
        Found found,
        ChunkPos pos,
        CensusArea area
    ) {
        long dx = pos.getMiddleBlockX() - area.centerX();
        long dz = pos.getMiddleBlockZ() - area.centerZ();
        long distance = dx * dx + dz * dz;

        found.count++;

        if (distance < found.nearestDistance) {
            found.nearestDistance = distance;

            found.nearest = pos;
        }
    }

    private void write(
        CensusReport report,
        Map<String, Found> found,
        int chunks
    ) {
        report.section(
            STARTS,
            "starts per 1000 chunks"
        );

        found.forEach((name, entry) -> report.value(
            STARTS,
            name,
            1000.0 * entry.count / chunks,
            entry.count + " found, nearest at " + entry.nearest.getMiddleBlockX() + ", " + entry.nearest.getMiddleBlockZ()
        ));

        TreeSet<String> missing = new TreeSet<>();

        for (Holder<StructureSet> set : state.possibleStructureSets()) {
            set.value().structures().forEach(entry -> missing.add(CensusArea.name(entry.structure())));
        }

        missing.removeAll(found.keySet());

        remark(
            report,
            "In the structure sets of this dimension but not found here: ",
            missing
        );

        remark(
            report,
            "Cannot generate in any dimension: ",
            unplaceable()
        );

        report.section(
            SPOTS,
            "percent of placement spots that get a structure"
        );

        spots.forEach((name, tally) -> report.value(
            SPOTS,
            name,
            100.0 * tally.used / tally.tried,
            tally.used + " of " + tally.tried
        ));
    }

    private TreeSet<String> unplaceable() {
        TreeSet<String> names = new TreeSet<>();

        structures.listElements()
            .forEach(structure -> names.add(CensusArea.name(structure)));

        for (ServerLevel other : level.getServer().getAllLevels()) {
            ChunkGenerator source = other.getChunkSource().getGenerator();

            for (Holder<StructureSet> set : other.getChunkSource().getGeneratorState().possibleStructureSets()) {
                set.value()
                    .structures()
                    .stream()
                    .map(StructureSet.StructureSelectionEntry::structure)
                    .filter(structure -> structure.value().biomes().stream().anyMatch(source.getBiomeSource().possibleBiomes()::contains))
                    .forEach(structure -> names.remove(CensusArea.name(structure)));
            }
        }

        return names;
    }

    private static void remark(
        CensusReport report,
        String prefix,
        TreeSet<String> names
    ) {
        if (names.isEmpty()) {
            return;
        }

        report.remark(
            STARTS,
            prefix + String.join(
                ", ",
                names
            )
        );
    }
}
