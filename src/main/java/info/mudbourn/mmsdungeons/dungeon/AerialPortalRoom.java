package info.mudbourn.mmsdungeons.dungeon;

import com.mojang.serialization.MapCodec;
import info.mudbourn.mmsdungeons.MmsDungeons;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import org.jspecify.annotations.Nullable;

// Turns Deadly Deadly Dungeon's ruined Nether portal trial room into a ruined Aerial Hell portal room with a stellar lighter and frame blocks as the reward.
public final class AerialPortalRoom implements StructureProcessor {

    public static final String NORMAL_LOOT = MmsDungeons.MOD_ID + ":aerial_portal/trial_normal";
    public static final String OMINOUS_LOOT = MmsDungeons.MOD_ID + ":aerial_portal/trial_ominous";

    private static final String DDD_NAMESPACE = "ddd";
    private static final Set<String> ROOMS = Set.of("dungeon_hall_plains_rotten_3", "dungeon_hall_plains_rotten_4");
    private static final List<String> MOBS = List.of(
        "aerialhell:shadow_troll",
        "aerialhell:crystal_golem",
        "aerialhell:mud_golem",
        "aerialhell:stellar_stone_automaton"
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
        copy.put("normal_config", swapConfig(copy.getCompoundOrEmpty("normal_config"), mob, NORMAL_LOOT));
        if (copy.contains("ominous_config")) {
            copy.put("ominous_config", swapConfig(copy.getCompoundOrEmpty("ominous_config"), mob, OMINOUS_LOOT));
        }
        return new StructureTemplate.StructureBlockInfo(info.pos(), info.state(), copy);
    }

    private static CompoundTag swapConfig(CompoundTag config, String mob, String loot) {
        for (Tag potential : config.getListOrEmpty("spawn_potentials")) {
            if (potential instanceof CompoundTag weighted) {
                weighted.getCompoundOrEmpty("data").getCompoundOrEmpty("entity").putString("id", mob);
            }
        }
        CompoundTag ejected = new CompoundTag();
        ejected.putString("data", loot);
        ejected.putInt("weight", 1);
        ListTag tables = new ListTag();
        tables.add(ejected);
        config.put("loot_tables_to_eject", tables);
        return config;
    }

    private static boolean mobExists(String id) {
        Identifier key = Identifier.tryParse(id);
        return key != null && BuiltInRegistries.ENTITY_TYPE.containsKey(key);
    }
}
