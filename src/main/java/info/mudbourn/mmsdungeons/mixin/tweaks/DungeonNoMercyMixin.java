package info.mudbourn.mmsdungeons.mixin.tweaks;

import info.mudbourn.mmsdungeons.dungeon.DungeonDimension;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Lets mobs keep hunting a downed player in the Deep and the Periculum Region instead of sparing them.
@Pseudo
@Mixin(targets = "info.mudbourn.mmstweaks.revive.DownedMercy")
public abstract class DungeonNoMercyMixin {

    @Inject(method = "spares", at = @At("HEAD"), cancellable = true)
    private static void mmsDungeons$noMercyBelowSanctuary(ServerPlayer player, CallbackInfoReturnable<Boolean> cir) {
        if (DungeonDimension.isDeep(player.level(), player.blockPosition())
            || DungeonDimension.isPericulum(player.level(), player.blockPosition())) {
            cir.setReturnValue(false);
        }
    }
}
