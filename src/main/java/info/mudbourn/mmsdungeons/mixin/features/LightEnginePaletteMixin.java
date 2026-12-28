package info.mudbourn.mmsdungeons.mixin.features;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.lang.invoke.VarHandle;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.MissingPaletteEntryException;
import net.minecraft.world.level.lighting.LightEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(LightEngine.class)
public abstract class LightEnginePaletteMixin {

    @Unique
    private static final int MMS_DUNGEONS$READ_ATTEMPTS = 10_000;

    @WrapMethod(method = "getState")
    private BlockState mmsDungeons$waitForPalette(
        BlockPos pos,
        Operation<BlockState> original
    ) {
        for (int attempt = 1; attempt < MMS_DUNGEONS$READ_ATTEMPTS; attempt++) {
            try {
                BlockState state = original.call(pos);

                if (state != null) {
                    return state;
                }
            } catch (MissingPaletteEntryException _) {
            }

            VarHandle.fullFence();
            Thread.onSpinWait();
        }

        return original.call(pos);
    }
}
