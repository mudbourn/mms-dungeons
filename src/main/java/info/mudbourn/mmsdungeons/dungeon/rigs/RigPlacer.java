package info.mudbourn.mmsdungeons.dungeon.rigs;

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
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

// Places a rig in the scratch area and cuts it into saved tiles.
public final class RigPlacer {

    public static final int TILE = 48;
    public static final int TILES = FloorSlots.SIZE / TILE;
    public static final int EXTRA = FloorSlots.TOP_MAX_Y + 1 - FloorSlots.HEIGHT;
    public static final String NAMESPACE = "mms_dungeons";

    static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    private static final int BASE_X = 100000;
    private static final int BASE_Z = 100000;
    private static final int BASE_Y = 64;
    private static final int STRIDE = 256;

    private RigPlacer() {
    }

    public static BlockPos origin(int index) {
        return new BlockPos(BASE_X + index * STRIDE, BASE_Y, BASE_Z);
    }

    // Floors stacked, plus the spare blocks above the top floor when billy may stand there.
    public static int height(RigLayer layer, boolean billy) {
        return layer.floors() * FloorSlots.HEIGHT + (billy ? EXTRA : 0);
    }

    // Empties one tile wide column of the scratch area.
    public static void clearColumn(ServerLevel level, BlockPos origin, int height, int tileX, int tileZ) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        BlockState air = Blocks.AIR.defaultBlockState();
        for (int x = tileX * TILE; x < (tileX + 1) * TILE; x++) {
            for (int z = tileZ * TILE; z < (tileZ + 1) * TILE; z++) {
                for (int y = 0; y < height; y++) {
                    pos.set(origin.getX() + x, origin.getY() + y, origin.getZ() + z);
                    if (!level.getBlockState(pos).isAir()) {
                        level.setBlock(pos, air, FLAGS);
                    }
                }
            }
        }
    }

    // Marks every block of the scratch area that lies inside one of the given boxes.
    public static boolean[] insideMask(int height, List<BoundingBox> boxes) {
        boolean[] inside = new boolean[FloorSlots.SIZE * FloorSlots.SIZE * height];
        for (BoundingBox box : boxes) {
            for (int y = Math.max(0, box.minY()); y <= Math.min(height - 1, box.maxY()); y++) {
                for (int z = Math.max(0, box.minZ()); z <= Math.min(FloorSlots.SIZE - 1, box.maxZ()); z++) {
                    for (int x = Math.max(0, box.minX()); x <= Math.min(FloorSlots.SIZE - 1, box.maxX()); x++) {
                        inside[(y * FloorSlots.SIZE + z) * FloorSlots.SIZE + x] = true;
                    }
                }
            }
        }
        return inside;
    }

    // Swaps the air of one tile wide column that lies outside every box for structure void, so a pasted rig leaves the rock around its rooms alone.
    public static void voidColumn(
        ServerLevel level,
        BlockPos origin,
        int height,
        boolean[] inside,
        int tileX,
        int tileZ
    ) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        BlockState empty = Blocks.STRUCTURE_VOID.defaultBlockState();
        for (int y = 0; y < height; y++) {
            for (int z = tileZ * TILE; z < (tileZ + 1) * TILE; z++) {
                for (int x = tileX * TILE; x < (tileX + 1) * TILE; x++) {
                    if (!inside[(y * FloorSlots.SIZE + z) * FloorSlots.SIZE + x]) {
                        pos.set(origin.getX() + x, origin.getY() + y, origin.getZ() + z);
                        if (level.getBlockState(pos).isAir()) {
                            level.setBlock(pos, empty, FLAGS);
                        }
                    }
                }
            }
        }
    }

    public static void placeFloor(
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

    // Saves one column of the rig as tiles at most 48 tall and returns the folder they land in.
    public static Path saveColumn(
        ServerLevel level,
        RigLayer layer,
        int index,
        BlockPos origin,
        int height,
        int tileX,
        int tileZ
    ) throws IOException {
        StructureTemplateManager templates = level.getStructureTemplateManager();
        Path folder = null;
        for (int y = 0; y * TILE < height; y++) {
            Identifier id = Identifier.fromNamespaceAndPath(
                NAMESPACE,
                "labyrinth_rigs/" + layer.id() + "/r" + index + "/tile_" + tileX + "_" + tileZ + "_" + y
            );
            StructureTemplate tile = templates.getOrCreate(id);
            BlockPos corner = origin.offset(tileX * TILE, y * TILE, tileZ * TILE);
            Vec3i size = new Vec3i(TILE, Math.min(TILE, height - y * TILE), TILE);
            tile.fillFromWorld(level, corner, size, false, List.of(Blocks.STRUCTURE_VOID));
            if (!templates.save(id)) {
                throw new IOException("Could not save " + id);
            }
            folder = templates.worldTemplates().createAndValidatePathToStructure(id).getParent();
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
