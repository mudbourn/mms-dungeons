package info.mudbourn.mmsdungeons.dungeon;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import org.jspecify.annotations.Nullable;

// Fills every decorated pot in a labyrinth from the pot table of its tier: gems and metals for a player who breaks it.
public final class RuinPots implements StructureProcessor {

    public static final RuinPots SANCTUARY = new RuinPots("mms_dungeons:ddd_sanctuary/pot");
    public static final RuinPots DEEP = new RuinPots("mms_dungeons:ddd_deepslate/pot");

    private final String table;

    private RuinPots(String table) {
        this.table = table;
    }

    public static RuinPots of(DddRuin.Level level) {
        return level == DddRuin.Level.SANCTUARY ? SANCTUARY : DEEP;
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
        if (!info.state().is(Blocks.DECORATED_POT)) {
            return info;
        }
        CompoundTag nbt = info.nbt() == null ? new CompoundTag() : info.nbt().copy();
        nbt.remove("item");
        nbt.putString("LootTable", table);
        return new StructureTemplate.StructureBlockInfo(info.pos(), info.state(), nbt);
    }

    @Override
    public MapCodec<? extends StructureProcessor> codec() {
        return MapCodec.unit(this);
    }
}
