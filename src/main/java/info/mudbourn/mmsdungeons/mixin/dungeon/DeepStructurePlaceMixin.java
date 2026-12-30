package info.mudbourn.mmsdungeons.mixin.dungeon;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import info.mudbourn.mmsdungeons.dungeon.Caverns;
import info.mudbourn.mmsdungeons.dungeon.DeepEntities;
import info.mudbourn.mmsdungeons.dungeon.DungeonDimension;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(StructureStart.class)
public abstract class DeepStructurePlaceMixin {

    @WrapMethod(method = "placeInChunk")
    private void mmsDungeons$markGenerating(
        WorldGenLevel level,
        StructureManager structures,
        ChunkGenerator generator,
        RandomSource random,
        BoundingBox box,
        ChunkPos chunkPos,
        Operation<Void> original
    ) {
        DeepEntities.generating(true);
        Caverns.placing(DungeonDimension.isDungeon(level.getLevel()));
        try {
            original.call(
                level,
                structures,
                generator,
                random,
                box,
                chunkPos
            );
        } finally {
            DeepEntities.generating(false);
            Caverns.placing(false);
        }
    }
}
