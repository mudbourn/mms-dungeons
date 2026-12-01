package info.mudbourn.mmsdungeons.dungeon;

import info.mudbourn.mmsdungeons.dungeon.rigs.RigBacking;
import info.mudbourn.mmsdungeons.dungeon.rigs.RigCatalog;
import info.mudbourn.mmsdungeons.dungeon.rigs.RigLayer;
import info.mudbourn.mmsdungeons.dungeon.rigs.RigPlacer;
import info.mudbourn.mmsdungeons.dungeon.rigs.RigTransform;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;

// Starts a labyrinth layer from a prebuilt rig: one tile piece for each saved tile, turned and mirrored to fill the site's footprint, and entrance tunnels from the rig's outer doorways.
public final class LabyrinthRigs {

    private static final long RIG_SALT = 0x726967L;
    private static final int REFERENCE_CHUNKS = 8;
    private static final int TILE = RigPlacer.TILE;

    private LabyrinthRigs() {
    }

    // Whether a layer builds from rigs: decided once from the rigs loaded at server start, then saved in the world.
    public static boolean backed(DddRuin.Level level) {
        return RigBacking.backed(layer(level));
    }

    private static RigLayer layer(DddRuin.Level level) {
        return RigLayer.byId(level.getSerializedName()).orElseThrow();
    }

    // The start of a layer's labyrinth for the site holding the start chunk, or empty when no tunnel reaches cave air.
    public static Optional<Structure.GenerationStub> start(Structure.GenerationContext context, DddRuin ruin) {
        ChunkPos chunk = context.chunkPos();
        BlockPos middle = chunk.getMiddleBlockPosition(ruin.minY());
        LabyrinthSites.Site site = LabyrinthSites.siteAt(context.seed(), middle.getX(), middle.getZ());
        List<RigCatalog.Rig> rigs = RigCatalog.of(layer(ruin.level()));
        if (site == null || rigs.isEmpty()) {
            return Optional.empty();
        }
        long layout = ruin.sanctuary() ? context.seed() : DungeonGeneration.layoutSeed(context.seed());
        long roll = LabyrinthSites.mix(layout ^ RIG_SALT ^ LabyrinthSites.mix(site.key() * 31 + ruin.level().ordinal()));
        RigCatalog.Rig rig = rigs.get((int) Math.floorMod(roll >>> 8, (long) rigs.size()));
        Rotation rotation = Rotation.values()[(int) (roll >>> 40 & 3)];
        Mirror mirror = (roll >>> 44 & 1) == 0 ? Mirror.NONE : Mirror.LEFT_RIGHT;
        RigTransform transform = new RigTransform(rotation, mirror);
        BlockPos base = new BlockPos(site.minX(), ruin.minY(), site.minZ());

        List<StructurePiece> pieces = tiles(rig, ruin, transform, base, LabyrinthPalette.choiceAt(
            context.seed(),
            context.chunkGenerator(),
            context.randomState(),
            new BlockPos(site.centerX(), ruin.minY(), site.centerZ()),
            ruin
        ));
        List<BoundingBox> ruins = rig.boxes().stream().map(box -> shift(transform.map(box), base)).toList();
        List<DddPruning.Doorway> doorways = rig.openings().stream()
            .map(opening -> new DddPruning.Doorway(base.offset(transform.map(opening.pos())), transform.map(opening.facing())))
            .toList();
        BoundingBox reach = new BoundingBox(
            (chunk.x() - REFERENCE_CHUNKS) * 16 + 1,
            ruin.minY(),
            (chunk.z() - REFERENCE_CHUNKS) * 16 + 1,
            (chunk.x() + REFERENCE_CHUNKS) * 16 + 14,
            ruin.maxY(),
            (chunk.z() + REFERENCE_CHUNKS) * 16 + 14
        );
        List<DddEntranceTunnel> tunnels = DddPruning.tunnels(
            doorways,
            ruins,
            ruin,
            new BlockPos(site.centerX(), ruin.minY(), site.centerZ()),
            reach,
            context.chunkGenerator(),
            context.randomState(),
            context.heightAccessor()
        );
        if (tunnels.isEmpty()) {
            return Optional.empty();
        }
        pieces.addAll(tunnels);
        return Optional.of(new Structure.GenerationStub(middle, builder -> pieces.forEach(builder::addPiece)));
    }

    private static List<StructurePiece> tiles(
        RigCatalog.Rig rig,
        DddRuin ruin,
        RigTransform transform,
        BlockPos base,
        int palette
    ) {
        List<StructurePiece> pieces = new ArrayList<>();
        for (int x = 0; x < RigPlacer.TILES; x++) {
            for (int z = 0; z < RigPlacer.TILES; z++) {
                for (int y = 0; y * TILE < rig.height(); y++) {
                    Identifier id = Identifier.fromNamespaceAndPath(
                        RigPlacer.NAMESPACE,
                        "labyrinth_rigs/" + rig.layer().id() + "/r" + rig.index() + "/tile_" + x + "_" + z + "_" + y
                    );
                    BlockPos origin = new BlockPos(x * TILE, 0, z * TILE);
                    BlockPos anchor = base.offset(transform.map(origin)).above(y * TILE);
                    int height = Math.min(TILE, rig.height() - y * TILE);
                    BoundingBox box = BoundingBox.fromCorners(
                        anchor,
                        anchor.offset(transform.raw(new BlockPos(TILE - 1, 0, TILE - 1))).above(height - 1)
                    );
                    pieces.add(new LabyrinthRigPiece(id, anchor, transform.rotation(), transform.mirror(), ruin, palette, box));
                }
            }
        }
        return pieces;
    }

    private static BoundingBox shift(BoundingBox box, BlockPos base) {
        return box.moved(base.getX(), base.getY(), base.getZ());
    }
}
