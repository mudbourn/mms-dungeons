package info.mudbourn.mmsdungeons.mixin.dungeon;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.GrowingPlantBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

// Reads which way a growing plant grows, so a loose strand can be checked without a level.
@Mixin(GrowingPlantBlock.class)
public interface GrowingPlantAccessor {

    @Accessor("growthDirection")
    Direction mmsDungeons$growthDirection();
}
