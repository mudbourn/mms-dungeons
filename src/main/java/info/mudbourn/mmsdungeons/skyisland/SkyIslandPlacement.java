package info.mudbourn.mmsdungeons.skyisland;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import info.mudbourn.mmsdungeons.MmsDungeons;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.placement.AbstractSpreadingStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;

public final class SkyIslandPlacement extends RandomSpreadStructurePlacement {

    public static final MapCodec<SkyIslandPlacement> CODEC = RecordCodecBuilder.mapCodec(
        instance -> placementCodec(instance).apply(instance, SkyIslandPlacement::new)
    );

    private static final int SPACING_CHUNKS = IslandMap.GRID / 16;

    public SkyIslandPlacement(
        Vec3i locateOffset,
        AbstractSpreadingStructurePlacement.FrequencyReductionMethod frequencyReductionMethod,
        float frequency,
        int salt,
        Optional<AbstractSpreadingStructurePlacement.ExclusionZone> exclusionZone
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
    }

    public static void register() {
        Registry.register(BuiltInRegistries.STRUCTURE_PLACEMENT, MmsDungeons.id("sky_island_cell"), CODEC);
    }

    @Override
    @SuppressWarnings("unchecked")
    public MapCodec<RandomSpreadStructurePlacement> codec() {
        return (MapCodec<RandomSpreadStructurePlacement>) (MapCodec<?>) CODEC;
    }

    @Override
    public ChunkPos getPotentialStructureChunk(long seed, int chunkX, int chunkZ) {
        IslandMap map = IslandMap.forSeed(seed);

        Optional<BlockPos> centre = map == null ? Optional.empty() : map.centreAt(chunkX << 4, chunkZ << 4);

        return centre.map(ChunkPos::containing).orElseGet(() -> new ChunkPos(chunkX, chunkZ));
    }

    @Override
    protected boolean isPlacementChunk(ChunkGeneratorStructureState state, int chunkX, int chunkZ) {
        Optional<BlockPos> centre = IslandMap.forStructures(state.randomState()).centreAt(chunkX << 4, chunkZ << 4);

        return centre.isPresent() && ChunkPos.containing(centre.get()).equals(new ChunkPos(chunkX, chunkZ));
    }
}
