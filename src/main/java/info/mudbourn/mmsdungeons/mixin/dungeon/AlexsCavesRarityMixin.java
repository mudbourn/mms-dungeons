package info.mudbourn.mmsdungeons.mixin.dungeon;

import com.github.alexmodguy.alexscaves.server.level.biome.ACBiomeRarity;
import com.github.alexmodguy.alexscaves.server.misc.VoronoiGenerator.VoronoiInfo;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import info.mudbourn.mmsdungeons.dungeon.AlexsCavesSpacing;
import info.mudbourn.mmsdungeons.dungeon.DungeonGeneration;
import info.mudbourn.mmsdungeons.dungeon.PericulumBiomes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ACBiomeRarity.class)
public abstract class AlexsCavesRarityMixin {

    @ModifyVariable(method = "getRareBiomeInfoForQuad", at = @At("HEAD"), argsOnly = true, remap = false)
    private static long mmsDungeons$rebuildSeed(long worldSeed) {
        return PericulumBiomes.inDungeon() ? DungeonGeneration.layoutSeed(worldSeed) : worldSeed;
    }

    @ModifyExpressionValue(
        method = "getRareBiomeInfoForQuad",
        at = @At(
            value = "FIELD",
            target = "Lcom/github/alexmodguy/alexscaves/server/level/biome/ACBiomeRarity;biomeSize:D"
        ),
        remap = false
    )
    private static double mmsDungeons$widenWithDepth(double size) {
        return size * PericulumBiomes.growth().alexsCavesWidth();
    }

    @Inject(method = "getRareBiomeInfoForQuad", at = @At("RETURN"), cancellable = true, remap = false)
    private static void mmsDungeons$spaceCopies(long worldSeed, int x, int z, CallbackInfoReturnable<VoronoiInfo> cir) {
        VoronoiInfo info = cir.getReturnValue();
        if (info != null && AlexsCavesSpacing.yields(
            worldSeed,
            info,
            PericulumBiomes.sampling(),
            PericulumBiomes.growth().fillsBelowDeepBiomes()
        )) {
            cir.setReturnValue(null);
        }
    }

    @Inject(method = "getRareBiomeOffsetId", at = @At("RETURN"), cancellable = true, remap = false)
    private static void mmsDungeons$periculumBiome(VoronoiInfo info, CallbackInfoReturnable<Integer> cir) {
        if (PericulumBiomes.sampling()) {
            cir.setReturnValue(PericulumBiomes.shift(
                cir.getReturnValueI(),
                (int) Math.round(info.cellPos().x),
                (int) Math.round(info.cellPos().z)
            ));
        }
    }
}
