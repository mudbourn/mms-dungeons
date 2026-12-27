package info.mudbourn.mmsdungeons.mixin.features;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import info.mudbourn.mmsdungeons.ghost.Ghosts;
import java.util.List;
import net.dungeonz.block.logic.DungeonSpawnerLogic;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(DungeonSpawnerLogic.class)
public abstract class GhostSpawnerMixin {

    @ModifyExpressionValue(
        method = "isPlayerInRange(Lnet/minecraft/world/level/EntityGetter;DDDD)Z",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/level/EntityGetter;players()Ljava/util/List;"
        )
    )
    private List<? extends Player> mmsDungeons$onlyLiving(List<? extends Player> players) {
        return Ghosts.withoutGhosts(players);
    }
}
