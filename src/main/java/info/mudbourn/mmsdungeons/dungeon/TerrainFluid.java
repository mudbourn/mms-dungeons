package info.mudbourn.mmsdungeons.dungeon;

import info.mudbourn.mmsdungeons.mixin.dungeon.NoiseGeneratorAccessor;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.Beardifier;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.NoiseSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;

// Reads whether the aquifers flood an open block with water or lava, without touching the world.
public final class TerrainFluid {

    private final RandomState randomState;
    private final DensityFunction density;
    private final NoiseGeneratorSettings settings;
    private final Aquifer.FluidPicker picker;
    private final Long2ObjectMap<Aquifer> aquifers = new Long2ObjectOpenHashMap<>();

    public TerrainFluid(ChunkGenerator generator, RandomState randomState) {
        this.randomState = randomState;
        this.density = TerrainAir.finalDensity(randomState);
        if (generator instanceof NoiseBasedChunkGenerator noise) {
            this.settings = noise.generatorSettings().value();
            this.picker = ((NoiseGeneratorAccessor) (Object) noise).mmsDungeons$fluidPicker().get();
        } else {
            this.settings = null;
            this.picker = null;
        }
    }

    public boolean isLiquid(int x, int y, int z) {
        if (this.settings == null) {
            return false;
        }
        double value = this.randomState.sampleBlockValueUncached(this.density, x, y, z);
        if (value > 0.0) {
            return false;
        }
        BlockState state = aquifer(x, z).computeSubstance(x, y, z, value);
        return state != null && !state.isAir();
    }

    private Aquifer aquifer(int x, int z) {
        long key = ChunkPos.pack(x >> 4, z >> 4);
        return this.aquifers.computeIfAbsent(key, unused -> {
            NoiseSettings noise = this.settings.noiseSettings();
            DensityVolume volume = new DensityVolume(16, noise.height(), 16, x & ~15, noise.minY(), z & ~15);
            return new NoiseChunk(this.randomState, Beardifier.EMPTY, this.settings, this.picker, Blender.empty(), volume).aquifer();
        });
    }
}
