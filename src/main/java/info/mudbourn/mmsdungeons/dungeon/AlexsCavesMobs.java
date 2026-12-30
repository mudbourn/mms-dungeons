package info.mudbourn.mmsdungeons.dungeon;

import com.google.common.collect.MapMaker;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.util.random.Weighted;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.AABB;

public final class AlexsCavesMobs {

    private static final String MOD = "alexscaves";
    private static final double OWN_SHARE = 0.8;
    private static final double ROOM_RADIUS = 48.0;
    private static final int TYPE_CAP = 8;
    private static final double DEEP_ONE_RADIUS = 64.0;
    private static final int DEEP_ONE_CAP = 6;
    private static final TagKey<Biome> BIOMES = TagKey.create(
        Registries.BIOME,
        id("alexs_caves_biomes")
    );
    private static final TagKey<EntityType<?>> BOSSES = TagKey.create(
        Registries.ENTITY_TYPE,
        Identifier.fromNamespaceAndPath(
            "c",
            "bosses"
        )
    );

    // Mobs whose own spawn rules fail in the dungeon //
        private static final Set<Identifier> SWIMMERS = Set.of(
            id("trilocaris"),
            id("lanternfish"),
            id("tripodfish"),
            id("sea_pig"),
            id("gossamer_worm"),
            id("hullbreaker")
        );
        private static final Set<Identifier> DARK_SWIMMERS = Set.of(
            id("deep_one"),
            id("deep_one_knight"),
            id("deep_one_mage")
        );
        private static final Set<Identifier> WALKING_MONSTERS = Set.of(
            id("caniac"),
            id("gumbeeper"),
            id("gum_worm")
        );
        private static final Identifier NOTOR = id("notor");
        private static final Map<Identifier, TagKey<Fluid>> OWN_FLUIDS = Map.of(
            id("radgill"),
            TagKey.create(
                Registries.FLUID,
                id("acid")
            ),
            id("sweetish_fish"),
            TagKey.create(
                Registries.FLUID,
                id("purple_soda")
            )
        );
    // END //

    private static final Map<WeightedList<SpawnerData>, WeightedList<SpawnerData>> FAVORED = new MapMaker()
        .weakKeys()
        .makeMap();

    private AlexsCavesMobs() {
    }

    public static boolean inBiome(
        Level level,
        BlockPos pos
    ) {
        return level.getBiome(pos).is(BIOMES);
    }

    public static boolean owns(EntityType<?> type) {
        return MOD.equals(BuiltInRegistries.ENTITY_TYPE.getKey(type).getNamespace());
    }

    public static WeightedList<SpawnerData> favorOwn(
        Level level,
        BlockPos pos,
        WeightedList<SpawnerData> biomeMobs
    ) {
        boolean applies = !biomeMobs.isEmpty()
            && DungeonDimension.isDungeon(level)
            && inBiome(
                level,
                pos
            );

        return applies
            ? FAVORED.computeIfAbsent(
                biomeMobs,
                AlexsCavesMobs::favored
            )
            : biomeMobs;
    }

    private static WeightedList<SpawnerData> favored(WeightedList<SpawnerData> biomeMobs) {
        List<Weighted<SpawnerData>> own = new ArrayList<>();
        List<Weighted<SpawnerData>> others = new ArrayList<>();

        biomeMobs.unwrap().forEach(mob -> (owns(mob.value().type()) ? own : others).add(mob));

        boolean onlyBosses = own.stream()
            .allMatch(mob -> mob.value().type().builtInRegistryHolder().is(BOSSES));

        if (onlyBosses || weight(own) >= OWN_SHARE * (weight(own) + weight(others))) {
            return biomeMobs;
        }

        List<Weighted<SpawnerData>> all = new ArrayList<>();

        DeepMobMix.addShare(
            all,
            own,
            OWN_SHARE
        );
        DeepMobMix.addShare(
            all,
            others,
            1.0 - OWN_SHARE
        );

        return WeightedList.of(all);
    }

    private static int weight(List<Weighted<SpawnerData>> mobs) {
        return mobs.stream()
            .mapToInt(Weighted::weight)
            .sum();
    }

    public static boolean hasRoom(
        EntityType<?> type,
        ServerLevel level,
        BlockPos pos
    ) {
        boolean deepOne = isDeepOne(type);
        int cap = deepOne ? DEEP_ONE_CAP : TYPE_CAP;
        List<Mob> near = new ArrayList<>();
        level.getEntities(
            EntityTypeTest.forClass(Mob.class),
            new AABB(pos).inflate(deepOne ? DEEP_ONE_RADIUS : ROOM_RADIUS),
            mob -> mob.isAlive() && (deepOne ? isDeepOne(mob.getType()) : mob.getType() == type),
            near,
            cap
        );

        return near.size() < cap;
    }

    private static boolean isDeepOne(EntityType<?> type) {
        return DARK_SWIMMERS.contains(BuiltInRegistries.ENTITY_TYPE.getKey(type));
    }

    public static boolean replacesRules(EntityType<?> type) {
        Identifier id = BuiltInRegistries.ENTITY_TYPE.getKey(type);

        return SWIMMERS.contains(id)
            || DARK_SWIMMERS.contains(id)
            || WALKING_MONSTERS.contains(id)
            || NOTOR.equals(id);
    }

    public static boolean maySpawn(
        EntityType<? extends Mob> type,
        ServerLevelAccessor level,
        EntitySpawnReason reason,
        BlockPos pos,
        RandomSource random
    ) {
        Identifier id = BuiltInRegistries.ENTITY_TYPE.getKey(type);

        if (WALKING_MONSTERS.contains(id)) {
            return Monster.checkMonsterSpawnRules(
                type,
                level,
                reason,
                pos,
                random
            );
        }

        if (NOTOR.equals(id)) {
            return Mob.checkMobSpawnRules(
                type,
                level,
                reason,
                pos,
                random
            );
        }

        boolean inWater = level.getFluidState(pos).is(FluidTags.WATER);

        return DARK_SWIMMERS.contains(id)
            ? inWater && level.getDifficulty() != Difficulty.PEACEFUL && Monster.isDarkEnoughToSpawn(
                level,
                pos,
                random
            )
            : inWater;
    }

    public static boolean inOwnFluid(
        EntityType<?> type,
        LevelReader level,
        BlockPos pos
    ) {
        TagKey<Fluid> fluid = OWN_FLUIDS.get(BuiltInRegistries.ENTITY_TYPE.getKey(type));

        return fluid != null
            && level instanceof Level full
            && DungeonDimension.isDungeon(full)
            && level.getFluidState(pos).is(fluid);
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(
            MOD,
            path
        );
    }
}
