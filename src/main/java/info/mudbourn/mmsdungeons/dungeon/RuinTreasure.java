package info.mudbourn.mmsdungeons.dungeon;

import com.mojang.serialization.MapCodec;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import org.jspecify.annotations.Nullable;

// Swaps the blocks of diamond in a labyrinth for blocks of the metals and gems of its tier.
public final class RuinTreasure implements StructureProcessor {

    private static final long SALT = 5L;

    private static final RuinTreasure PERICULUM = new RuinTreasure(
        new Block[] {Blocks.REDSTONE_BLOCK, Blocks.GOLD_BLOCK, Blocks.DIAMOND_BLOCK, Blocks.NETHERITE_BLOCK},
        new int[] {30, 25, 25, 20}
    );

    private static final Map<DddRuin.Level, RuinTreasure> BY_LEVEL = new EnumMap<>(Map.of(
        DddRuin.Level.SANCTUARY, new RuinTreasure(
            new Block[] {Blocks.IRON_BLOCK, Blocks.COPPER_BLOCK.asList().getFirst(), Blocks.GOLD_BLOCK},
            new int[] {45, 35, 20}
        ),
        DddRuin.Level.DEEP, new RuinTreasure(
            new Block[] {Blocks.DIAMOND_BLOCK, Blocks.GOLD_BLOCK, Blocks.EMERALD_BLOCK, Blocks.NETHERITE_BLOCK},
            new int[] {35, 30, 25, 10}
        ),
        DddRuin.Level.PERICULUM_UPPER, PERICULUM,
        DddRuin.Level.PERICULUM_LOWER, PERICULUM
    ));

    private final Block[] blocks;
    private final int[] weights;
    private final int total;

    private RuinTreasure(Block[] blocks, int[] weights) {
        this.blocks = blocks;
        this.weights = weights;
        int sum = 0;
        for (int weight : weights) {
            sum += weight;
        }
        this.total = sum;
    }

    public static RuinTreasure of(DddRuin.Level level) {
        return BY_LEVEL.get(level);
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
        if (!info.state().is(Blocks.DIAMOND_BLOCK)) {
            return info;
        }
        Block pick = pick(LushAccent.roll(info.pos(), SALT));
        return new StructureTemplate.StructureBlockInfo(info.pos(), pick.defaultBlockState(), info.nbt());
    }

    private Block pick(float roll) {
        int target = (int) (roll * total);
        for (int i = 0; i < blocks.length; i++) {
            target -= weights[i];
            if (target < 0) {
                return blocks[i];
            }
        }
        return blocks[blocks.length - 1];
    }

    @Override
    public MapCodec<? extends StructureProcessor> codec() {
        return MapCodec.unit(this);
    }
}
