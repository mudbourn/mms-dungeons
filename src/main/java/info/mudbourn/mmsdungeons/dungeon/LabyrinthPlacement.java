package info.mudbourn.mmsdungeons.dungeon;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import info.mudbourn.mmsdungeons.MmsDungeons;
import java.util.Optional;
import net.minecraft.core.Registry;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.placement.AbstractSpreadingStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;

// One start on the start chunk of every labyrinth site whose given layer exists.
public final class LabyrinthPlacement extends RandomSpreadStructurePlacement {

    public static final MapCodec<LabyrinthPlacement> CODEC = RecordCodecBuilder.mapCodec(
        instance -> placementCodec(instance)
            .and(DddRuin.Level.CODEC.fieldOf("layer").forGetter(placement -> placement.layer))
            .apply(instance, LabyrinthPlacement::new)
    );

    private static final int SPACING_CHUNKS = LabyrinthSites.SPACING / 16;

    private final DddRuin.Level layer;

    public LabyrinthPlacement(
        Vec3i locateOffset,
        AbstractSpreadingStructurePlacement.FrequencyReductionMethod frequencyReductionMethod,
        float frequency,
        int salt,
        Optional<AbstractSpreadingStructurePlacement.ExclusionZone> exclusionZone,
        DddRuin.Level layer
    ) {
        super(
            locateOffset,
            frequencyReductionMethod,
            frequency,
            salt,
            exclusionZone,
            SPACING_CHUNKS,
            SPACING_CHUNKS - 1,
            RandomSpreadType.LINEAR
        );
        this.layer = layer;
    }

    public static void register() {
        Registry.register(BuiltInRegistries.STRUCTURE_PLACEMENT, MmsDungeons.id("labyrinth_cell"), CODEC);
    }

    @Override
    @SuppressWarnings("unchecked")
    public MapCodec<RandomSpreadStructurePlacement> codec() {
        return (MapCodec<RandomSpreadStructurePlacement>) (MapCodec<?>) CODEC;
    }

    // The center chunk of the site nearest the given chunk.
    @Override
    public ChunkPos getPotentialStructureChunk(long seed, int chunkX, int chunkZ) {
        return LabyrinthSites.startChunk(seed, LabyrinthSites.nearest(seed, chunkX << 4, chunkZ << 4), layer);
    }

    // Whether the site has the layer built together with this one.
    private boolean paired(LabyrinthSites.Site site) {
        DddRuin.Level below = layer.pairedBelow();
        return below != null && LabyrinthSites.present(site, below);
    }

    @Override
    protected boolean isPlacementChunk(ChunkGeneratorStructureState state, int chunkX, int chunkZ) {
        LabyrinthSites.Site site = LabyrinthSites.siteAt(state.getLevelSeed(), chunkX << 4, chunkZ << 4);
        return site != null
            && LabyrinthSites.startChunk(state.getLevelSeed(), site, layer).equals(new ChunkPos(chunkX, chunkZ))
            && (LabyrinthSites.present(site, layer) || paired(site));
    }
}
