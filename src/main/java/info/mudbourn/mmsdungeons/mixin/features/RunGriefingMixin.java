package info.mudbourn.mmsdungeons.mixin.features;

import info.mudbourn.mmsdungeons.expedition.RunSpawns;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "fuzs.puzzleslib.common.api.util.v1.EntityHelper")
public abstract class RunGriefingMixin {

    @Inject(
        method = "isMobGriefingAllowed",
        at = @At("HEAD"),
        cancellable = true,
        require = 0
    )
    private static void mmsDungeons$keepRoomsWhole(
        ServerLevel level,
        Entity entity,
        CallbackInfoReturnable<Boolean> result
    ) {
        if (RunSpawns.isDungeon(level)) {
            result.setReturnValue(false);
        }
    }
}
