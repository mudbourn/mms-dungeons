package info.mudbourn.mmsdungeons.mixin.dungeon;

import info.mudbourn.mmsdungeons.dungeon.AlexsCavesMobs;
import info.mudbourn.mmsdungeons.dungeon.DungeonDimension;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ServerLevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(
    value = SpawnPlacements.class,
    priority = 1100
)
public abstract class AlexsCavesSpawnRulesMixin {

    @Inject(
        method = "checkSpawnRules",
        at = @At("HEAD"),
        cancellable = true
    )
    @SuppressWarnings("unchecked")
    private static void mmsDungeons$replaceRules(
        EntityType<?> type,
        ServerLevelAccessor level,
        EntitySpawnReason reason,
        BlockPos pos,
        RandomSource random,
        CallbackInfoReturnable<Boolean> cir
    ) {
        boolean applies = reason == EntitySpawnReason.NATURAL
            && AlexsCavesMobs.owns(type)
            && DungeonDimension.isDungeon(level.getLevel());

        if (!applies) {
            return;
        }

        if (!AlexsCavesMobs.hasRoom(
            type,
            level.getLevel(),
            pos
        )) {
            cir.setReturnValue(false);
            return;
        }

        if (AlexsCavesMobs.replacesRules(type)) {
            cir.setReturnValue(AlexsCavesMobs.maySpawn(
                (EntityType<? extends Mob>) type,
                level,
                reason,
                pos,
                random
            ));
        }
    }

    @Inject(
        method = "isSpawnPositionOk",
        at = @At("HEAD"),
        cancellable = true
    )
    private static void mmsDungeons$allowOwnFluid(
        EntityType<?> type,
        LevelReader level,
        BlockPos pos,
        CallbackInfoReturnable<Boolean> cir
    ) {
        if (AlexsCavesMobs.inOwnFluid(
            type,
            level,
            pos
        )) {
            cir.setReturnValue(true);
        }
    }
}
