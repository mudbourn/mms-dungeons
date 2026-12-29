package info.mudbourn.mmsdungeons.mixin.features;

import info.mudbourn.mmsdungeons.expedition.RunSpawns;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class RunMobTeleportMixin {

    @Inject(
        method = "randomTeleport(DDDZLjava/util/function/Predicate;)Z",
        at = @At("HEAD"),
        cancellable = true
    )
    private void mmsDungeons$stayInRoom(
        double x,
        double y,
        double z,
        boolean particles,
        Predicate<BlockState> ground,
        CallbackInfoReturnable<Boolean> result
    ) {
        if ((Object) this instanceof Mob mob && !RunSpawns.mayTeleport(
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
