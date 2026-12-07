package info.mudbourn.mmsdungeons.dungeon;

import com.mojang.serialization.MapCodec;
import java.util.List;
import info.mudbourn.mmsdungeons.MmsDungeons;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementFilter;

// Hangs glowing vines from cave roofs in the dungeon's cave biomes, for dim light: glow berry vines and Underground
// Worlds glowshroom vines. The biomes are shared with the overworld, so the in_dungeon filter keeps the vines to the
// dungeon.
public final class GlowVines implements PlacementFilter {

    public static final MapCodec<GlowVines> CODEC = MapCodec.unit(new GlowVines());
    private static final List<String> PLACED = List.of("dungeon_glow_berry_vines", "dungeon_glowshroom_vines");
    private static final TagKey<Biome> CAVES = TagKey.create(Registries.BIOME, MmsDungeons.id("dungeon_cave_monsters"));
    private static final TagKey<Biome> DUNGEON_ONLY = TagKey.create(Registries.BIOME, MmsDungeons.id("dungeon_only"));

    public static void register() {
        Registry.register(BuiltInRegistries.PLACEMENT_MODIFIER_TYPE, MmsDungeons.id("in_dungeon"), CODEC);
        for (String name : PLACED) {
            BiomeModifications.addFeature(
                BiomeSelectors.tag(CAVES).or(BiomeSelectors.tag(DUNGEON_ONLY)),
                GenerationStep.Decoration.VEGETAL_DECORATION,
                ResourceKey.create(Registries.PLACED_FEATURE, MmsDungeons.id(name))
            );
        }
    }

    @Override
    public boolean shouldPlace(PlacementContext context, RandomSource random, BlockPos pos) {
        return context.getLevel().getLevel().dimension().equals(DungeonDimension.LEVEL);
    }

    @Override
    public MapCodec<GlowVines> codec() {
        return CODEC;
    }
}
