package info.mudbourn.mmsdungeons.mixin.dungeon;

import com.github.alexmodguy.alexscaves.server.level.structure.piece.AbstractCaveGenerationStructurePiece;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(AbstractCaveGenerationStructurePiece.class)
public interface CavernCenterAccessor {

    @Accessor(
        value = "holeCenter",
        remap = false
    )
    BlockPos mmsDungeons$holeCenter();
}
