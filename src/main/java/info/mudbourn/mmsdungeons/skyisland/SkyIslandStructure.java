package info.mudbourn.mmsdungeons.skyisland;

import com.mojang.serialization.MapCodec;
import info.mudbourn.mmsdungeons.MmsDungeons;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

public final class SkyIslandStructure extends Structure {

    public static final MapCodec<SkyIslandStructure> CODEC = simpleCodec(SkyIslandStructure::new);

    private static final StructureType<SkyIslandStructure> TYPE = () -> CODEC;
    private static final long MIX_X = 0x9E3779B97F4A7C15L;
    private static final long MIX_Z = 0xC2B2AE3D27D4EB4FL;

    public SkyIslandStructure(Structure.StructureSettings settings) {
        super(settings);
    }

    public static void register() {
        Registry.register(BuiltInRegistries.STRUCTURE_TYPE, MmsDungeons.id("sky_island"), TYPE);
    }

    @Override
    public StructureType<?> type() {
        return TYPE;
    }

    @Override
    public Optional<GenerationStub> findValidGenerationPoint(GenerationContext context) {
        return findGenerationPoint(context);
    }

    @Override
    public Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        ChunkPos chunk = context.chunkPos();

        Optional<BlockPos> centre = IslandMap.forStructures(context.randomState()).centreAt(chunk.getMinBlockX(), chunk.getMinBlockZ());

        if (centre.isEmpty() || !ChunkPos.containing(centre.get()).equals(chunk)) {
            return Optional.empty();
        }

        BlockPos middle = centre.get();

        long shapeSeed = context.seed() ^ (middle.getX() * MIX_X) ^ (middle.getZ() * MIX_Z);

        Identifier[] biomes = new Identifier[4];

        for (int quadrant = 0; quadrant < biomes.length; quadrant++) {
            biomes[quadrant] = IslandQuadrants.biome(context.seed(), middle, quadrant);
        }

        BlockPos start = new BlockPos(middle.getX(), IslandShape.TOP, middle.getZ());

        return Optional.of(new GenerationStub(start, builder -> builder.addPiece(new SkyIslandPiece(middle, shapeSeed, biomes))));
    }
}
