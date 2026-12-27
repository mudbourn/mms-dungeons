package info.mudbourn.mmsdungeons.mixin.features;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import info.mudbourn.mmsdungeons.ghost.Ghosts;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.EntityGetter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(EntityGetter.class)
public interface GhostNearestMixin {

    @ModifyVariable(
        method = "getNearestPlayer(DDDDLjava/util/function/Predicate;)Lnet/minecraft/world/entity/player/Player;",
        at = @At("HEAD"),
        argsOnly = true
    )
    private Predicate<Entity> mmsDungeons$nearestLiving(Predicate<Entity> filter) {
        return entity -> !(entity instanceof Player player && Ghosts.isGhost(player))
            && (filter == null || filter.test(entity));
    }

    @ModifyExpressionValue(
        method = "hasNearbyAlivePlayer",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/level/EntityGetter;players()Ljava/util/List;"
        )
    )
    private List<? extends Player> mmsDungeons$aliveMeansLiving(List<? extends Player> players) {
        return Ghosts.withoutGhosts(players);
    }
}
