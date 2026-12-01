package info.mudbourn.mmsdungeons.mixin.dungeon;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import info.mudbourn.mmsdungeons.dungeon.DddPruning;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.pools.DimensionPadding;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

// Checks a Deadly Deadly Dungeon core against the world's height limits at its capped height when Lithostitched places jigsaw structures in vanilla's place.
@Pseudo
@Mixin(targets = "dev.worldgen.lithostitched.impl.worldgen.structure.AlternateJigsawGenerator", remap = false)
abstract class LithostitchedCoreHeightMixin {

    @WrapOperation(
        method = "generate",
        at = @At(value = "INVOKE", target = "Ldev/worldgen/lithostitched/impl/worldgen/structure/AlternateJigsawGenerator;pieceWithinPaddingBounds(Lnet/minecraft/world/level/LevelHeightAccessor;Lnet/minecraft/world/level/levelgen/structure/pools/DimensionPadding;Lnet/minecraft/world/level/levelgen/structure/BoundingBox;)Z"),
        require = 0
    )
    private static boolean mmsDungeons$cappedCore(
        LevelHeightAccessor heights,
        DimensionPadding padding,
        BoundingBox box,
        Operation<Boolean> original,
        @Local PoolElementStructurePiece start
    ) {
        return original.call(heights, padding, DddPruning.isCore(start) ? DddPruning.cappedCore(box) : box);
    }
}
