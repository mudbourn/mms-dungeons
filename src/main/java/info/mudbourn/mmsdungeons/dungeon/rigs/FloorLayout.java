package info.mudbourn.mmsdungeons.dungeon.rigs;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.FrontAndTop;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.JigsawBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.JigsawBlockEntity;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.JigsawBlockInfo;

// Grows a floor breadth-first from the fixed entry doorways by matching jigsaw connectors.
public final class FloorLayout {

    public static final String TOP_ONLY = "dungeon_room_billy";

    private record Open(JigsawBlockInfo source, int parent) {
    }

    private final FloorCatalog catalog;
    private final RandomSource random;
    private final Set<Identifier> covered;
    private final boolean top;
    private final List<FloorSlots.Entry> entries;
    private final boolean ground;
    private final Archetype archetype;
    private final Map<Identifier, Integer> scores = new HashMap<>();
    private final PieceGrid grid = new PieceGrid();
    private final List<FloorPiece> pieces = new ArrayList<>();
    private final Deque<Open> queue = new ArrayDeque<>();

    public FloorLayout(
        FloorCatalog catalog,
        RandomSource random,
        Set<Identifier> covered,
        boolean top,
        List<FloorSlots.Entry> entries,
        boolean ground,
        Archetype archetype
    ) {
        this.catalog = catalog;
        this.random = random;
        this.covered = covered;
        this.top = top;
        this.entries = entries;
        this.ground = ground;
        this.archetype = archetype;
    }

    // Every piece placed before dead ends are removed, parents before children.
    public List<FloorPiece> build() {
        FloorSlots.reserved(ground).forEach(grid::add);
        for (FloorSlots.Entry entry : entries) {
            queue.add(new Open(entryJigsaw(entry), -1));
        }
        while (!queue.isEmpty()) {
            Open open = queue.poll();
            FloorPiece piece = fit(open);
            if (piece == null) {
                continue;
            }
            pieces.add(piece);
            grid.add(piece.box());
            covered.add(piece.id());
            if (piece.kind() == FloorPiece.Kind.COMMON) {
                continue;
            }
            for (JigsawBlockInfo jigsaw : piece.jigsaws()) {
                if (!jigsaw.pos().equals(piece.ownDoor()) && catalog.followable(jigsaw.pool())) {
                    queue.add(new Open(jigsaw, pieces.size() - 1));
                }
            }
        }
        return pieces;
    }

    private JigsawBlockInfo entryJigsaw(FloorSlots.Entry entry) {
        Identifier hall = catalog.hallName();
        ResourceKey<StructureTemplatePool> pool = catalog.hallsKey();
        return new JigsawBlockInfo(
            entry.pos(),
            Blocks.JIGSAW.defaultBlockState()
                .setValue(JigsawBlock.ORIENTATION, FrontAndTop.fromFrontAndTop(entry.facing(), Direction.UP)),
            JigsawBlockEntity.JointType.ROLLABLE,
            hall,
            pool,
            hall,
            0,
            0
        );
    }

    private FloorPiece fit(Open open) {
        Direction front = JigsawBlock.getFrontFacing(open.source().state());
        BlockPos joint = open.source().pos().relative(front);
        List<Rotation> rotations = new ArrayList<>(List.of(Rotation.values()));
        for (Identifier id : ordered(catalog.candidates(open.source().pool()))) {
            Collections.shuffle(rotations, new Random(random.nextLong()));
            for (Rotation rotation : rotations) {
                FloorCatalog.Variant variant = catalog.variant(id, rotation);
                for (JigsawBlockInfo jigsaw : variant.jigsaws()) {
                    if (!JigsawBlock.canAttach(open.source(), jigsaw)) {
                        continue;
                    }
                    BlockPos origin = joint.subtract(jigsaw.pos());
                    BoundingBox box = variant.box(origin);
                    if (fits(id, box)) {
                        return piece(variant, origin, box, open, joint);
                    }
                }
            }
        }
        return null;
    }

    private FloorPiece piece(
        FloorCatalog.Variant variant,
        BlockPos origin,
        BoundingBox box,
        Open open,
        BlockPos joint
    ) {
        List<JigsawBlockInfo> world = variant.jigsaws().stream()
            .map(jigsaw -> jigsaw.withInfo(jigsaw.pos().offset(origin), jigsaw.state()))
            .toList();
        return new FloorPiece(
            variant.id(),
            variant.rotation(),
            origin,
            box,
            FloorPiece.kindOf(variant.id()),
            open.parent(),
            joint,
            open.source().pos(),
            world
        );
    }

    private boolean fits(Identifier id, BoundingBox box) {
        int maxY = top && id.getPath().endsWith(TOP_ONLY) ? FloorSlots.TOP_MAX_Y : FloorSlots.HEIGHT - 1;
        return box.minX() >= 0
            && box.minZ() >= 0
            && box.minY() >= 0
            && box.maxX() < FloorSlots.SIZE
            && box.maxZ() < FloorSlots.SIZE
            && box.maxY() <= maxY
            && !grid.intersects(box);
    }

    private List<Identifier> ordered(List<Identifier> candidates) {
        List<Identifier> fresh = new ArrayList<>();
        List<Identifier> seen = new ArrayList<>();
        for (Identifier id : candidates) {
            (covered.contains(id) ? seen : fresh).add(id);
        }
        Collections.shuffle(fresh, new Random(random.nextLong()));
        Collections.shuffle(seen, new Random(random.nextLong()));
        fresh.sort(byScore());
        seen.sort(byScore());
        fresh.addAll(seen);
        return fresh;
    }

    private Comparator<Identifier> byScore() {
        return Comparator.comparingInt(this::score).reversed();
    }

    private int score(Identifier id) {
        return scores.computeIfAbsent(id, key -> archetype.score(catalog.variant(key, Rotation.NONE)));
    }
}
