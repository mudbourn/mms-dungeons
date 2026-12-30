package info.mudbourn.mmsdungeons.mixin.dungeon;

import com.github.alexmodguy.alexscaves.server.level.structure.piece.AcidPitStructurePiece;
import com.github.alexmodguy.alexscaves.server.level.structure.piece.CakeCaveStructurePiece;
import com.github.alexmodguy.alexscaves.server.level.structure.piece.DinoBowlStructurePiece;
import com.github.alexmodguy.alexscaves.server.level.structure.piece.FerrocaveStructurePiece;
import com.github.alexmodguy.alexscaves.server.level.structure.piece.ForlornCanyonStructurePiece;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import info.mudbourn.mmsdungeons.dungeon.Caverns;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.spongepowered.asm.mixin.Mixin;

// Marks which region a cavern belongs to while one of its pieces is placed.
@Mixin({
    AcidPitStructurePiece.class,
    CakeCaveStructurePiece.class,
    DinoBowlStructurePiece.class,
    FerrocaveStructurePiece.class,
    ForlornCanyonStructurePiece.class
})
public abstract class CavernHomeMixin {

    @WrapMethod(method = "postProcess")
    private void mmsDungeons$enterHome(
        WorldGenLevel level,
        StructureManager structures,
        ChunkGenerator generator,
        RandomSource random,
        BoundingBox box,
        ChunkPos chunkPos,
        BlockPos origin,
        Operation<Void> original
    ) {
        Caverns.enter(((CavernCenterAccessor) this).mmsDungeons$holeCenter().getY());

        try {
            original.call(
                level,
                structures,
                generator,
                random,
                box,
                chunkPos,
                origin
            );
        } finally {
            Caverns.leave();
        }
    }
}
