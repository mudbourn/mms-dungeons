package info.mudbourn.mmsdungeons.dungeon;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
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
import net.minecraft.world.level.levelgen.densityfunction.ScopedDensityBuffer;

public record NearOnly(
    DensityFunction distance,
    float reach,
    DensityFunction near,
    float beyond
) implements DensityFunction {

    public static final MapCodec<NearOnly> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
        DensityFunction.CODEC.fieldOf("distance").forGetter(NearOnly::distance),
        Codec.FLOAT.fieldOf("reach").forGetter(NearOnly::reach),
        DensityFunction.CODEC.fieldOf("near").forGetter(NearOnly::near),
        Codec.FLOAT.fieldOf("beyond").forGetter(NearOnly::beyond)
    ).apply(instance, NearOnly::new));

    public static void register() {
        Registry.register(
            BuiltInRegistries.DENSITY_FUNCTION_TYPE,
            MmsDungeons.id("near_only"),
            CODEC
        );
    }

    @Override
    public DensitySampler compileSampler(CompileContext context) {
        return new Sampler(
            distance.compileSampler(context),
            reach,
            near.compileSampler(context),
            beyond
        );
    }

    @Override
    public DensityFunction rewriteChildren(DfRewriteRule rule) {
        return new NearOnly(
            rule.rewrite(distance),
            reach,
            rule.rewrite(near),
            beyond
        );
    }

    @Override
    public Interval range() {
        return Interval.INFINITE;
    }

    @Override
    public int domainAxes() {
        return ALL_AXES;
    }

    @Override
    public MapCodec<? extends DensityFunction> codec() {
        return CODEC;
    }

    private record Sampler(
        DensitySampler distance,
        float reach,
        DensitySampler near,
        float beyond
    ) implements DensitySampler {

        @Override
        public void sampleVolume(
            SamplerContext context,
            DensityBuffer buffer,
            DensityVolume volume
        ) {
            distance.sampleVolume(
                context,
                buffer,
                volume
            );

            int height = volume.sizeY();
            int lowest = height;
            int highest = -1;
            for (int index = 0; index < buffer.size(); index++) {
                if (buffer.get(index) < reach) {
                    lowest = Math.min(lowest, index % height);
                    highest = Math.max(highest, index % height);
                }
            }

            if (highest < 0) {
                buffer.fill(beyond);
                return;
            }

            DensityVolume band = new DensityVolume(
                volume.sizeX(),
                highest - lowest + 1,
                volume.sizeZ(),
                volume.minBlockX(),
                volume.blockY(lowest),
                volume.minBlockZ(),
                volume.stepBlockX(),
                volume.stepBlockY(),
                volume.stepBlockZ()
            );
            try (ScopedDensityBuffer shape = context.acquireBuffer(band)) {
                near.sampleVolume(
                    context,
                    shape,
                    band
                );
                for (int index = 0; index < buffer.size(); index++) {
                    boolean reached = buffer.get(index) < reach;
                    int inBand = index / height * band.sizeY() + index % height - lowest;
                    buffer.set(index, reached ? shape.get(inBand) : beyond);
                }
            }
        }

        @Override
        public float sampleValue(
            SamplerContext context,
            int x,
            int y,
            int z
        ) {
            float away = distance.sampleValue(
                context,
                x,
                y,
                z
            );
            return away < reach ? near.sampleValue(
                context,
                x,
                y,
                z
            ) : beyond;
        }
    }
}
