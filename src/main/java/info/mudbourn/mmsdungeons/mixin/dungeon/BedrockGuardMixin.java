package info.mudbourn.mmsdungeons.mixin.dungeon;

import info.mudbourn.mmsdungeons.dungeon.DungeonDimension;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(WorldGenRegion.class)
public abstract class BedrockGuardMixin {

    // Keep features and structures out of the bedrock floor and roof //

        @Inject(
            method = "setBlock",
            at = @At("HEAD"),
            cancellable = true
        )
        private void mmsDungeons$keepBedrock(
            BlockPos pos,
            BlockState state,
            int flags,
            int limit,
            CallbackInfoReturnable<Boolean> cir
        ) {
            WorldGenRegion region = (WorldGenRegion) (Object) this;

            if ((pos.getY() > DungeonDimension.TOP || pos.getY() < DungeonDimension.BOTTOM)
                && DungeonDimension.isDungeon(region.getLevel())) {
                cir.setReturnValue(false);
            }
        }

    // END //
}
