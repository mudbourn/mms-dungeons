package info.mudbourn.mmsdungeons.mixin.features;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import info.mudbourn.mmsdungeons.ghost.Ghosts;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "net.minecraft.world.level.block.entity.trialspawner.PlayerDetector$EntitySelector$1")
public abstract class GhostDetectorMixin {

    @ModifyReturnValue(method = "getPlayers", at = @At("RETURN"))
    private List<ServerPlayer> mmsDungeons$skipGhosts(List<ServerPlayer> players) {
        return Ghosts.withoutGhosts(players);
    }
}
