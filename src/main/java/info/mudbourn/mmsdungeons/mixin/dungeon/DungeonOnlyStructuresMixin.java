package info.mudbourn.mmsdungeons.mixin.dungeon;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import info.mudbourn.mmsdungeons.MmsDungeons;
import info.mudbourn.mmsdungeons.dungeon.DungeonDimension;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ChunkGeneratorStructureState.class)
public abstract class DungeonOnlyStructuresMixin {

    @Unique
    private static final TagKey<StructureSet> DUNGEON_ONLY = TagKey.create(
        Registries.STRUCTURE_SET,
        MmsDungeons.id("dungeon_only")
    );

    @WrapOperation(
        method = "createForNormal",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/core/HolderLookup;listElements()Ljava/util/stream/Stream;"
        )
    )
    private static Stream<Holder.Reference<StructureSet>> mmsDungeons$skipDungeonOnly(
        HolderLookup<StructureSet> sets,
        Operation<Stream<Holder.Reference<StructureSet>>> original,
        @Local(argsOnly = true) BiomeSource biomes
    ) {
        Stream<Holder.Reference<StructureSet>> all = original.call(sets);

        return DungeonDimension.isDungeon(biomes) ? all : all.filter(set -> !set.is(DUNGEON_ONLY));
    }
}
