package info.mudbourn.mmsdungeons.mixin.features;

import info.mudbourn.mmsdungeons.expedition.RunSpawns;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "fuzs.mutantmonsters.common.world.level.SeismicWave")
public abstract class RunSeismicWaveMixin {

    @Inject(
        method = "affectBlocks",
        at = @At("HEAD"),
        cancellable = true,
        require = 0
    )
    private void mmsDungeons$keepRoomsWhole(
        ServerLevel level,
        Entity entity,
        CallbackInfo info
    ) {
        if (RunSpawns.isDungeon(level)) {
            info.cancel();
        }
    }
}
