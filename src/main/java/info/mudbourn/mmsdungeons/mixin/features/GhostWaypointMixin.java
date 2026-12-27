package info.mudbourn.mmsdungeons.mixin.features;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import info.mudbourn.mmsdungeons.ghost.Ghosts;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.waypoints.WaypointTransmitter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(WaypointTransmitter.class)
public interface GhostWaypointMixin {

    @ModifyReturnValue(method = "doesSourceIgnoreReceiver", at = @At("RETURN"))
    private static boolean mmsDungeons$hideGhosts(
        boolean ignored,
        LivingEntity source,
        ServerPlayer receiver
    ) {
        return ignored || source instanceof Player ghost && Ghosts.isGhost(ghost) && !Ghosts.isGhost(receiver);
    }
}
