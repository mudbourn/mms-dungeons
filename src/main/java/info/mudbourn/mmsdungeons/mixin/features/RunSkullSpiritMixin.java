package info.mudbourn.mmsdungeons.mixin.features;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import info.mudbourn.mmsdungeons.expedition.RunSpawns;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "fuzs.mutantmonsters.common.world.entity.SkullSpirit")
public abstract class RunSkullSpiritMixin {

    @WrapOperation(
        method = "tick",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;destroyBlock(Lnet/minecraft/core/BlockPos;Z)Z"
        ),
        require = 0
    )
    private boolean mmsDungeons$keepRoomsWhole(
        Level level,
        BlockPos pos,
        boolean drops,
        Operation<Boolean> destroy
    ) {
        return !RunSpawns.isDungeon(level) && destroy.call(
            level,
            pos,
            drops
        );
    }
}
