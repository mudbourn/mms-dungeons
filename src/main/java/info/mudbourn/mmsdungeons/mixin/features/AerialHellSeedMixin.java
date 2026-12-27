package info.mudbourn.mmsdungeons.mixin.features;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import fr.factionbedrock.aerialhell.Registry.Worldgen.AerialHellDimensions;
import info.mudbourn.mmsdungeons.aerialhell.AerialHellRegrowth;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.levelgen.WorldOptions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerLevel.class)
public abstract class AerialHellSeedMixin {

    @Unique
    private boolean mmsDungeons$regrown() {
        ServerLevel level = (ServerLevel) (Object) this;

        return AerialHellRegrowth.generation() > 0
            && level.dimension().equals(AerialHellDimensions.AERIAL_HELL_DIMENSION);
    }

    @Inject(method = "getSeed", at = @At("HEAD"), cancellable = true)
    private void mmsDungeons$aerialSeed(CallbackInfoReturnable<Long> info) {
        if (mmsDungeons$regrown()) {
            info.setReturnValue(AerialHellRegrowth.seed());
        }
    }

    @WrapOperation(method = "<init>", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/levelgen/WorldOptions;seed()J"))
    private long mmsDungeons$aerialStructureSeed(
        WorldOptions options,
        Operation<Long> original
    ) {
        if (!mmsDungeons$regrown()) {
            return original.call(options);
        }

        ((LevelBiomeAccessor) this).mmsDungeons$setBiomeManager(new BiomeManager(
            (ServerLevel) (Object) this,
            BiomeManager.obfuscateSeed(AerialHellRegrowth.seed())
        ));

        return AerialHellRegrowth.seed();
    }
}
