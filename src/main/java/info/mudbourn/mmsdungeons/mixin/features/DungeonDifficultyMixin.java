package info.mudbourn.mmsdungeons.mixin.features;

import java.util.List;
import net.dungeonz.dungeon.Dungeon;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Dungeon.class)
public abstract class DungeonDifficultyMixin {

    @Inject(method = "setDungeons", at = @At("TAIL"))
    private static void mmsDungeons$softenExtremeMobs(
        List<Dungeon> dungeons,
        CallbackInfo ci
    ) {
        for (Dungeon dungeon : dungeons) {
            if (dungeon.getDungeonTypeId().equals("temple_dungeon")) {
                dungeon.getDifficultyMobHealthModificatorMap().put(
                    "extreme",
                    6.0F
                );

                dungeon.getDifficultyMobDamageModificatorMap().put(
                    "extreme",
                    4.0F
                );
            }
        }
    }
}
