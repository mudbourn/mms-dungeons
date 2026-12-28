package info.mudbourn.mmsdungeons.mixin.features;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import info.mudbourn.mmsdungeons.client.expedition.RunLoadingView;
import net.minecraft.client.multiplayer.LevelLoadTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LevelLoadTracker.class)
public abstract class RunLoadingTrackerMixin {

    @ModifyReturnValue(method = "isLevelReady", at = @At("RETURN"))
    private boolean mmsDungeons$waitForDungeon(boolean ready) {
        return ready && RunLoadingView.ready();
    }
}
