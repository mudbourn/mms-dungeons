package info.mudbourn.mmsdungeons.dungeon;

import com.mojang.serialization.MapCodec;
import info.mudbourn.mmsdungeons.MmsDungeons;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.functions.SetItemCountFunction;
import net.minecraft.world.level.storage.loot.providers.number.ints.ContextIntProviders;

public final class RubyOmen implements Feature {

    private static final String AERIAL_HELL = "aerialhell";
    private static final MapCodec<RubyOmen> CODEC = MapCodec.unit(RubyOmen::new);
    private static final ResourceKey<PlacedFeature> PLACED = ResourceKey.create(Registries.PLACED_FEATURE, MmsDungeons.id("ruby_omen"));
    private static final TagKey<Block> HOSTS = TagKey.create(Registries.BLOCK, MmsDungeons.id("ore_hosts"));
    private static final TagKey<Block> DEEP_HOSTS = TagKey.create(Registries.BLOCK, MmsDungeons.id("ore_hosts_deep"));
    private static final ResourceKey<LootTable> PORTAL_CHEST = ResourceKey.create(
        Registries.LOOT_TABLE,
        aerialHell("chests/overworld_abandonned_portal_chest")
    );
    private static final double INNER_RADIUS = 48.0;
    private static final double OUTER_RADIUS = 176.0;
    private static final int MIN_Y = -244;
    private static final int MAX_Y = -192;
    private static final int ATTEMPTS = 96;
    private static final int MAX_SEAMS = 3;
    private static final int SEAM_REACH = 2;
    private static final float RUBY_SHARE = 0.06f;

    public static void register() {
        Registry.register(BuiltInRegistries.FEATURE_TYPE, MmsDungeons.id("ruby_omen"), CODEC);
        if (!FabricLoader.getInstance().isModLoaded(AERIAL_HELL)) {
            return;
        }

        BiomeModifications.addFeature(BiomeSelectors.all(), GenerationStep.Decoration.UNDERGROUND_ORES, PLACED);
        LootTableEvents.MODIFY.register((key, table, source, registries) -> {
            if (key.equals(PORTAL_CHEST)) {
                table.withPool(rubyPool());
            }
        });
    }

    @Override
    public MapCodec<RubyOmen> codec() {
        return CODEC;
    }

    @Override
    public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
        if (!level.getLevel().dimension().equals(DungeonDimension.LEVEL)) {
            return false;
        }

        int minX = origin.getX() & ~15;
        int minZ = origin.getZ() & ~15;
        double distance = CavernGrid.distanceToCenter(minX + 8, minZ + 8);
        if (distance < INNER_RADIUS || distance > OUTER_RADIUS) {
            return false;
        }

        double closeness = 1.0 - (distance - INNER_RADIUS) / (OUTER_RADIUS - INNER_RADIUS);
        int seams = 0;
        int wanted = 0;
        for (int i = 0; i < MAX_SEAMS; i++) {
            if (random.nextDouble() < closeness) {
                wanted++;
            }
        }

        for (int i = 0; i < ATTEMPTS && seams < wanted; i++) {
            BlockPos pos = new BlockPos(
                minX + random.nextInt(16),
                random.nextIntBetweenInclusive(MIN_Y, MAX_Y),
                minZ + random.nextInt(16)
            );
            if (isHost(level.getBlockState(pos)) && isExposed(level, pos)) {
                placeSeam(level, random, pos);
                seams++;
            }
        }
        return seams > 0;
    }

    private static void placeSeam(WorldGenLevel level, RandomSource random, BlockPos center) {
        BlockState stone = block("stellar_stone");
        BlockState ruby = block("ruby_ore");
        level.setBlock(center, ruby, 2);

        for (BlockPos pos : BlockPos.withinManhattan(center, SEAM_REACH)) {
            double reach = SEAM_REACH + random.nextDouble() * 0.6 - 0.3;
            if (pos.equals(center) || pos.distSqr(center) > reach * reach || !isHost(level.getBlockState(pos))) {
                continue;
            }
            level.setBlock(pos, random.nextFloat() < RUBY_SHARE ? ruby : stone, 2);
        }
    }

    private static boolean isExposed(WorldGenLevel level, BlockPos pos) {
        for (Direction direction : Direction.values()) {
            if (level.getBlockState(pos.relative(direction)).isAir()) {
                return true;
            }
        }
        return false;
    }

    private static boolean isHost(BlockState state) {
        return state.is(BlockTags.BASE_STONE_OVERWORLD)
            || state.is(BlockTags.BASE_STONE_NETHER)
            || state.is(HOSTS)
            || state.is(DEEP_HOSTS);
    }

    private static LootPool.Builder rubyPool() {
        return LootPool.lootPool()
            .add(LootItem.lootTableItem(BuiltInRegistries.ITEM.getValue(aerialHell("ruby")))
                .apply(SetItemCountFunction.setCount(ContextIntProviders.between(3, 5))));
    }

    private static BlockState block(String path) {
        return BuiltInRegistries.BLOCK.getValue(aerialHell(path)).defaultBlockState();
    }

    private static Identifier aerialHell(String path) {
        return Identifier.fromNamespaceAndPath(AERIAL_HELL, path);
    }
}
