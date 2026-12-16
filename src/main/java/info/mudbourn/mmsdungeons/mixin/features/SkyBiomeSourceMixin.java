package info.mudbourn.mmsdungeons.mixin.features;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import info.mudbourn.mmsdungeons.skyisland.SkyBiomes;
import java.util.Map;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(MultiNoiseBiomeSource.class)
public abstract class SkyBiomeSourceMixin {

    @Unique
    private final Map<Identifier, Holder<Biome>> mmsDungeons$cache = SkyBiomes.newCache();

    @Unique
    private Boolean mmsDungeons$overworld;

    @ModifyReturnValue(method = "collectPossibleBiomes", at = @At("RETURN"))
    private Stream<Holder<Biome>> mmsDungeons$addAbyssal(Stream<Holder<Biome>> biomes) {
        return SkyBiomes.withAbyssal(biomes);
    }

    @WrapMethod(method = "createResolver")
    private BiomeResolver mmsDungeons$skyResolver(Climate.Sampler sampler, Operation<BiomeResolver> original) {
        return mmsDungeons$wrap(sampler, original.call(sampler));
    }

    @WrapMethod(method = "createResolverForChunk")
    private BiomeResolver mmsDungeons$skyChunk(
        Climate.Sampler sampler,
        int minX,
        int minY,
        int minZ,
        int sizeX,
        int sizeY,
        int sizeZ,
        Operation<BiomeResolver> original
    ) {
        return mmsDungeons$wrap(sampler, original.call(sampler, minX, minY, minZ, sizeX, sizeY, sizeZ));
    }

    @Unique
    private BiomeResolver mmsDungeons$wrap(Climate.Sampler sampler, BiomeResolver resolver) {
        if (mmsDungeons$overworld == null) {
            mmsDungeons$overworld = SkyBiomes.isOverworld(((BiomeSource) (Object) this).possibleBiomes());
        }

        if (!mmsDungeons$overworld) {
            return resolver;
        }

        return SkyBiomes.wrap(sampler, resolver, mmsDungeons$cache);
    }
}
