package info.mudbourn.mmsdungeons.mixin.dungeon;

import java.util.function.Supplier;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

// Reads the fluid levels a noise generator fills its aquifers from.
@Mixin(NoiseBasedChunkGenerator.class)
public interface NoiseGeneratorAccessor {

    @Accessor("globalFluidPicker")
    Supplier<Aquifer.FluidPicker> mmsDungeons$fluidPicker();
}
