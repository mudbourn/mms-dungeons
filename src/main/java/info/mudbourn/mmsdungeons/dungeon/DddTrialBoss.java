package info.mudbourn.mmsdungeons.dungeon;

import com.mojang.serialization.MapCodec;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import org.jspecify.annotations.Nullable;

// Swaps every DDD trial spawner's mobs, except the Aerial Hell portal room's, for one strong or two weaker dungeon bosses themed by the room's biome.
public final class DddTrialBoss implements StructureProcessor {

    public static final DddTrialBoss INSTANCE = new DddTrialBoss();

    private static final List<Boss> FALLBACK = List.of(
        new Boss("mutantmonsters:mutant_zombie", 1, 0),
        new Boss("mutantmonsters:mutant_skeleton", 2, 75)
    );

    private static final List<Boss> GUARDIANS = List.of(
        new Boss("mms_dungeons:eld_knight", 1, 0),
        new Boss("mms_dungeons:cave_ogre", 2, 80)
    );

    private static final List<Boss> OVERGROWN = List.of(new Boss("mms_dungeons:owlbear", 2, 60));

    private static final List<Boss> NETHER = List.of(
        new Boss("mms_dungeons:hell_ogre", 1, 0),
        new Boss("mutantmonsters:mutant_creeper", 2, 60)
    );

    private static final Map<String, List<Boss>> BY_BIOME = Map.ofEntries(
        Map.entry("minecraft:lush_caves", OVERGROWN),
        Map.entry("undergroundworlds:spider_cave", OVERGROWN),
        Map.entry("minecraft:nether_wastes", NETHER),
        Map.entry("minecraft:crimson_forest", NETHER),
        Map.entry("minecraft:warped_forest", NETHER),
        Map.entry("minecraft:soul_sand_valley", NETHER),
        Map.entry("minecraft:basalt_deltas", NETHER),
        Map.entry("mms_dungeons:amber_caves", List.of(new Boss("mms_dungeons:wraith", 2, 80))),
        Map.entry("undergroundworlds:underground_tundra", List.of(new Boss("frostiful:frostologer", 1, 0))),
        Map.entry("undergroundworlds:mushroom_cave", List.of(new Boss("mms_dungeons:swampman", 2, 80))),
        Map.entry("undergroundworlds:glowshroom_cave", List.of(new Boss("mms_dungeons:swampman", 2, 80))),
        Map.entry("minecraft:deep_dark", List.of(new Boss("mutantmonsters:mutant_enderman", 1, 0))),
        Map.entry("minecraft:dripstone_caves", GUARDIANS),
        Map.entry("minecraft:sulfur_caves", GUARDIANS),
        Map.entry("undergroundworlds:underground_desert", GUARDIANS),
        Map.entry("undergroundworlds:underground_jungle", GUARDIANS),
        Map.entry("alexscaves:magnetic_caves", GUARDIANS),
        Map.entry("alexscaves:primordial_caves", GUARDIANS),
        Map.entry("alexscaves:toxic_caves", GUARDIANS),
        Map.entry("alexscaves:abyssal_chasm", GUARDIANS),
        Map.entry("alexscaves:forlorn_hollows", GUARDIANS),
        Map.entry("alexscaves:candy_cavity", GUARDIANS),
        Map.entry("mms_dungeons:aerial_hell_cavern", GUARDIANS)
    );

    private DddTrialBoss() {
    }

    @Override
    public StructureTemplate.@Nullable StructureBlockInfo processBlock(
        LevelReader level,
        BlockPos targetPosition,
        BlockPos referencePos,
        BlockPos templateRelativePos,
        StructureTemplate.StructureBlockInfo info,
        StructurePlaceSettings settings
    ) {
        CompoundTag nbt = info.nbt();
        if (nbt == null || !info.state().is(Blocks.TRIAL_SPAWNER) || AerialPortalRoom.isPortalSpawner(nbt)) {
            return info;
        }
        String biome = biomeAt(level, targetPosition);
        Boss boss = pick(BY_BIOME.getOrDefault(biome, FALLBACK), targetPosition);
        CompoundTag copy = nbt.copy();
        copy.remove("spawn_data");
        copy.put("normal_config", boss.config(copy.getCompoundOrEmpty("normal_config")));
        if (copy.contains("ominous_config")) {
            copy.put("ominous_config", boss.config(copy.getCompoundOrEmpty("ominous_config")));
        }
        return new StructureTemplate.StructureBlockInfo(info.pos(), info.state(), copy);
    }

    @Override
    public MapCodec<? extends StructureProcessor> codec() {
        return MapCodec.unit(this);
    }

    // Asks the biome source instead of the level: a spawner can sit outside the chunks the generation region holds,
    // and reading the level there throws "Requested chunk unavailable during world generation".
    private static String biomeAt(LevelReader level, BlockPos pos) {
        if (!(level instanceof WorldGenLevel region)) {
            return "";
        }
        ServerChunkCache chunks = region.getLevel().getChunkSource();
        return chunks.getGenerator().getBiomeSource().createUncachedResolver(chunks.randomState())
            .getNoiseBiome(QuartPos.fromBlock(pos.getX()), QuartPos.fromBlock(pos.getY()), QuartPos.fromBlock(pos.getZ()))
            .unwrapKey().map(key -> key.identifier().toString()).orElse("");
    }

    private static Boss pick(List<Boss> options, BlockPos pos) {
        List<Boss> present = options.stream().filter(Boss::exists).toList();
        if (present.isEmpty()) {
            present = FALLBACK.stream().filter(Boss::exists).toList();
        }
        if (present.isEmpty()) {
            return new Boss("minecraft:ravager", 1, 0);
        }
        return present.get(Math.floorMod((int) Mth.getSeed(pos.getX(), pos.getY(), pos.getZ()), present.size()));
    }

    private record Boss(String id, int count, float health) {

        boolean exists() {
            Identifier key = Identifier.tryParse(id);
            return key != null && BuiltInRegistries.ENTITY_TYPE.containsKey(key);
        }

        CompoundTag config(CompoundTag original) {
            CompoundTag config = original.copy();
            CompoundTag entity = new CompoundTag();
            entity.putString("id", id);
            entity.putBoolean("PersistenceRequired", true);
            if (health > 0) {
                CompoundTag maxHealth = new CompoundTag();
                maxHealth.putString("id", "minecraft:max_health");
                maxHealth.putDouble("base", health);
                ListTag attributes = new ListTag();
                attributes.add(maxHealth);
                entity.put("attributes", attributes);
                entity.putFloat("Health", health);
            }
            CompoundTag data = new CompoundTag();
            data.put("entity", entity);
            CompoundTag weighted = new CompoundTag();
            weighted.put("data", data);
            weighted.putInt("weight", 1);
            ListTag potentials = new ListTag();
            potentials.add(weighted);
            config.put("spawn_potentials", potentials);
            config.putFloat("total_mobs", count);
            config.putFloat("simultaneous_mobs", count);
            config.putFloat("total_mobs_added_per_player", 0.0f);
            config.putFloat("simultaneous_mobs_added_per_player", 0.0f);
            return config;
        }
    }
}
