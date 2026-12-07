package info.mudbourn.mmsdungeons.mixin.dungeon;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import info.mudbourn.mmsdungeons.dungeon.DddPlacing;
import info.mudbourn.mmsdungeons.dungeon.DddRuin;
import info.mudbourn.mmsdungeons.dungeon.DeepEntities;
import info.mudbourn.mmsdungeons.dungeon.LabyrinthLights;
import info.mudbourn.mmsdungeons.dungeon.LabyrinthPalette;
import info.mudbourn.mmsdungeons.dungeon.PericulumLabyrinth;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Mixin(StructureStart.class)
public abstract class DddStructurePlaceMixin {

    @Shadow
    @Final
    private Structure structure;

    @WrapMethod(method = "placeInChunk")
    private void mmsDungeons$markRuin(
        WorldGenLevel level,
        StructureManager structures,
        ChunkGenerator generator,
        RandomSource random,
        BoundingBox box,
        ChunkPos chunkPos,
        Operation<Void> original
    ) {
        List<StructurePiece> pieces = ((StructureStart) (Object) this).getPieces();
        List<DddPlacing.Layer> layers = layers(level, generator, pieces);
        DddPlacing.set(layers);
        DeepEntities.generating(true);
        try {
            original.call(level, structures, generator, random, box, chunkPos);
            if (layers != null) {
                LabyrinthLights.light(level, box, pieces);
            }
        } finally {
            DddPlacing.set(null);
            DeepEntities.generating(false);
        }
    }

    @Unique
    private @Nullable List<DddPlacing.Layer> layers(WorldGenLevel level, ChunkGenerator generator, List<StructurePiece> pieces) {
        Identifier id = level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getKey(structure);
        if (pieces.isEmpty() || id == null) {
            return null;
        }
        BlockPos core = pieces.get(0).getBoundingBox().getCenter();
        List<DddRuin.Level> levels;
        DddRuin ruin = DddRuin.of(id);
        if (ruin != null) {
            levels = List.of(ruin.level());
        } else if (id.equals(PericulumLabyrinth.ID)) {
            levels = List.of(DddRuin.Level.DEEP, DddRuin.Level.PERICULUM_UPPER, DddRuin.Level.PERICULUM_LOWER);
        } else {
            return null;
        }
        return levels.stream()
            .map(layer -> new DddPlacing.Layer(layer, LabyrinthPalette.at(level.getLevel(), generator, core, layer)))
            .toList();
    }
}
