package info.mudbourn.mmsdungeons.dungeon;

import com.mojang.serialization.MapCodec;
import info.mudbourn.mmsdungeons.MmsDungeons;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.PriorityQueue;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.levelgen.VerticalAnchor;
import net.minecraft.world.level.levelgen.heightproviders.ConstantHeight;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;
import net.minecraft.world.level.levelgen.structure.pools.DimensionPadding;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.structures.JigsawStructure;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;

// The Periculum labyrinths of a site: a hub-only labyrinth in each of its two layers, built by one start that also owns the stairwell joining them.
public final class PericulumLabyrinth extends Structure {

    public static final Identifier ID = MmsDungeons.id("ddd_labyrinth_periculum");
    public static final MapCodec<PericulumLabyrinth> CODEC = simpleCodec(PericulumLabyrinth::new);
    private static final StructureType<PericulumLabyrinth> TYPE = () -> CODEC;

    private static final int UPPER_START = -55;
    private static final int LOWER_START = -106;
    private static final int JIGSAW_DEPTH = 8;
    private static final int REACH = 64;
    private static final int VERTICAL_REACH = 48;
    private static final DimensionPadding PADDING = new DimensionPadding(10, 10);

    // Floor-level doorways of an upper hub within this many blocks of its lowest, and of a lower hub of its highest, are tried as stairwell ends.
    private static final int DOORWAY_SPREAD = 3;
    private static final int MAX_PAIRS = 12;
    private static final int MAX_NODES = 40000;
    // Blocks a stairwell cell stays inside its site's footprint, past the fade at the footprint's edge.
    private static final int EDGE_MARGIN = 23;
    // Cells straight out of each doorway before the stairwell may turn.
    private static final int LEAD = 3;
    private static final int HEIGHT = 4;
    // Blocks from a stairwell cell's center to the outside of its wall.
    private static final int WALL = 2;
    // Two stretches of the stairwell closer than this across, or this up or down, would cut into each other.
    private static final int APART_ACROSS = 2 * WALL;
    private static final int APART_UP = HEIGHT + 1;
    // Steps of slack before an earlier cell counts as another stretch rather than the one just walked.
    private static final int BEND_SLACK = 2;

    public PericulumLabyrinth(Structure.StructureSettings settings) {
        super(settings);
    }

    public static void register() {
        Registry.register(BuiltInRegistries.STRUCTURE_TYPE, MmsDungeons.id("periculum_labyrinth"), TYPE);
    }

    @Override
    public StructureType<?> type() {
        return TYPE;
    }

    @Override
    public Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        LabyrinthSites.Site site = LabyrinthSites.siteAt(context.seed(), context.chunkPos().getMinBlockX(), context.chunkPos().getMinBlockZ());
        if (site == null) {
            return Optional.empty();
        }
        Part upper = part(context, site, DddRuin.Level.PERICULUM_UPPER, UPPER_START);
        Part lower = part(context, site, DddRuin.Level.PERICULUM_LOWER, LOWER_START);
        if (upper == null && lower == null) {
            return Optional.empty();
        }
        BlockPos position = (upper != null ? upper : lower).stub().position();
        return Optional.of(new GenerationStub(position, builder -> assemble(builder, context, site, upper, lower)));
    }

    // One layer's hub start, or null when the layer is absent from the site or has no start.
    private Part part(GenerationContext context, LabyrinthSites.Site site, DddRuin.Level level, int startY) {
        if (!LabyrinthSites.present(site, level)) {
            return null;
        }
        DddRuin.Theme theme = LabyrinthPalette.theme(context.biomeResolver(), site, level);
        ResourceKey<StructureTemplatePool> key = ResourceKey.create(
            Registries.TEMPLATE_POOL,
            Identifier.fromNamespaceAndPath("ddd", "dungeon/minor_" + theme.name().toLowerCase(Locale.ROOT) + "/mains")
        );
        Holder<StructureTemplatePool> pool = context.registryAccess().lookupOrThrow(Registries.TEMPLATE_POOL).getOrThrow(key);
        JigsawStructure jigsaw = new JigsawStructure(
            new Structure.StructureSettings(biomes(), spawnOverrides(), step(), terrainAdaptation()),
            pool,
            Optional.empty(),
            JIGSAW_DEPTH,
            ConstantHeight.of(VerticalAnchor.absolute(startY)),
            false,
            Optional.empty(),
            new JigsawStructure.MaxDistance(REACH, VERTICAL_REACH),
            List.of(),
            PADDING,
            LiquidSettings.IGNORE_WATERLOGGING
        );
        return jigsaw.findGenerationPoint(context).map(stub -> new Part(level, stub)).orElse(null);
    }

    // Prunes each layer on its own, then adds the stairwell only when both layers survived and a path joins them.
    private static void assemble(StructurePiecesBuilder builder, GenerationContext context, LabyrinthSites.Site site, Part upper, Part lower) {
        DddPruning.Pruned top = prune(context, upper);
        DddPruning.Pruned bottom = prune(context, lower);
        if (top != null) {
            top.pieces().forEach(builder::addPiece);
        }
        if (bottom != null) {
            bottom.pieces().forEach(builder::addPiece);
        }
        if (top == null || bottom == null) {
            return;
        }
        List<BoundingBox> boxes = new ArrayList<>();
        top.pieces().forEach(piece -> boxes.add(piece.getBoundingBox()));
        bottom.pieces().forEach(piece -> boxes.add(piece.getBoundingBox()));
        List<BlockPos> path = stairwell(top.doorways(), bottom.doorways(), boxes, site);
        if (path == null) {
            return;
        }
        BlockPos core = new BlockPos(site.centerX(), 0, site.centerZ());
        BoundingBox territory = new BoundingBox(
            site.minX(),
            DddRuin.Level.PERICULUM_LOWER.minY(),
            site.minZ(),
            site.maxX(),
            DddRuin.Level.PERICULUM_UPPER.maxY(),
            site.maxZ()
        );
        builder.addPiece(new LabyrinthStairs(
            path,
            territory,
            boxes,
            LabyrinthPalette.choiceAt(context.seed(), context.chunkGenerator(), context.randomState(), core, DddRuin.Level.PERICULUM_UPPER),
            LabyrinthPalette.choiceAt(context.seed(), context.chunkGenerator(), context.randomState(), core, DddRuin.Level.PERICULUM_LOWER),
            DddRuin.Level.PERICULUM_UPPER.solidMinY()
        ));
    }

    private static DddPruning.Pruned prune(GenerationContext context, Part part) {
        if (part == null) {
            return null;
        }
        List<StructurePiece> pieces = part.stub().getPiecesBuilder().build().pieces();
        return DddPruning.prune(
            pieces,
            part.level(),
            context.chunkGenerator(),
            context.randomState(),
            context.structureTemplateManager(),
            context.heightAccessor()
        );
    }

    // The cells of a stairwell from a doorway on the upper labyrinth's lowest floor to one on the lower's highest, or null when no pair of doorways can be joined.
    private static List<BlockPos> stairwell(
        List<DddPruning.Doorway> upper,
        List<DddPruning.Doorway> lower,
        List<BoundingBox> boxes,
        LabyrinthSites.Site site
    ) {
        if (upper.isEmpty() || lower.isEmpty()) {
            return null;
        }
        int lowestUpper = upper.stream().mapToInt(doorway -> doorway.pos().getY()).min().orElseThrow();
        int highestLower = lower.stream().mapToInt(doorway -> doorway.pos().getY()).max().orElseThrow();
        List<DddPruning.Doorway> tops = upper.stream()
            .filter(doorway -> doorway.pos().getY() <= lowestUpper + DOORWAY_SPREAD && leadClear(doorway, boxes, site))
            .toList();
        List<DddPruning.Doorway> bottoms = lower.stream()
            .filter(doorway -> doorway.pos().getY() >= highestLower - DOORWAY_SPREAD && leadClear(doorway, boxes, site))
            .toList();
        List<DddPruning.Doorway[]> pairs = new ArrayList<>();
        for (DddPruning.Doorway top : tops) {
            for (DddPruning.Doorway bottom : bottoms) {
                int drop = top.pos().getY() - bottom.pos().getY();
                if (drop >= 0 && distance(top, bottom) >= drop) {
                    pairs.add(new DddPruning.Doorway[] {top, bottom});
                }
            }
        }
        pairs.sort(Comparator.comparingInt(pair -> distance(pair[0], pair[1])));
        BoxIndex blocked = new BoxIndex(boxes.stream()
            .map(box -> new BoundingBox(box.minX() - WALL, box.minY() - HEIGHT, box.minZ() - WALL, box.maxX() + WALL, box.maxY() + 1, box.maxZ() + WALL))
            .toList());
        for (int i = 0; i < Math.min(MAX_PAIRS, pairs.size()); i++) {
            List<BlockPos> path = search(pairs.get(i)[0], pairs.get(i)[1], blocked, site);
            if (path != null) {
                return path;
            }
        }
        return null;
    }

    private static int distance(DddPruning.Doorway a, DddPruning.Doorway b) {
        return Math.abs(a.pos().getX() - b.pos().getX()) + Math.abs(a.pos().getZ() - b.pos().getZ());
    }

    // Whether the straight run out of a doorway stays inside the footprint and band and touches no piece but the doorway's own.
    private static boolean leadClear(DddPruning.Doorway doorway, List<BoundingBox> boxes, LabyrinthSites.Site site) {
        for (int step = 1; step <= LEAD; step++) {
            BlockPos cell = doorway.pos().relative(doorway.facing(), step);
            BoundingBox envelope = new BoundingBox(
                cell.getX() - WALL, cell.getY() - 1, cell.getZ() - WALL,
                cell.getX() + WALL, cell.getY() + HEIGHT, cell.getZ() + WALL
            );
            if (!inside(cell.getX(), cell.getY(), cell.getZ(), site)) {
                return false;
            }
            for (BoundingBox box : boxes) {
                if (!box.equals(doorway.owner()) && envelope.intersects(box)) {
                    return false;
                }
            }
        }
        return true;
    }

    // Searches the cells between two doorways: flat or one block down per step, turning only on flat ground and going straight on after a step down.
    private static List<BlockPos> search(DddPruning.Doorway top, DddPruning.Doorway bottom, BoxIndex blocked, LabyrinthSites.Site site) {
        BlockPos start = top.pos().relative(top.facing(), LEAD);
        Direction finish = bottom.facing().getOpposite();
        BlockPos goal = bottom.pos().relative(bottom.facing(), LEAD);
        Map<Node, Node> parents = new HashMap<>();
        Map<Node, Integer> costs = new HashMap<>();
        PriorityQueue<Entry> open = new PriorityQueue<>(Comparator.comparingInt(Entry::estimate));
        Node first = new Node(start.getX(), start.getY(), start.getZ(), top.facing(), false);
        costs.put(first, 0);
        open.add(new Entry(first, 0, heuristic(first, goal)));
        int expanded = 0;
        while (!open.isEmpty() && expanded++ < MAX_NODES) {
            Entry entry = open.poll();
            Node node = entry.node();
            if (entry.cost() > costs.getOrDefault(node, Integer.MAX_VALUE)) {
                continue;
            }
            if (node.x() == goal.getX() && node.y() == goal.getY() && node.z() == goal.getZ() && node.dir() == finish) {
                return trace(parents, node, top, bottom);
            }
            for (Direction dir : Direction.Plane.HORIZONTAL) {
                if (node.stepped() ? dir != node.dir() : dir == node.dir().getOpposite()) {
                    continue;
                }
                for (int dy = 0; dy >= (node.y() > goal.getY() ? -1 : 0); dy--) {
                    Node next = new Node(node.x() + dir.getStepX(), node.y() + dy, node.z() + dir.getStepZ(), dir, dy < 0);
                    int cost = entry.cost() + 1;
                    if (cost < costs.getOrDefault(next, Integer.MAX_VALUE) && open(next, blocked, site) && clearOfItself(next, node, parents)) {
                        costs.put(next, cost);
                        parents.put(next, node);
                        open.add(new Entry(next, cost, cost + heuristic(next, goal)));
                    }
                }
            }
        }
        return null;
    }

    // Whether a new cell keeps clear of every earlier stretch of its own path, so a switchback never cuts into the flight above or beside it.
    private static boolean clearOfItself(Node next, Node parent, Map<Node, Node> parents) {
        int back = 1;
        for (Node earlier = parent; earlier != null; earlier = parents.get(earlier), back++) {
            int dx = Math.abs(next.x() - earlier.x());
            int dz = Math.abs(next.z() - earlier.z());
            boolean overlaps = dx < APART_ACROSS && dz < APART_ACROSS && Math.abs(next.y() - earlier.y()) < APART_UP;
            if (overlaps && back > dx + dz + BEND_SLACK) {
                return false;
            }
        }
        return true;
    }

    private static boolean open(Node node, BoxIndex blocked, LabyrinthSites.Site site) {
        return inside(node.x(), node.y(), node.z(), site) && !blocked.contains(node.x(), node.y(), node.z());
    }

    // Whether a cell is clear of the footprint's edge and inside the Periculum band.
    private static boolean inside(int x, int y, int z, LabyrinthSites.Site site) {
        return x >= site.minX() + EDGE_MARGIN && x <= site.maxX() - EDGE_MARGIN
            && z >= site.minZ() + EDGE_MARGIN && z <= site.maxZ() - EDGE_MARGIN
            && y - 1 >= DddRuin.Level.PERICULUM_LOWER.minY()
            && y + HEIGHT <= DddRuin.Level.PERICULUM_UPPER.maxY();
    }

    private static int heuristic(Node node, BlockPos goal) {
        int across = Math.abs(node.x() - goal.getX()) + Math.abs(node.z() - goal.getZ());
        return Math.max(across, node.y() - goal.getY());
    }

    // Each doorway's own cell, its straight run, the searched cells, then the lower doorway's run and cell in order.
    private static List<BlockPos> trace(Map<Node, Node> parents, Node end, DddPruning.Doorway top, DddPruning.Doorway bottom) {
        List<BlockPos> middle = new ArrayList<>();
        for (Node node = end; node != null; node = parents.get(node)) {
            middle.add(new BlockPos(node.x(), node.y(), node.z()));
        }
        List<BlockPos> path = new ArrayList<>();
        for (int step = 0; step < LEAD; step++) {
            path.add(top.pos().relative(top.facing(), step));
        }
        for (int i = middle.size() - 1; i >= 0; i--) {
            path.add(middle.get(i));
        }
        for (int step = LEAD - 1; step >= 0; step--) {
            path.add(bottom.pos().relative(bottom.facing(), step));
        }
        return path;
    }

    private record Part(DddRuin.Level level, GenerationStub stub) {
    }

    private record Node(int x, int y, int z, Direction dir, boolean stepped) {
    }

    private record Entry(Node node, int cost, int estimate) {
    }
}
