package info.mudbourn.mmsdungeons.mixin.features;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import info.mudbourn.mmsdungeons.expedition.RunSpawns;
import net.dungeonz.dungeon.Dungeon;
import net.dungeonz.dungeon.DungeonPlacementHandler;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(DungeonPlacementHandler.class)
public abstract class DungeonPlacementHandlerMixin {

    @WrapMethod(method = "strengthenMob")
    private static void mmsDungeons$strengthenForRun(
        Mob mob,
        Dungeon dungeon,
        String difficulty,
        boolean boss,
        Operation<Void> original
    ) {
        if (!boss) {
            RunSpawns.fitBody(mob);
        }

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
