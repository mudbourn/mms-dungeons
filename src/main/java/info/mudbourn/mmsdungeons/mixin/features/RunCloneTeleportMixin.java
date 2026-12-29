package info.mudbourn.mmsdungeons.mixin.features;

import info.mudbourn.mmsdungeons.expedition.RunSpawns;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "fuzs.mutantmonsters.common.util.EntityUtil")
public abstract class RunCloneTeleportMixin {

    @Inject(
        method = "teleportTo",
        at = @At("HEAD"),
        cancellable = true,
        require = 0
    )
    private static void mmsDungeons$stayInRoom(
        Mob mob,
        double x,
        double y,
        double z,
        CallbackInfoReturnable<Boolean> result
    ) {
        if (!RunSpawns.mayTeleport(
            mob,
            BlockPos.containing(
                x,
                y,
                z
            )
        )) {
            result.setReturnValue(false);
        }
    }
}
