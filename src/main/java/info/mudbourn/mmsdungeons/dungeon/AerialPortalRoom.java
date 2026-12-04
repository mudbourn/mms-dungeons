package info.mudbourn.mmsdungeons.dungeon;

import com.mojang.serialization.MapCodec;
import info.mudbourn.mmsdungeons.MmsDungeons;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pools.SinglePoolElement;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import org.jspecify.annotations.Nullable;

// Turns Deadly Deadly Dungeon's ruined Nether portal trial room into a ruined Aerial Hell portal room with a stellar lighter and frame blocks as the reward.
public final class AerialPortalRoom implements StructureProcessor {

    public static final String NORMAL_LOOT = MmsDungeons.MOD_ID + ":aerial_portal/trial_normal";
    public static final String OMINOUS_LOOT = MmsDungeons.MOD_ID + ":aerial_portal/trial_ominous";
    // DDD's vault loot in this room and the tables that replace it.
    private static final Map<String, String> VAULT_LOOT = Map.of(
        "ddd:vault/normal_pig", MmsDungeons.MOD_ID + ":aerial_portal/vault_normal",
        "ddd:vault/ominous_pig", MmsDungeons.MOD_ID + ":aerial_portal/vault_ominous"
    );

    // DDD's Rotten Key components on the vault's key, removed so a plain trial key opens it.
    private static final Pattern ROTTEN_KEY = Pattern.compile(",components:\\{\"minecraft:item_name\":\"(Ominous )?Rotten Key\",\"minecraft:custom_model_data\":\\{strings:\\[\"(ominous_)?rotten_key\"]}}");

    private static final String DDD_NAMESPACE = "ddd";
    private static final Set<String> ROOMS = Set.of("dungeon_hall_plains_rotten_3", "dungeon_hall_plains_rotten_4");
    private static final List<String> MOBS = List.of(
        "aerialhell:fat_phantom",
        "aerialhell:shadow_troll",
        "aerialhell:crystal_golem",
        "aerialhell:mud_golem",
        "aerialhell:stellar_stone_automaton"
    );
    // Gatekeepers the spawner sends, all at once.
    private static final int GATEKEEPERS = 2;
    // Gatekeeper stats each spawned mob gets in place of its own.
    private static final Map<String, Double> GATEKEEPER = Map.of(
        "minecraft:armor", 10.0,
        "minecraft:attack_damage", 12.0,
        "minecraft:knockback_resistance", 0.6,
        "minecraft:follow_range", 48.0
    );
    // Ground blocks around Aerial Hell's ground portal ruins, weighted as its first ruin uses them.
    private static final Map<String, Integer> GROUND = Map.of(
        "aerialhell:stellar_dirt", 37,
        "aerialhell:stellar_coarse_dirt", 13,
        "aerialhell:stellar_stone_bricks", 10,
        "aerialhell:stellar_cobblestone", 10,
        "aerialhell:mossy_stellar_cobblestone", 5,
        "aerialhell:polished_glaucophanite", 4
    );

    // Blocks that fill the missing frame slots of Aerial Hell's ruined portals.
    private static final List<String> JUNK = List.of("aerialhell:stellar_cobblestone", "aerialhell:mossy_stellar_cobblestone");

    private final Map<Block, Block> swaps = new HashMap<>();
    private final List<Block> groundMix = new ArrayList<>();
    private final List<Block> junk = new ArrayList<>();

    public AerialPortalRoom() {
        swap(Blocks.OBSIDIAN, "aerialhell:stellar_portal_frame_block");
        swap(Blocks.MAGMA_BLOCK, "aerialhell:stellar_coarse_dirt");
        swap(Blocks.LAVA, "aerialhell:stellar_coarse_dirt");
        swap(Blocks.FIRE, "aerialhell:fluorite_lantern");
        for (String id : JUNK) {
            Block block = block(id);
            if (block != null) {
                junk.add(block);
            }
        }
        GROUND.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry -> {
            Block block = block(entry.getKey());
            for (int i = 0; block != null && i < entry.getValue(); i++) {
                groundMix.add(block);
            }
        });
    }

    public static boolean isRoom(StructurePiece piece) {
        return piece instanceof PoolElementStructurePiece pool && pool.getElement() instanceof SinglePoolElement single && isRoom(single.getTemplateLocation());
    }

    public static boolean isRoom(Identifier template) {
        return template.getNamespace().equals(DDD_NAMESPACE) && ROOMS.stream().anyMatch(template.getPath()::endsWith);
    }

    // Whether a trial spawner is one of this room's, already rewritten.
    public static boolean isPortalSpawner(CompoundTag nbt) {
        for (Tag entry : nbt.getCompoundOrEmpty("normal_config").getListOrEmpty("loot_tables_to_eject")) {
            if (entry instanceof CompoundTag weighted && NORMAL_LOOT.equals(weighted.getStringOr("data", ""))) {
                return true;
            }
        }
        return false;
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
        BlockState state = info.state();
        CompoundTag nbt = info.nbt();
        if (state.is(Blocks.TRIAL_SPAWNER) && nbt != null) {
            return swapSpawner(info, nbt);
        }
        if (state.is(Blocks.COMMAND_BLOCK) && nbt != null) {
            return swapVaultCommand(info, nbt);
        }
        if (state.is(Blocks.NETHERRACK) && !groundMix.isEmpty()) {
            return pick(info, groundMix);
        }
        if (state.is(Blocks.CRYING_OBSIDIAN) && !junk.isEmpty()) {
            return pick(info, junk);
        }
        Block target = swaps.get(state.getBlock());
        if (target == null) {
            return info;
        }
        return new StructureTemplate.StructureBlockInfo(info.pos(), DddMaterial.copyShape(state, target), info.nbt());
    }

    @Override
    public MapCodec<? extends StructureProcessor> codec() {
        return MapCodec.unit(this);
    }

    private static StructureTemplate.StructureBlockInfo pick(StructureTemplate.StructureBlockInfo info, List<Block> blocks) {
        Block block = blocks.get(Math.floorMod((int) Mth.getSeed(info.pos()), blocks.size()));
        return new StructureTemplate.StructureBlockInfo(info.pos(), block.defaultBlockState(), info.nbt());
    }

    private void swap(Block from, String to) {
        Block block = block(to);
        if (block != null) {
            swaps.put(from, block);
        }
    }

    private static @Nullable Block block(String id) {
        Identifier key = Identifier.tryParse(id);
        return key == null ? null : BuiltInRegistries.BLOCK.getOptional(key).orElse(null);
    }

    private static StructureTemplate.StructureBlockInfo swapSpawner(StructureTemplate.StructureBlockInfo info, CompoundTag nbt) {
        List<String> present = MOBS.stream().filter(AerialPortalRoom::mobExists).toList();
        if (present.isEmpty()) {
            return info;
        }
        String mob = present.get(Math.floorMod((int) Mth.getSeed(info.pos()), present.size()));
        CompoundTag copy = nbt.copy();
        copy.remove("spawn_data");
        copy.put("normal_config", swapConfig(copy.getCompoundOrEmpty("normal_config"), mob, 500, NORMAL_LOOT));
        if (copy.contains("ominous_config")) {
            copy.put("ominous_config", swapConfig(copy.getCompoundOrEmpty("ominous_config"), mob, 1000, OMINOUS_LOOT));
        }
        return new StructureTemplate.StructureBlockInfo(info.pos(), info.state(), copy);
    }

    private static StructureTemplate.StructureBlockInfo swapVaultCommand(StructureTemplate.StructureBlockInfo info, CompoundTag nbt) {
        String command = nbt.getStringOr("Command", "");
        String swapped = command;
        for (Map.Entry<String, String> entry : VAULT_LOOT.entrySet()) {
            swapped = swapped.replace("\"" + entry.getKey() + "\"", "\"" + entry.getValue() + "\"");
        }
        swapped = ROTTEN_KEY.matcher(swapped).replaceAll("");
        if (swapped.equals(command)) {
            return info;
        }
        CompoundTag copy = nbt.copy();
        copy.putString("Command", swapped);
        return new StructureTemplate.StructureBlockInfo(info.pos(), info.state(), copy);
    }

    private static CompoundTag swapConfig(CompoundTag config, String mob, double health, String loot) {
        for (Tag potential : config.getListOrEmpty("spawn_potentials")) {
            if (potential instanceof CompoundTag weighted) {
                weighted.getCompoundOrEmpty("data").put("entity", gatekeeper(mob, health));
            }
        }
        CompoundTag ejected = new CompoundTag();
        ejected.putString("data", loot);
        ejected.putInt("weight", 1);
        ListTag tables = new ListTag();
        tables.add(ejected);
        config.put("loot_tables_to_eject", tables);
        config.putFloat("total_mobs", GATEKEEPERS);
        config.putFloat("simultaneous_mobs", GATEKEEPERS);
        config.putFloat("total_mobs_added_per_player", 0);
        config.putFloat("simultaneous_mobs_added_per_player", 0);
        return config;
    }

    private static CompoundTag gatekeeper(String mob, double health) {
        CompoundTag entity = new CompoundTag();
        entity.putString("id", mob);
        ListTag attributes = new ListTag();
        attributes.add(attribute("minecraft:max_health", health));
        GATEKEEPER.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry -> attributes.add(attribute(entry.getKey(), entry.getValue())));
        entity.put("attributes", attributes);
        entity.putFloat("Health", (float) health);
        entity.putBoolean("PersistenceRequired", true);
        return entity;
    }

    private static CompoundTag attribute(String id, double base) {
        CompoundTag attribute = new CompoundTag();
        attribute.putString("id", id);
        attribute.putDouble("base", base);
        return attribute;
    }

    private static boolean mobExists(String id) {
        Identifier key = Identifier.tryParse(id);
        return key != null && BuiltInRegistries.ENTITY_TYPE.containsKey(key);
    }
}
