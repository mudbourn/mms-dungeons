package info.mudbourn.mmsdungeons.mixin.dungeon;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import info.mudbourn.mmsdungeons.dungeon.AlexsCavesMobs;
import info.mudbourn.mmsdungeons.dungeon.DeepMobMix;
import net.minecraft.core.BlockPos;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.chunk.ChunkGenerator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ChunkGenerator.class)
public abstract class DeepMobMixMixin {

    @ModifyReturnValue(
        method = "getMobsAt",
        at = @At("TAIL")
    )
    private WeightedList<MobSpawnSettings.SpawnerData> mmsDungeons$mixDeepMobs(
        WeightedList<MobSpawnSettings.SpawnerData> biomeMobs,
        @Local(argsOnly = true) Level level,
        @Local(argsOnly = true) MobCategory category,
        @Local(argsOnly = true) BlockPos pos
    ) {
        return AlexsCavesMobs.favorOwn(
            level,
            pos,
            category == MobCategory.MONSTER
                ? DeepMobMix.monsters(
                    level,
                    pos,
                    biomeMobs
                )
                : biomeMobs
        );
    }
}
