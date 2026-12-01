package info.mudbourn.mmsdungeons.mixin.dungeon;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import info.mudbourn.mmsdungeons.dungeon.DddPruning;
import net.minecraft.core.Holder;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pools.DimensionPadding;
import net.minecraft.world.level.levelgen.structure.pools.JigsawPlacement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

// Checks a Deadly Deadly Dungeon core against the world's height limits at the height pruning caps it to, not its full spire.
@Mixin(JigsawPlacement.class)
abstract class DddCoreHeightMixin {

    @WrapOperation(
        method = "addPieces(Lnet/minecraft/world/level/levelgen/structure/Structure$GenerationContext;Lnet/minecraft/core/Holder;Ljava/util/Optional;ILnet/minecraft/core/BlockPos;ZLjava/util/Optional;Lnet/minecraft/world/level/levelgen/structure/structures/JigsawStructure$MaxDistance;Lnet/minecraft/world/level/levelgen/structure/pools/alias/PoolAliasLookup;Lnet/minecraft/world/level/levelgen/structure/pools/DimensionPadding;Lnet/minecraft/world/level/levelgen/structure/templatesystem/LiquidSettings;)Ljava/util/Optional;",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/levelgen/structure/pools/JigsawPlacement;isStartTooCloseToWorldHeightLimits(Lnet/minecraft/world/level/LevelHeightAccessor;Lnet/minecraft/world/level/levelgen/structure/pools/DimensionPadding;Lnet/minecraft/world/level/levelgen/structure/BoundingBox;)Z"))
    private static boolean mmsDungeons$cappedCore(
        LevelHeightAccessor heights,
        DimensionPadding padding,
        BoundingBox box,
        Operation<Boolean> original,
        @Local(argsOnly = true) Holder<StructureTemplatePool> pool
    ) {
        boolean core = pool.unwrapKey().map(key -> DddPruning.isCorePool(key.identifier())).orElse(false);
        BoundingBox checked = core
            ? new BoundingBox(box.minX(), box.minY(), box.minZ(), box.maxX(), Math.min(box.maxY(), box.minY() + DddPruning.CORE_HEADROOM), box.maxZ())
            : box;
        return original.call(heights, padding, checked);
    }
}
