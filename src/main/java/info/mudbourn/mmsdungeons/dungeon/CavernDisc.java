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

// Signed distance in blocks to a cavern's disc: negative inside, zero at the rim.
public record CavernDisc(float radius, int bottom, int top, float rounding) implements DensityFunction {

    public static final MapCodec<CavernDisc> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
        Codec.FLOAT.fieldOf("radius").forGetter(CavernDisc::radius),
        Codec.INT.fieldOf("bottom").forGetter(CavernDisc::bottom),
        Codec.INT.fieldOf("top").forGetter(CavernDisc::top),
        Codec.FLOAT.optionalFieldOf("rounding", 0.0F).forGetter(CavernDisc::rounding)
    ).apply(instance, CavernDisc::new));

    // Distance past which the exact value no longer matters to any user of the disc.
    private static final float FAR = 8.0F;

    public static void register() {
        Registry.register(BuiltInRegistries.DENSITY_FUNCTION_TYPE, MmsDungeons.id("cavern_disc"), CODEC);
    }

    @Override
    public DensitySampler compileSampler(CompileContext context) {
        return new Sampler(this);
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
        return ALL_AXES;
    }

    @Override
    public MapCodec<? extends DensityFunction> codec() {
        return CODEC;
    }

    private record Sampler(CavernDisc disc) implements DensitySampler {

        // Fills the volume one column at a time so the cavern center is looked up once per column.
        @Override
        public void sampleVolume(SamplerContext context, DensityBuffer buffer, DensityVolume volume) {
            int sizeY = volume.sizeY();
            int index = 0;
            for (int iz = 0; iz < volume.sizeZ(); iz++) {
                int z = volume.blockZ(iz);
                for (int ix = 0; ix < volume.sizeX(); ix++) {
                    float horizontal = (float) CavernGrid.distanceToCenter(volume.blockX(ix), z) - disc.radius;
                    for (int iy = 0; iy < sizeY; iy++) {
                        buffer.set(index++, sample(volume.blockY(iy), horizontal));
                    }
                }
            }
        }

        @Override
        public float sampleValue(SamplerContext context, int x, int y, int z) {
            float vertical = Math.max(disc.bottom - y, y - disc.top);
            if (vertical >= FAR) {
                return vertical;
            }
            return sample(y, (float) CavernGrid.distanceToCenter(x, z) - disc.radius);
        }

        private float sample(int y, float horizontal) {
            float vertical = Math.max(disc.bottom - y, y - disc.top);
            if (vertical >= FAR) {
                return vertical;
            }
            float r = disc.rounding;
            if (r <= 0.0F) {
                return Math.max(vertical, horizontal);
            }
            // Rounded edge where the wall meets the floor and roof.
            float h = horizontal + r;
            float v = vertical + r;
            float outside = (float) Math.sqrt(Math.max(h, 0.0F) * Math.max(h, 0.0F) + Math.max(v, 0.0F) * Math.max(v, 0.0F));
            return outside + Math.min(Math.max(h, v), 0.0F) - r;
        }
    }
}
