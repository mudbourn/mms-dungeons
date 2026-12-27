package info.mudbourn.mmsdungeons.mixin.features;

import info.mudbourn.mmsdungeons.aerialhell.AerialHellWaking;
import java.util.Optional;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.players.NameAndId;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerList.class)
public abstract class AerialHellWakingMixin {

    @Inject(method = "loadPlayerData", at = @At("RETURN"))
    private void mmsDungeons$wakeOutOfAerialHell(
        NameAndId player,
        CallbackInfoReturnable<Optional<CompoundTag>> info
    ) {
        info.getReturnValue().ifPresent(tag -> AerialHellWaking.rewrite(
            player.id(),
            tag
        ));
    }
}
