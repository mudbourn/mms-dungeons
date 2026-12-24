package info.mudbourn.mmsdungeons.mixin.features;

import com.mojang.brigadier.CommandDispatcher;
import net.dungeonz.init.CommandInit;
import net.minecraft.commands.CommandSourceStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CommandInit.class)
public abstract class DungeonzCommandMixin {

    @Inject(method = "register", at = @At("HEAD"), cancellable = true)
    private static void mms$noCommands(
        CommandDispatcher<CommandSourceStack> dispatcher,
        CallbackInfo ci
    ) {
        ci.cancel();
    }
}
