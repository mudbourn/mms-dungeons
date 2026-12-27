package info.mudbourn.mmsdungeons.mixin.dungeon;

import info.mudbourn.mmsdungeons.dungeon.DungeonDimension;
import info.mudbourn.mmsdungeons.dungeon.ReachableStructures;
import java.util.function.Predicate;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Structure.class)
public abstract class CaveAccessMixin {

    @Inject(method = "generate", at = @At("RETURN"), cancellable = true)
    private void mmsDungeons$dropSealed(
        Holder<Structure> structure,
        ResourceKey<Level> dimension,
        RegistryAccess registryAccess,
        ChunkGenerator generator,
        BiomeSource biomeSource,
        Climate.Sampler sampler,
        RandomState randomState,
        StructureTemplateManager templates,
        long seed,
        ChunkPos chunkPos,
        int references,
        LevelHeightAccessor heights,
        Predicate<Holder<Biome>> validBiome,
        CallbackInfoReturnable<StructureStart> cir
    ) {
        StructureStart start = cir.getReturnValue();
        if (!dimension.equals(DungeonDimension.LEVEL) || !start.isValid()) {
            return;
        }

        Identifier id = structure.unwrapKey().map(ResourceKey::identifier).orElse(null);
        if (id == null || ReachableStructures.exempt(id)) {
            return;
        }

        boolean reachable = ReachableStructures.touchesCaveAir(
            start.getBoundingBox(),
            generator,
            randomState,
            heights
        );
        if (!reachable) {
            cir.setReturnValue(StructureStart.INVALID_START);
        }
    }
}
