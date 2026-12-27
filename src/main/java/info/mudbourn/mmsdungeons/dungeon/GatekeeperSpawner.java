package info.mudbourn.mmsdungeons.dungeon;

import com.mojang.serialization.MapCodec;
import info.mudbourn.mmsdungeons.MmsDungeons;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import org.jspecify.annotations.Nullable;

public final class GatekeeperSpawner implements StructureProcessor {

    private static final GatekeeperSpawner INSTANCE = new GatekeeperSpawner();
    private static final MapCodec<GatekeeperSpawner> CODEC = MapCodec.unit(INSTANCE);
    private static final BlockPos SPOT = new BlockPos(
        4,
        0,
        2
    );
    private static final String NORMAL_LOOT = MmsDungeons.MOD_ID + ":aerial_portal/trial_normal";
    private static final String OMINOUS_LOOT = MmsDungeons.MOD_ID + ":aerial_portal/trial_ominous";
    private static final List<String> MOBS = List.of(
        "aerialhell:fat_phantom",
        "aerialhell:shadow_troll",
        "aerialhell:crystal_golem",
        "aerialhell:mud_golem",
        "aerialhell:stellar_stone_automaton"
    );
    private static final int GATEKEEPERS = 2;
    private static final int COOLDOWN_TICKS = 288000;
    private static final Map<String, Double> GATEKEEPER = Map.of(
        "minecraft:armor", 10.0,
        "minecraft:attack_damage", 12.0,
        "minecraft:knockback_resistance", 0.6,
        "minecraft:follow_range", 48.0
    );

    private GatekeeperSpawner() {
    }

    public static void register() {
        Registry.register(
            BuiltInRegistries.STRUCTURE_PROCESSOR,
            MmsDungeons.id("gatekeeper_spawner"),
            CODEC
        );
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
        if (!templateRelativePos.equals(SPOT) || !info.state().isAir()) {
            return info;
        }

        List<String> present = MOBS.stream().filter(GatekeeperSpawner::mobExists).toList();
        if (present.isEmpty()) {
            return info;
        }

        String mob = present.get(Math.floorMod(
            (int) Mth.getSeed(info.pos()),
            present.size()
        ));
        CompoundTag nbt = new CompoundTag();
        nbt.put(
            "normal_config",
            config(
                mob,
                500,
                NORMAL_LOOT
            )
        );
        nbt.put(
            "ominous_config",
            config(
                mob,
                1000,
                OMINOUS_LOOT
            )
        );

        nbt.putInt(
            "target_cooldown_length",
            COOLDOWN_TICKS
        );

        return new StructureTemplate.StructureBlockInfo(
            info.pos(),
            Blocks.TRIAL_SPAWNER.defaultBlockState(),
            nbt
        );
    }

    @Override
    public MapCodec<? extends StructureProcessor> codec() {
        return CODEC;
    }

    private static CompoundTag config(
        String mob,
        double health,
        String loot
    ) {
        CompoundTag data = new CompoundTag();
        data.put(
            "entity",
            gatekeeper(
                mob,
                health
            )
        );

        CompoundTag config = new CompoundTag();
        config.put(
            "spawn_potentials",
            weighted(data)
        );

        CompoundTag table = new CompoundTag();
        table.putString(
            "data",
            loot
        );
        table.putInt(
            "weight",
            1
        );
        ListTag tables = new ListTag();
        tables.add(table);
        config.put(
            "loot_tables_to_eject",
            tables
        );

        config.putFloat(
            "total_mobs",
            GATEKEEPERS
        );
        config.putFloat(
            "simultaneous_mobs",
            GATEKEEPERS
        );
        config.putFloat(
            "total_mobs_added_per_player",
            0
        );
        config.putFloat(
            "simultaneous_mobs_added_per_player",
            0
        );
        return config;
    }

    private static ListTag weighted(CompoundTag data) {
        CompoundTag entry = new CompoundTag();
        entry.put(
            "data",
            data
        );
        entry.putInt(
            "weight",
            1
        );

        ListTag list = new ListTag();
        list.add(entry);
        return list;
    }

    private static CompoundTag gatekeeper(
        String mob,
        double health
    ) {
        CompoundTag entity = new CompoundTag();
        entity.putString(
            "id",
            mob
        );

        ListTag attributes = new ListTag();
        attributes.add(attribute(
            "minecraft:max_health",
            health
        ));
        GATEKEEPER.entrySet()
            .stream()
            .sorted(Map.Entry.comparingByKey())
            .forEach(entry -> attributes.add(attribute(
                entry.getKey(),
                entry.getValue()
            )));
        entity.put(
            "attributes",
            attributes
        );

        entity.putFloat(
            "Health",
            (float) health
        );
        entity.putBoolean(
            "PersistenceRequired",
            true
        );
        return entity;
    }

    private static CompoundTag attribute(
        String id,
        double base
    ) {
        CompoundTag attribute = new CompoundTag();
        attribute.putString(
            "id",
            id
        );
        attribute.putDouble(
            "base",
            base
        );
        return attribute;
    }

    private static boolean mobExists(String id) {
        Identifier key = Identifier.tryParse(id);
        return key != null && BuiltInRegistries.ENTITY_TYPE.containsKey(key);
    }
}
