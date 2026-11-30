package info.mudbourn.mmsdungeons.dungeon.floors;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.JigsawBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

// Places a layout in the scratch area and cuts it into saved tiles.
public final class FloorPlacer {

    public static final int TILE = 48;
    public static final int TILES = FloorSlots.SIZE / TILE;
    public static final String NAMESPACE = "mms_dungeons";

    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    private static final int BASE_X = 100000;
    private static final int BASE_Z = 100000;
    private static final int BASE_Y = 64;
    private static final int STRIDE = 256;

    private FloorPlacer() {
    }

    public static BlockPos origin(int index) {
        return new BlockPos(BASE_X + index * STRIDE, BASE_Y, BASE_Z);
    }

    public static int height(boolean top) {
        return top ? FloorSlots.TOP_MAX_Y + 1 : FloorSlots.HEIGHT;
    }

    public static void clear(ServerLevel level, BlockPos origin, int height) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        BlockState air = Blocks.AIR.defaultBlockState();
        for (int x = 0; x < FloorSlots.SIZE; x++) {
            for (int z = 0; z < FloorSlots.SIZE; z++) {
                for (int y = 0; y < height; y++) {
                    pos.set(origin.getX() + x, origin.getY() + y, origin.getZ() + z);
                    if (!level.getBlockState(pos).isAir()) {
                        level.setBlock(pos, air, FLAGS);
                    }
                }
            }
        }
    }

    public static void place(
        ServerLevel level,
        FloorCatalog catalog,
        List<FloorPiece> pieces,
        boolean[] kept,
        BlockPos origin,
        RandomSource random
    ) {
        for (int i = 0; i < pieces.size(); i++) {
            if (!kept[i]) {
                continue;
            }
            FloorPiece piece = pieces.get(i);
            StructureTemplate template = catalog.variant(piece.id(), piece.rotation()).template();
            BlockPos at = origin.offset(piece.pos());
            StructurePlaceSettings settings = new StructurePlaceSettings()
                .setRotation(piece.rotation())
                .setIgnoreEntities(true);
            template.placeInWorld(level, at, at, settings, random, FLAGS);
        }
    }

    // Swaps each jigsaw that joins two pieces for its own final state.
    public static void resolveJoins(ServerLevel level, BlockPos origin, List<BlockPos> joins) {
        for (BlockPos join : joins) {
            BlockPos at = origin.offset(join);
            if (level.getBlockEntity(at) instanceof JigsawBlockEntity jigsaw) {
                level.setBlock(at, finalState(level, jigsaw.getFinalState()), FLAGS);
            }
        }
    }

    // Saves the floor as a grid of tiles and returns the folder they land in.
    public static Path saveTiles(
        ServerLevel level,
        int tier,
        int index,
        BlockPos origin,
        int height
    ) throws IOException {
        StructureTemplateManager templates = level.getStructureTemplateManager();
        Path folder = null;
        for (int x = 0; x < TILES; x++) {
            for (int z = 0; z < TILES; z++) {
                Identifier id = Identifier.fromNamespaceAndPath(
                    NAMESPACE,
                    "labyrinth_floors/t" + tier + "/f" + index + "/tile_" + x + "_" + z
                );
                StructureTemplate tile = templates.getOrCreate(id);
                BlockPos corner = origin.offset(x * TILE, 0, z * TILE);
                tile.fillFromWorld(level, corner, new Vec3i(TILE, height, TILE), false, List.of(Blocks.STRUCTURE_VOID));
                if (!templates.save(id)) {
                    throw new IOException("Could not save " + id);
                }
                folder = templates.worldTemplates().createAndValidatePathToStructure(id).getParent();
            }
        }
        return folder;
    }

    private static BlockState finalState(ServerLevel level, String text) {
        try {
            return BlockStateParser.parseForBlock(level.holderLookup(Registries.BLOCK), text, true).blockState();
        } catch (CommandSyntaxException e) {
            return Blocks.AIR.defaultBlockState();
        }
    }
}
