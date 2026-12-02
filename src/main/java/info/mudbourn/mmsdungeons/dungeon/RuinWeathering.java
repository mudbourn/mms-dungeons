package info.mudbourn.mmsdungeons.dungeon;

import com.mojang.serialization.MapCodec;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import org.jspecify.annotations.Nullable;

// Ages a labyrinth after its palette swap: cracked and mossy variants in clumps, at each layer's rates.
public final class RuinWeathering implements StructureProcessor {

    private static final Map<DddRuin.Level, RuinWeathering> BY_LEVEL = new EnumMap<>(Map.of(
        DddRuin.Level.SANCTUARY, new RuinWeathering(0.10F, 0.08F),
        DddRuin.Level.DEEP, new RuinWeathering(0.18F, 0.12F),
        DddRuin.Level.PERICULUM_UPPER, new RuinWeathering(0.30F, 0.04F),
        DddRuin.Level.PERICULUM_LOWER, new RuinWeathering(0.30F, 0.04F)
    ));

    private static final BlockPos CRACK_SHIFT = new BlockPos(7919, 0, 104729);

    private static final Map<Block, Block> CRACKED = Map.of(
        Blocks.STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS,
        Blocks.DEEPSLATE_BRICKS, Blocks.CRACKED_DEEPSLATE_BRICKS,
        Blocks.DEEPSLATE_TILES, Blocks.CRACKED_DEEPSLATE_TILES,
        Blocks.NETHER_BRICKS, Blocks.CRACKED_NETHER_BRICKS,
        Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS
    );

    private static final Map<Block, Block> MOSSY = Map.of(
        Blocks.STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS,
        Blocks.STONE_BRICK_STAIRS, Blocks.MOSSY_STONE_BRICK_STAIRS,
        Blocks.STONE_BRICK_SLAB, Blocks.MOSSY_STONE_BRICK_SLAB,
        Blocks.STONE_BRICK_WALL, Blocks.MOSSY_STONE_BRICK_WALL,
        Blocks.COBBLESTONE, Blocks.MOSSY_COBBLESTONE,
        Blocks.COBBLESTONE_STAIRS, Blocks.MOSSY_COBBLESTONE_STAIRS,
        Blocks.COBBLESTONE_SLAB, Blocks.MOSSY_COBBLESTONE_SLAB,
        Blocks.COBBLESTONE_WALL, Blocks.MOSSY_COBBLESTONE_WALL
    );

    private final float cracked;
    private final float mossy;

    private RuinWeathering(float cracked, float mossy) {
        this.cracked = cracked;
        this.mossy = mossy;
    }

    public static RuinWeathering of(DddRuin.Level level) {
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
        Block block = info.state().getBlock();
        BlockPos pos = info.pos();
        Block moss = MOSSY.get(block);
        if (moss != null && LushAccent.roll(pos, 3L) < mossy * 2.0F * LushAccent.clump(pos)) {
            return weathered(info, DddMaterial.copyShape(info.state(), moss));
        }
        Block crack = CRACKED.get(block);
        if (crack != null && LushAccent.roll(pos, 4L) < cracked * 2.0F * LushAccent.clump(pos.offset(CRACK_SHIFT))) {
            return weathered(info, crack.defaultBlockState());
        }
        return info;
    }

    private static StructureTemplate.StructureBlockInfo weathered(StructureTemplate.StructureBlockInfo info, BlockState state) {
        return new StructureTemplate.StructureBlockInfo(info.pos(), state, info.nbt());
    }

    @Override
    public MapCodec<? extends StructureProcessor> codec() {
        return MapCodec.unit(this);
    }
}
