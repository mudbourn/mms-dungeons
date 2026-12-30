package info.mudbourn.mmsdungeons.dungeon;

import com.mojang.serialization.MapCodec;
import info.mudbourn.mmsdungeons.MmsDungeons;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Interval;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.DfRewriteRule;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;

public record RegionFloor() implements DensityFunction {

    public static final MapCodec<RegionFloor> CODEC = MapCodec.unit(new RegionFloor());
    static final int COUNT = 4;
    private static final double CARVE_GAP = 7.0;
    private static final double CARVE_WAVE = 1.5;
    private static final float HIGHEST = DungeonDimension.SANCTUARY_BOTTOM - 0.5F;
    private static final float REGION_HEIGHT = DungeonDimension.PERICULUM_TOP - DungeonDimension.MIDDLE_TOP;

    public static void register() {
        Registry.register(
            BuiltInRegistries.DENSITY_FUNCTION_TYPE,
            MmsDungeons.id("region_floor"),
            CODEC
        );
    }

    static int nearest(int y) {
        return Math.clamp(
            Math.round((HIGHEST - y) / REGION_HEIGHT),
            0,
            COUNT - 1
        );
    }

    static float height(int floor) {
        return HIGHEST - floor * REGION_HEIGHT;
    }

    public static boolean blocksCarving(
        int x,
        int y,
        int z
    ) {
        double wave = Math.sin(x * 0.21 + z * 0.13) + Math.sin(z * 0.17 - x * 0.09);
        return distance(y) < CARVE_GAP + wave * CARVE_WAVE;
    }

    private static float distance(int y) {
        return Math.abs(y - height(nearest(y)));
    }

    @Override
    public DensitySampler compileSampler(CompileContext context) {
        return new Sampler();
    }

    @Override
    public DensityFunction rewriteChildren(DfRewriteRule rule) {
        return this;
    }

    @Override
    public Interval range() {
        return Interval.INFINITE;
    }

    @Override
    public int domainAxes() {
        return AXIS_Y;
    }

    @Override
    public MapCodec<? extends DensityFunction> codec() {
        return CODEC;
    }

    private record Sampler() implements DensitySampler {

        @Override
        public void sampleVolume(
            SamplerContext context,
            DensityBuffer buffer,
            DensityVolume volume
        ) {
            DensitySampler.sampleVolumeNaive(
                context,
                buffer,
                volume,
                this
            );
        }

        @Override
        public float sampleValue(
            SamplerContext context,
            int x,
            int y,
            int z
        ) {
            return distance(y);
        }
    }
}
