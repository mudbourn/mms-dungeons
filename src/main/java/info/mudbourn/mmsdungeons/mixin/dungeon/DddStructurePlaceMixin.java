package info.mudbourn.mmsdungeons.mixin.dungeon;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import info.mudbourn.mmsdungeons.dungeon.DddPlacing;
import info.mudbourn.mmsdungeons.dungeon.DddRuin;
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

// Tells piece placement which labyrinth kind its start belongs to and which block set it uses.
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
        DddPlacing.set(layers(level, generator, pieces));
        try {
            original.call(level, structures, generator, random, box, chunkPos);
        } finally {
            DddPlacing.set(null);
        }
    }

    // The layers this start builds, top to bottom, each in the block set of its site, or null for a start that is not a labyrinth.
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
