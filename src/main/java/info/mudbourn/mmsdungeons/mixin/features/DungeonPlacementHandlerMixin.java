package info.mudbourn.mmsdungeons.mixin.features;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import info.mudbourn.mmsdungeons.expedition.RunSpawns;
import net.dungeonz.dungeon.Dungeon;
import net.dungeonz.dungeon.DungeonPlacementHandler;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(DungeonPlacementHandler.class)
public abstract class DungeonPlacementHandlerMixin {

    @WrapOperation(
        method = "refreshDungeon",
        at = @At(
            value = "INVOKE",
            target = "Lnet/dungeonz/dungeon/DungeonPlacementHandler;createMob(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/EntityType;Lnet/minecraft/nbt/CompoundTag;)Lnet/minecraft/world/entity/Mob;",
            ordinal = 1
        )
    )
    private static Mob mmsDungeons$drawnBoss(
        ServerLevel level,
        EntityType<?> type,
        CompoundTag tag,
        Operation<Mob> original
    ) {
        EntityType<?> drawn = RunSpawns.bossType(type);

        return original.call(
            level,
            drawn,
            drawn == type ? tag : new CompoundTag()
        );
    }

    @WrapOperation(
        method = "refreshDungeon",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z",
            ordinal = 1
        )
    )
    private static boolean mmsDungeons$bossAdded(
        ServerLevel level,
        Entity boss,
        Operation<Boolean> original
    ) {
        boolean added = original.call(
            level,
            boss
        );

        if (added) {
            RunSpawns.bossAdded();
        }

        return added;
    }

    @WrapMethod(method = "strengthenMob")
    private static void mmsDungeons$strengthenForRun(
        Mob mob,
        Dungeon dungeon,
        String difficulty,
        boolean boss,
        Operation<Void> original
    ) {
        if (!boss || !RunSpawns.strengthenBoss(
            mob,
            difficulty
        )) {
            original.call(
                mob,
                dungeon,
                difficulty,
                boss
            );
        }

        RunSpawns.scaleForGroup(mob);
    }
}
