package info.mudbourn.mmsdungeons.mobs.fangsnclaws;

import info.mudbourn.mmsdungeons.MmsDungeons;
import info.mudbourn.mmsdungeons.dungeon.DungeonDimension;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectionContext;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;

// Where the Fangs 'n Claws mobs may spawn in the dungeon, and which cave and Nether biomes list them.
public final class FangsNClawsSpawns {

    // A stretch of the dungeon's height that a natural spawn must fall inside.
    public enum Region {
        ANY,
        BELOW_SANCTUARY
    }

    private static final TagKey<Biome> NETHER_INFESTATION = biomeTag("nether_infestation");
    private static final TagKey<Biome> DUNGEON_GRASSY = biomeTag("dungeon_grassy");
    private static final TagKey<Biome> CAVE_MONSTERS = biomeTag("dungeon_cave_monsters");
    private static final TagKey<Biome> FROZEN = biomeTag("dungeon_frozen");
    private static final TagKey<Biome> ARID = biomeTag("dungeon_arid");
    private static final TagKey<Biome> OVERGROWN = biomeTag("dungeon_overgrown");
    private static final TagKey<Biome> FUNGAL = biomeTag("dungeon_fungal");
    private static final TagKey<Block> FLORAN_PASSABLE = TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath("mms_origins", "leaf_passable"));
    private static final double PACK_RANGE = 24.0;
    private static final int GROUP_LIMIT = 3;
    private static final double HORDE_RANGE = 12.0;
    private static final int HORDE_BASE = 3;
    private static final int DUNGEON_BOTTOM = -128;

    private FangsNClawsSpawns() {
    }

    public static void register() {
        monster(BiomeSelectors.tag(NETHER_INFESTATION), FangsNClawsMobs.HELL_OGRE, 6, 1, 1);
        monster(BiomeSelectors.tag(NETHER_INFESTATION), FangsNClawsMobs.NETHER_SCORPION, 12, 1, 2);
        monster(BiomeSelectors.includeByKey(Biomes.CRIMSON_FOREST, Biomes.NETHER_WASTES), FangsNClawsMobs.IMP, 10, 1, 3);
        monster(BiomeSelectors.includeByKey(Biomes.CRIMSON_FOREST, Biomes.NETHER_WASTES), FangsNClawsMobs.FIRE_GHOST, 12, 1, 1);
        monster(BiomeSelectors.includeByKey(Biomes.CRIMSON_FOREST, Biomes.NETHER_WASTES), FangsNClawsMobs.NIGHTMARE_HORSE, 6, 1, 1);
        monster(BiomeSelectors.includeByKey(Biomes.SOUL_SAND_VALLEY), FangsNClawsMobs.GHOST, 15, 1, 1);
        monster(BiomeSelectors.tag(DUNGEON_GRASSY), FangsNClawsMobs.WILD_WOLF, 20, 2, 4);
        monster(BiomeSelectors.tag(DUNGEON_GRASSY), FangsNClawsMobs.ZOMBIE_HORSE, 10, 1, 2);
        monster(BiomeSelectors.tag(DUNGEON_GRASSY), FangsNClawsMobs.SKELETON_HORSE, 10, 1, 2);
        monster(BiomeSelectors.tag(DUNGEON_GRASSY), FangsNClawsMobs.OWLBEAR, 8, 1, 1);
        monster(BiomeSelectors.tag(DUNGEON_GRASSY), FangsNClawsMobs.GOLEM, 6, 1, 1);
        monster(BiomeSelectors.tag(CAVE_MONSTERS), FangsNClawsMobs.GOBLIN, 25, 3, 10);
        monster(BiomeSelectors.tag(CAVE_MONSTERS), FangsNClawsMobs.DART_GOBLIN, 8, 1, 2);
        monster(BiomeSelectors.tag(CAVE_MONSTERS), FangsNClawsMobs.SILVER_SKELETON, 20, 1, 2);
        monster(BiomeSelectors.tag(CAVE_MONSTERS), FangsNClawsMobs.EVIL_BAT, 20, 3, 10);
        monster(BiomeSelectors.tag(CAVE_MONSTERS), FangsNClawsMobs.GHOST, 20, 1, 2);
        monster(BiomeSelectors.tag(CAVE_MONSTERS), FangsNClawsMobs.FIRE_GHOST, 8, 1, 1);
        monster(BiomeSelectors.tag(CAVE_MONSTERS), FangsNClawsMobs.OGRE, 12, 1, 1);
        monster(BiomeSelectors.tag(CAVE_MONSTERS), FangsNClawsMobs.HORSE_BAT, 8, 1, 1);
        monster(BiomeSelectors.tag(CAVE_MONSTERS), FangsNClawsMobs.OWLBEAR, 4, 1, 1);
        monster(BiomeSelectors.tag(CAVE_MONSTERS), FangsNClawsMobs.PURPLE_WORM, 2, 1, 1);
        monster(BiomeSelectors.tag(FROZEN), FangsNClawsMobs.FROST_SCORPION, 20, 1, 3);
        monster(BiomeSelectors.tag(FROZEN), FangsNClawsMobs.SHRIKE, 8, 1, 1);
        monster(BiomeSelectors.tag(FROZEN), FangsNClawsMobs.ICE_GOLEM, 6, 1, 1);
        monster(BiomeSelectors.tag(ARID), FangsNClawsMobs.DESERT_SCORPION, 20, 1, 3);
        monster(BiomeSelectors.tag(ARID), FangsNClawsMobs.HYENA, 20, 1, 3);
        monster(BiomeSelectors.includeByKey(Biomes.DRIPSTONE_CAVES, Biomes.LUSH_CAVES, Biomes.SULFUR_CAVES), FangsNClawsMobs.CAVE_OGRE, 15, 1, 1);
        monster(BiomeSelectors.tag(OVERGROWN), FangsNClawsMobs.SCORPION, 15, 1, 2);
        monster(BiomeSelectors.tag(OVERGROWN), FangsNClawsMobs.WEREWOLF, 10, 1, 1);
        monster(BiomeSelectors.tag(OVERGROWN), FangsNClawsMobs.HYENA, 10, 1, 3);
        monster(BiomeSelectors.includeByKey(Biomes.DRIPSTONE_CAVES), FangsNClawsMobs.SCORPION, 12, 1, 2);
        monster(BiomeSelectors.includeByKey(Biomes.DRIPSTONE_CAVES, Biomes.SULFUR_CAVES), FangsNClawsMobs.WEREWOLF, 8, 1, 1);
        monster(BiomeSelectors.tag(FUNGAL), FangsNClawsMobs.WEREWOLF, 10, 1, 1);
        monster(BiomeSelectors.tag(FUNGAL), FangsNClawsMobs.CAVE_OGRE, 12, 1, 1);
    }

    private static void monster(
        Predicate<BiomeSelectionContext> biomes,
        EntityType<? extends Monster> type,
        int weight,
        int min,
        int max
    ) {
        BiomeModifications.addSpawn(biomes, MobCategory.MONSTER, type, weight, min, max);
    }

    // The spawn rule for a natural spawn, which only counts inside the dungeon.
    static <T extends Monster> boolean canSpawn(
        EntityType<T> type,
        ServerLevelAccessor level,
        EntitySpawnReason reason,
        BlockPos pos,
        RandomSource random,
        Region region
    ) {
        if (!Monster.checkMonsterSpawnRules(type, level, reason, pos, random)) {
            return false;
        }
        if (reason != EntitySpawnReason.NATURAL && reason != EntitySpawnReason.CHUNK_GENERATION) {
            return true;
        }
        if (!DungeonDimension.isDungeon(level.getLevel()) || !within(region, pos.getY())) {
            return false;
        }
        if (type == FangsNClawsMobs.HYENA) {
            return level.getBlockState(pos.below()).is(FLORAN_PASSABLE);
        }
        if (type == FangsNClawsMobs.GOBLIN || type == FangsNClawsMobs.EVIL_BAT) {
            return joinsHorde(type, level, pos, random);
        }
        boolean packed = type == FangsNClawsMobs.DART_GOBLIN || type == FangsNClawsMobs.IMP;
        AABB around = new AABB(pos).inflate(PACK_RANGE, 8.0, PACK_RANGE);
        if (!packed) {
            return true;
        }
        int neighbors = level.getEntitiesOfClass(Monster.class, around, entity -> entity.getType() == type).size();
        return neighbors < GROUP_LIMIT;
    }

    // Past the first three of a horde, each member joins with a chance that grows with depth.
    private static boolean joinsHorde(EntityType<?> type, ServerLevelAccessor level, BlockPos pos, RandomSource random) {
        AABB around = new AABB(pos).inflate(HORDE_RANGE, 6.0, HORDE_RANGE);
        if (level.getEntitiesOfClass(Monster.class, around, entity -> entity.getType() == type).size() < HORDE_BASE) {
            return true;
        }
        double depth = (double) (DungeonDimension.SANCTUARY_BOTTOM - pos.getY()) / (DungeonDimension.SANCTUARY_BOTTOM - DUNGEON_BOTTOM);
        return random.nextDouble() < 0.5 + 0.45 * Math.clamp(depth, 0.0, 1.0);
    }

    private static TagKey<Biome> biomeTag(String name) {
        return TagKey.create(Registries.BIOME, MmsDungeons.id(name));
    }

    private static boolean within(Region region, int y) {
        return switch (region) {
            case ANY -> true;
            case BELOW_SANCTUARY -> y < DungeonDimension.SANCTUARY_BOTTOM;
        };
    }
}
