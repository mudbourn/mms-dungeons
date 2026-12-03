package info.mudbourn.mmsdungeons.mixin.dungeon;

import info.mudbourn.mmsdungeons.dungeon.DepthSpawns;
import info.mudbourn.mmsdungeons.dungeon.DungeonDimension;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Scales natural monster spawns in the dungeon by DepthSpawns: above 1, a chunk gets an extra spawn pack at a
// random spot with the leftover chance; below 1, a pack is skipped with the missing chance. Both work on the chunk
// the spawner already holds.
@Mixin(NaturalSpawner.class)
public abstract class DepthSpawnMixin {

    @Shadow
    private static BlockPos getRandomPosWithin(Level level, LevelChunk chunk) {
        throw new AssertionError();
    }

    @Shadow
    public static void spawnCategoryForPosition(
        MobCategory category,
        ServerLevel level,
        ChunkAccess chunk,
        BlockPos pos,
        NaturalSpawner.SpawnPredicate filter,
        NaturalSpawner.AfterSpawnCallback callback
    ) {
        throw new AssertionError();
    }

    @Inject(method = "spawnCategoryForChunk", at = @At("TAIL"))
    private static void mmsDungeons$extraDeepPack(
        MobCategory category,
        ServerLevel level,
        LevelChunk chunk,
        NaturalSpawner.SpawnPredicate filter,
        NaturalSpawner.AfterSpawnCallback callback,
        CallbackInfo ci
    ) {
        if (category != MobCategory.MONSTER || !DungeonDimension.isDungeon(level)) {
            return;
        }
        BlockPos pos = getRandomPosWithin(level, chunk);
        float extra = DepthSpawns.multiplier(pos.getY()) - 1.0f;
        if (extra > 0.0f && level.getRandom().nextFloat() < extra) {
            spawnCategoryForPosition(category, level, chunk, pos, filter, callback);
        }
    }

    @Inject(
        method = "spawnCategoryForPosition(Lnet/minecraft/world/entity/MobCategory;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/chunk/ChunkAccess;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/NaturalSpawner$SpawnPredicate;Lnet/minecraft/world/level/NaturalSpawner$AfterSpawnCallback;)V",
        at = @At("HEAD"),
        cancellable = true
    )
    private static void mmsDungeons$thinHighPacks(
        MobCategory category,
        ServerLevel level,
        ChunkAccess chunk,
        BlockPos pos,
        NaturalSpawner.SpawnPredicate filter,
        NaturalSpawner.AfterSpawnCallback callback,
        CallbackInfo ci
    ) {
        if (category != MobCategory.MONSTER || !DungeonDimension.isDungeon(level)) {
            return;
        }
        if (level.getRandom().nextFloat() >= DepthSpawns.multiplier(pos.getY())) {
            ci.cancel();
        }
    }
}
