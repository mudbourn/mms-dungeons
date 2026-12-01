package info.mudbourn.mmsdungeons.dungeon;

import com.mojang.serialization.MapCodec;
import info.mudbourn.mmsdungeons.MmsDungeons;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.JigsawBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import org.jspecify.annotations.Nullable;

// Turns Deadly Deadly Dungeon's ruined Nether portal trial room into a ruined Aerial Hell portal room with a stellar lighter reward.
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
    private static final List<String> STONES = List.of(
        "aerialhell:stellar_cobblestone",
        "aerialhell:stellar_cobblestone",
        "aerialhell:stellar_cobblestone",
        "aerialhell:stellar_cobblestone",
        "aerialhell:mossy_stellar_cobblestone",
        "aerialhell:mossy_stellar_cobblestone",
        "aerialhell:mossy_stellar_cobblestone",
        "aerialhell:stellar_stone",
        "aerialhell:stellar_stone",
        "aerialhell:stellar_stone"
    );
    private static final int DOOR_WIDTH = 1;
    private static final int DOOR_HEIGHT = 3;
    private static final int DOOR_DEPTH = 2;

    private final boolean openDoors;
    private final Map<Block, Block> swaps = new HashMap<>();
    private final List<Block> stones = new ArrayList<>();
    private final List<Door> doors = new ArrayList<>();

    // openDoors cuts a doorway where each hall of the room would have connected, for a room standing alone.
    public AerialPortalRoom(boolean openDoors) {
        this.openDoors = openDoors;
        swap(Blocks.OBSIDIAN, "aerialhell:stellar_portal_frame_block");
        swap(Blocks.CRYING_OBSIDIAN, "aerialhell:stellar_portal_frame_ore");
        swap(Blocks.MAGMA_BLOCK, "aerialhell:magmatic_gel_block");
        swap(Blocks.FIRE, "aerialhell:crystallized_fire");
        swap(Blocks.LAVA, "aerialhell:liquid_of_the_gods");
        for (String id : STONES) {
            Block block = block(id);
            if (block != null) {
                stones.add(block);
            }
        }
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
        if (state.is(Blocks.JIGSAW) && nbt != null && openDoors) {
            // The block state is still in template space here; only the position has been moved, so turn the facing to match.
            Direction front = JigsawBlock.getFrontFacing(state.mirror(settings.getMirror()).rotate(settings.getRotation()));
            if (front.getAxis().isHorizontal() && nbt.getStringOr("pool", "").contains("/halls_")) {
                doors.add(new Door(info.pos(), front));
            }
            return info;
        }
        if (state.is(Blocks.NETHERRACK) && !stones.isEmpty()) {
            Block stone = stones.get(Math.floorMod((int) Mth.getSeed(info.pos()), stones.size()));
            return new StructureTemplate.StructureBlockInfo(info.pos(), stone.defaultBlockState(), info.nbt());
        }
        Block target = swaps.get(state.getBlock());
        if (target == null) {
            return info;
        }
        return new StructureTemplate.StructureBlockInfo(info.pos(), DddMaterial.copyShape(state, target), info.nbt());
    }

    @Override
    public List<StructureTemplate.StructureBlockInfo> finalizeProcessing(
        ServerLevelAccessor level,
        BlockPos offset,
        BlockPos pivot,
        List<StructureTemplate.StructureBlockInfo> originals,
        List<StructureTemplate.StructureBlockInfo> processed,
        StructurePlaceSettings settings
    ) {
        if (doors.isEmpty()) {
            return processed;
        }
        int floor = Integer.MAX_VALUE;
        for (StructureTemplate.StructureBlockInfo info : processed) {
            floor = Math.min(floor, info.pos().getY());
        }
        LongOpenHashSet cells = new LongOpenHashSet();
        for (Door door : doors) {
            if (door.pos().getY() == floor) {
                door.addCells(cells);
            }
        }
        List<StructureTemplate.StructureBlockInfo> out = new ArrayList<>(processed.size());
        for (StructureTemplate.StructureBlockInfo info : processed) {
            boolean cut = cells.contains(info.pos().asLong());
            out.add(cut ? new StructureTemplate.StructureBlockInfo(info.pos(), Blocks.AIR.defaultBlockState(), null) : info);
        }
        return out;
    }

    @Override
    public MapCodec<? extends StructureProcessor> codec() {
        return MapCodec.unit(this);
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

    private record Door(BlockPos pos, Direction front) {

        void addCells(LongOpenHashSet cells) {
            Direction inward = front.getOpposite();
            Direction side = front.getClockWise();
            for (int depth = 0; depth <= DOOR_DEPTH; depth++) {
                for (int height = 1; height <= DOOR_HEIGHT; height++) {
                    for (int across = -DOOR_WIDTH; across <= DOOR_WIDTH; across++) {
                        cells.add(pos.relative(inward, depth).above(height).relative(side, across).asLong());
                    }
                }
            }
        }
    }
}
