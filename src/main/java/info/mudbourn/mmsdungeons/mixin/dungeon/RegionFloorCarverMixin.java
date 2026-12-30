package info.mudbourn.mmsdungeons.mixin.dungeon;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import info.mudbourn.mmsdungeons.dungeon.DungeonDimension;
import info.mudbourn.mmsdungeons.dungeon.RegionFloor;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.CarverOutput;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.WorldGenerationContext;
import net.minecraft.world.level.levelgen.carver.WorldCarver;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(NoiseBasedChunkGenerator.class)
public abstract class RegionFloorCarverMixin {

    @WrapOperation(
        method = "generateCarvers",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/carver/WorldCarver;carve(Lnet/minecraft/world/level/levelgen/WorldGenerationContext;Lnet/minecraft/util/RandomSource;Lnet/minecraft/world/level/ChunkPos;Lnet/minecraft/world/level/ChunkPos;Lnet/minecraft/world/level/chunk/CarverOutput;)Z"
        )
    )
    private boolean mmsDungeons$keepRegionFloors(
        WorldCarver carver,
        WorldGenerationContext context,
        RandomSource random,
        ChunkPos chunk,
        ChunkPos source,
        CarverOutput output,
        Operation<Boolean> original
    ) {
        boolean dungeon = DungeonDimension.isDungeon(((ChunkGenerator) (Object) this).getBiomeSource());
        return original.call(
            carver,
            context,
            random,
            chunk,
            source,
            dungeon ? new FloorKeeper(output) : output
        );
    }

    private record FloorKeeper(CarverOutput output) implements CarverOutput {

        @Override
        public void carve(
            int x,
            int y,
            int z
        ) {
            if (!RegionFloor.blocksCarving(x, y, z)) {
                output.carve(x, y, z);
            }
        }

        @Override
        public int minY() {
            return output.minY();
        }

        @Override
        public int maxY() {
            return output.maxY();
        }
    }
}
