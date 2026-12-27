package info.mudbourn.mmsdungeons.mixin.features;

import info.mudbourn.mmsdungeons.expedition.Expeditions;
import info.mudbourn.mmsdungeons.ghost.Ghosts;
import info.mudbourn.mmsdungeons.ghost.Glimpses;
import info.mudbourn.mmsdungeons.ghost.Haunting;
import java.util.OptionalInt;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerPlayer.class)
public abstract class GhostServerPlayerMixin {

    @Inject(method = "broadcastToPlayer", at = @At("HEAD"), cancellable = true)
    private void mmsDungeons$unseen(
        ServerPlayer viewer,
        CallbackInfoReturnable<Boolean> cir
    ) {
        ServerPlayer player = (ServerPlayer) (Object) this;

        if (viewer != player && Ghosts.isGhost(player) && !Ghosts.isGhost(viewer) && !Glimpses.showing(player)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "openMenu", at = @At("HEAD"), cancellable = true)
    private void mmsDungeons$noMenus(
        MenuProvider provider,
        CallbackInfoReturnable<OptionalInt> cir
    ) {
        if (Ghosts.isGhost((ServerPlayer) (Object) this)) {
            cir.setReturnValue(OptionalInt.empty());
        }
    }

    @Inject(method = "findRespawnPositionAndUseSpawnBlock", at = @At("HEAD"), cancellable = true)
    private void mmsDungeons$riseInPlace(
        boolean consumeSpawnBlock,
        TeleportTransition.PostTeleportTransition after,
        CallbackInfoReturnable<TeleportTransition> cir
    ) {
        ServerPlayer player = (ServerPlayer) (Object) this;

        if (player.isAlive()) {
            return;
        }

        Expeditions.Haunt haunt = Expeditions.hauntOf(player.getUUID());
        Haunting.Ghost ghost = haunt == null || haunt.finished() ? null : haunt.haunting().ghost(player.getUUID());

        if (ghost != null) {
            cir.setReturnValue(new TeleportTransition(
                Expeditions.dungeonLevel(player.level().getServer()),
                ghost.pos(),
                Vec3.ZERO,
                ghost.yaw(),
                ghost.pitch(),
                TeleportTransition.DO_NOTHING
            ));
        }
    }
}
