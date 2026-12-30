package info.mudbourn.mmsdungeons.mixin.features;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import info.mudbourn.mmsdungeons.expedition.RunBounds;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "fuzs.mutantmonsters.common.world.entity.mutant.MutantEnderman$TeleSmashGoal")
public abstract class RunMutantSmashMixin {

    @WrapOperation(
        method = "tick",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;teleportTo(DDD)V"
        ),
        require = 0
    )
    private void mmsDungeons$throwInsideRoom(
        LivingEntity target,
        double x,
        double y,
        double z,
        Operation<Void> teleport
    ) {
        Vec3 spot = RunBounds.thrown(
            target,
            x,
            y,
            z
        );

        teleport.call(
            target,
            spot.x,
            spot.y,
            spot.z
        );
    }
}
