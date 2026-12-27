package info.mudbourn.mmsdungeons.mixin.features;

import info.mudbourn.mmsdungeons.expedition.Expeditions;
import net.dungeonz.dungeon.Dungeon;
import net.dungeonz.init.DimensionInit;
import net.dungeonz.util.DungeonHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(DungeonHelper.class)
public abstract class DungeonzHelperMixin {

    @Inject(method = "getCurrentDungeon", at = @At("HEAD"), cancellable = true)
    private static void mms$noClosedDungeon(
        ServerPlayer player,
        CallbackInfoReturnable<Dungeon> cir
    ) {
        if (player != null && Expeditions.plotClosed(player)) {
            cir.setReturnValue(null);
        }
    }

    @Inject(method = "teleportDungeon", at = @At("HEAD"), cancellable = true)
    private static void mms$leaveByPortal(
        ServerPlayer player,
        BlockPos portal,
        CallbackInfo ci
    ) {
        if (player.level().dimension() == DimensionInit.DUNGEON_WORLD && !Expeditions.isGhost(player)) {
            Expeditions.sendHome(player);
        }

        ci.cancel();
    }

    @Inject(method = "teleportOutOfDungeon", at = @At("HEAD"), cancellable = true)
    private static void mms$sendHome(
        ServerPlayer player,
        CallbackInfo ci
    ) {
        if (!Expeditions.isGhost(player)) {
            Expeditions.sendHome(player);
        }

        ci.cancel();
    }
}
