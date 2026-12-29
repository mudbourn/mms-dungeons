package info.mudbourn.mmsdungeons.mixin.features;

import info.mudbourn.mmsdungeons.expedition.DifficultyTiers;
import java.util.List;
import net.dungeonz.dungeon.Dungeon;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Dungeon.class)
public abstract class DungeonDifficultyMixin {

    @Inject(method = "setDungeons", at = @At("TAIL"))
    private static void mmsDungeons$spreadTiers(
        List<Dungeon> dungeons,
        CallbackInfo ci
    ) {
        dungeons.forEach(DifficultyTiers::apply);
    }
}
