package info.mudbourn.mmsdungeons.mixin.features;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import info.mudbourn.mmsdungeons.guild.GuildNames;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(
    value = ServerPlayer.class,
    priority = 900
)
public abstract class PlayerListNameMixin {

    @ModifyReturnValue(
        method = "getTabListDisplayName",
        at = @At("RETURN")
    )
    private Component mmsDungeons$guildTag(Component name) {
        return GuildNames.playerList(
            (ServerPlayer) (Object) this,
            name
        );
    }
}
