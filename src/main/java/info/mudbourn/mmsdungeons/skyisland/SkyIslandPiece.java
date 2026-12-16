package info.mudbourn.mmsdungeons.skyisland;

import info.mudbourn.mmsdungeons.MmsDungeons;
import info.mudbourn.mmsdungeons.dungeon.DungeonBlocks;
import info.mudbourn.mmsdungeons.dungeon.DungeonPortalBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.material.Fluids;

public final class SkyIslandPiece extends StructurePiece {

    public static StructurePieceType TYPE;

    private static final int QUADRANTS = 4;
    private static final int FRAME_REACH = 2;
    private static final int HEADROOM = 4;
    private static final int POOL_LENGTH = 3;
    private static final int POOL_DEPTH = 3;
    private static final int NOTCH_HEIGHT = 3;

    private final BlockPos centre;
    private final long shapeSeed;
    private final Identifier[] biomes;

    public SkyIslandPiece(BlockPos centre, long shapeSeed, Identifier[] biomes) {
        super(TYPE, 0, boundsOf(centre));
        this.centre = centre;
        this.shapeSeed = shapeSeed;
        this.biomes = biomes;
    }

    public SkyIslandPiece(CompoundTag tag) {
        super(TYPE, tag);
        this.centre = new BlockPos(tag.getIntOr("CentreX", 0), 0, tag.getIntOr("CentreZ", 0));
        this.shapeSeed = tag.getLongOr("Shape", 0L);
        this.biomes = new Identifier[QUADRANTS];

        for (int quadrant = 0; quadrant < QUADRANTS; quadrant++) {
            this.biomes[quadrant] = Identifier.parse(tag.getStringOr("Biome" + quadrant, "minecraft:plains"));
        }
    }

    public static void register() {
        TYPE = Registry.register(
            BuiltInRegistries.STRUCTURE_PIECE,
            MmsDungeons.id("sky_island"),
            (StructurePieceType.ContextlessType) SkyIslandPiece::new
        );
    }

    private static BoundingBox boundsOf(BlockPos centre) {
        return new BoundingBox(
            centre.getX() - IslandShape.REACH,
            IslandShape.FLOOR,
            centre.getZ() - IslandShape.REACH,
            centre.getX() + IslandShape.REACH,
            IslandShape.CEILING,
            centre.getZ() + IslandShape.REACH
        );
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putInt("CentreX", centre.getX());

        tag.putInt("CentreZ", centre.getZ());

        tag.putLong("Shape", shapeSeed);

        for (int quadrant = 0; quadrant < QUADRANTS; quadrant++) {
            tag.putString("Biome" + quadrant, biomes[quadrant].toString());
        }
    }

    @Override
    public void postProcess(
        WorldGenLevel level,
        StructureManager structureManager,
        ChunkGenerator generator,
        RandomSource random,
        BoundingBox chunkBB,
        ChunkPos chunkPos,
        BlockPos referencePos
    ) {
        IslandShape shape = new IslandShape(shapeSeed);

        IslandQuadrants.Surface[] surfaces = new IslandQuadrants.Surface[QUADRANTS];

        for (int quadrant = 0; quadrant < QUADRANTS; quadrant++) {
            surfaces[quadrant] = IslandQuadrants.surface(biomes[quadrant]);
        }

        int minX = Math.max(chunkBB.minX(), boundingBox.minX());

        int maxX = Math.min(chunkBB.maxX(), boundingBox.maxX());

        int minZ = Math.max(chunkBB.minZ(), boundingBox.minZ());

        int maxZ = Math.min(chunkBB.maxZ(), boundingBox.maxZ());

        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                int dx = x - centre.getX();

                int dz = z - centre.getZ();

                if (shape.inside(dx, dz)) {
                    column(level, shape, surfaces[IslandQuadrants.quadrantOf(centre, x, z)], pos, x, z, dx, dz);
                }
            }
        }

        for (IslandShape.Waterfall waterfall : shape.waterfalls()) {
            waterfall(level, chunkBB, pos, waterfall);
        }

        portal(level, chunkBB, pos, shape);

        clouds(level, chunkBB, pos, shape);
    }

    private void column(
        WorldGenLevel level,
        IslandShape shape,
        IslandQuadrants.Surface surface,
        BlockPos.MutableBlockPos pos,
        int x,
        int z,
        int dx,
        int dz
    ) {
        int top = shape.surface(dx, dz);

        int bottom = shape.bottom(dx, dz);

        for (int y = bottom; y <= top; y++) {
            BlockState state;

            if (y == top) {
                state = surface.top().defaultBlockState();
            } else if (y >= top - IslandShape.SOIL) {
                state = surface.filler().defaultBlockState();
            } else if (shape.soil(dx, y, dz) > 0.4) {
                state = Blocks.DIRT.defaultBlockState();
            } else {
                state = Blocks.STONE.defaultBlockState();
            }

            level.setBlock(pos.set(x, y, z), state, 2);
        }
    }

    private void waterfall(
        WorldGenLevel level,
        BoundingBox chunkBB,
        BlockPos.MutableBlockPos pos,
        IslandShape.Waterfall waterfall
    ) {
        BlockState stone = Blocks.STONE.defaultBlockState();

        BlockState water = Blocks.WATER.defaultBlockState();

        BlockState air = Blocks.AIR.defaultBlockState();

        int sideX = waterfall.axisZ();

        int sideZ = waterfall.axisX();

        for (int along = waterfall.last() - POOL_LENGTH + 1; along <= waterfall.last(); along++) {
            for (int across = -1; across <= 1; across++) {
                int x = centre.getX() + waterfall.axisX() * along + sideX * across;

                int z = centre.getZ() + waterfall.axisZ() * along + sideZ * across;

                for (int y = waterfall.waterY() - POOL_DEPTH; y < waterfall.waterY(); y++) {
                    set(level, chunkBB, pos.set(x, y, z), stone);
                }

                set(level, chunkBB, pos.set(x, waterfall.waterY(), z), water);

                if (chunkBB.isInside(pos)) {
                    level.scheduleTick(pos.immutable(), Fluids.WATER, 0);
                }

                for (int y = waterfall.waterY() + 1; y <= waterfall.waterY() + NOTCH_HEIGHT; y++) {
                    set(level, chunkBB, pos.set(x, y, z), air);
                }
            }
        }

        int x = centre.getX() + waterfall.axisX() * (waterfall.last() + 1);

        int z = centre.getZ() + waterfall.axisZ() * (waterfall.last() + 1);

        for (int y = waterfall.waterY(); y >= IslandShape.FLOOR; y--) {
            set(level, chunkBB, pos.set(x, y, z), water);
        }
    }

    private void portal(WorldGenLevel level, BoundingBox chunkBB, BlockPos.MutableBlockPos pos, IslandShape shape) {
        int y = shape.surface(0, 0);

        BlockState bedrock = Blocks.BEDROCK.defaultBlockState();

        BlockState portal = DungeonBlocks.DUNGEON_PORTAL.defaultBlockState().setValue(DungeonPortalBlock.AXIS, Direction.Axis.Y);

        BlockState air = Blocks.AIR.defaultBlockState();

        for (int dx = -FRAME_REACH; dx <= FRAME_REACH; dx++) {
            for (int dz = -FRAME_REACH; dz <= FRAME_REACH; dz++) {
                boolean edgeX = Math.abs(dx) == FRAME_REACH;

                boolean edgeZ = Math.abs(dz) == FRAME_REACH;

                if (edgeX && edgeZ) {
                    continue;
                }

                int x = centre.getX() + dx;

                int z = centre.getZ() + dz;

                BlockState floor = edgeX || edgeZ ? bedrock : portal;

                set(level, chunkBB, pos.set(x, y, z), floor);

                for (int above = 1; above <= HEADROOM; above++) {
                    set(level, chunkBB, pos.set(x, y + above, z), air);
                }
            }
        }
    }

    private void clouds(WorldGenLevel level, BoundingBox chunkBB, BlockPos.MutableBlockPos pos, IslandShape shape) {
        BlockState cloud = SkyBlocks.CLOUD.defaultBlockState();

        BlockState shade = SkyBlocks.CLOUD_SHADE.defaultBlockState();

        for (IslandShape.Cloud puff : shape.clouds()) {
            int reach = (int) Math.ceil(puff.radius());

            int puffX = centre.getX() + (int) Math.round(puff.x());

            int puffZ = centre.getZ() + (int) Math.round(puff.z());

            if (puffX + reach < chunkBB.minX() || puffX - reach > chunkBB.maxX()
                || puffZ + reach < chunkBB.minZ() || puffZ - reach > chunkBB.maxZ()) {
                continue;
            }

            for (int x = puffX - reach; x <= puffX + reach; x++) {
                for (int y = IslandShape.RING_Y - reach; y <= IslandShape.RING_Y + reach; y++) {
                    for (int z = puffZ - reach; z <= puffZ + reach; z++) {
                        double dx = x - puffX;

                        double dy = y - IslandShape.RING_Y;

                        double dz = z - puffZ;

                        if (dx * dx + dy * dy + dz * dz > puff.radius() * puff.radius()) {
                            continue;
                        }

                        pos.set(x, y, z);

                        if (!chunkBB.isInside(pos) || !level.getBlockState(pos).isAir()) {
                            continue;
                        }

                        boolean lower = y < IslandShape.RING_Y && shape.shade(x - centre.getX(), y, z - centre.getZ()) > -0.35;

                        level.setBlock(pos, lower ? shade : cloud, 2);
                    }
                }
            }
        }
    }

    private static void set(WorldGenLevel level, BoundingBox chunkBB, BlockPos.MutableBlockPos pos, BlockState state) {
        if (chunkBB.isInside(pos)) {
            level.setBlock(pos, state, 2);
        }
    }
}
