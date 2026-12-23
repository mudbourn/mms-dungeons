package info.mudbourn.mmsdungeons.mixin.dungeon;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "hexagonnico.undergroundworlds.integration.IntegrationUtils")
public abstract class UndergroundWorldsRegionMixin {

    @Inject(
        method = "registerTerraBlenderRegion",
        at = @At("HEAD"),
        cancellable = true
    )
    private static void mmsDungeons$skipOverworldRegion(CallbackInfo ci) {
        ci.cancel();
    }
}
