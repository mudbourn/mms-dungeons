package info.mudbourn.mmsdungeons.mixin.dungeon;

import info.mudbourn.mmsdungeons.dungeon.DungeonDimension;
import info.mudbourn.mmsdungeons.dungeon.LabyrinthSites;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.ServerLevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Lets monsters spawn in the lit rooms of the dungeon's labyrinth layers.
@Mixin(Monster.class)
public abstract class LabyrinthSpawnMixin {

    @Inject(method = "isDarkEnoughToSpawn", at = @At("HEAD"), cancellable = true)
    private static void mmsDungeons$darkInLabyrinth(
        ServerLevelAccessor level,
        BlockPos pos,
        RandomSource random,
        CallbackInfoReturnable<Boolean> cir
    ) {
        if (DungeonDimension.isDungeon(level.getLevel()) && LabyrinthSites.isSolid(pos.getX(), pos.getY(), pos.getZ())) {
            cir.setReturnValue(true);
        }
    }
}
