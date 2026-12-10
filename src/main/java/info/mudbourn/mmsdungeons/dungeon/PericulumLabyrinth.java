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
import net.minecraft.world.level.ChunkPos;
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

// The Deep and Periculum labyrinths of a site: a hub-only labyrinth in each of its three layers, built by one start that also owns the stairwells joining them and the Sanctuary above.
public final class PericulumLabyrinth extends Structure {

    public static final Identifier ID = MmsDungeons.id("ddd_labyrinth_periculum");
    public static final MapCodec<PericulumLabyrinth> CODEC = simpleCodec(PericulumLabyrinth::new);
    private static final StructureType<PericulumLabyrinth> TYPE = () -> CODEC;

    private static final int UPPER_START = -55;
    private static final int LOWER_START = -106;
    private static final int JIGSAW_DEPTH = 8;
    private static final int REACH = 64;
    private static final int VERTICAL_REACH = 51;
    private static final int DEEP_START = 20;
    private static final int DEEP_VERTICAL_REACH = 57;
    private static final int SANCTUARY_START = 95;
    private static final int SANCTUARY_VERTICAL_REACH = 47;
    // The landing cell's roof sits just under the permanent rows of the Sanctuary.
    private static final int LANDING_Y = DungeonDimension.SANCTUARY_BOTTOM - 1 - 4;
    private static final DimensionPadding PADDING = new DimensionPadding(10, 10);

    // Floor-level doorways of an upper hub within this many blocks of its lowest are tried as stairwell ends.
    private static final int DOORWAY_SPREAD = 3;
    // Doorways of a lower hub within this many blocks of its highest are tried as a stairwell's lower end.
    private static final int LANDING_SPREAD = 16;
    private static final int MAX_PAIRS = 12;
    private static final int MAX_NODES = 40000;
    // Blocks a stairwell cell stays inside its site's footprint, past the fade at the footprint's edge.
    private static final int EDGE_MARGIN = 23;
    // Deep starts tried before the Sanctuary stairwell gives up on reaching one.
    private static final int DEEP_TRIES = 8;
    private static final Band DEEP_BAND = new Band(DddRuin.Level.DEEP.minY(), DungeonDimension.SANCTUARY_BOTTOM - 1);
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
        Part upperStart = part(context, site, DddRuin.Level.PERICULUM_UPPER, UPPER_START, VERTICAL_REACH);
        Part lowerStart = part(context, site, DddRuin.Level.PERICULUM_LOWER, LOWER_START, VERTICAL_REACH);
        Part upper = lowerStart == null ? null : upperStart;
        Part lower = upperStart == null ? null : lowerStart;
        Part deep = part(
            at(context, LabyrinthSites.startChunk(context.seed(), site, DddRuin.Level.DEEP)),
            site,
            DddRuin.Level.DEEP,
            DEEP_START,
            DEEP_VERTICAL_REACH
        );
        if (upper == null && lower == null && deep == null) {
            return Optional.empty();
        }
        BlockPos position = (upper != null ? upper : lower != null ? lower : deep).stub().position();
        return Optional.of(new GenerationStub(position, builder -> assemble(builder, context, site, upper, lower, deep)));
    }

    // The same generation context on another chunk.
    private static GenerationContext at(GenerationContext context, ChunkPos chunk) {
        return new GenerationContext(
            context.registryAccess(),
            context.chunkGenerator(),
            context.biomeSource(),
            context.climateSampler(),
            context.randomState(),
            context.structureTemplateManager(),
            context.seed(),
            chunk,
            context.heightAccessor(),
            context.validBiome()
        );
    }

    // One layer's hub start, or null when the layer is absent from the site or has no start.
    private Part part(GenerationContext context, LabyrinthSites.Site site, DddRuin.Level level, int startY, int verticalReach) {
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
            new JigsawStructure.MaxDistance(REACH, verticalReach),
            List.of(),
            PADDING,
            LiquidSettings.IGNORE_WATERLOGGING
        );
        return jigsaw.findGenerationPoint(context).map(stub -> new Part(level, stub)).orElse(null);
    }

    // Prunes each layer on its own, keeps the two Periculum layers only together, picks the first Deep start the Sanctuary stairwell reaches, then joins the rest around it.
    private void assemble(
        StructurePiecesBuilder builder,
        GenerationContext context,
        LabyrinthSites.Site site,
        Part upper,
        Part lower,
        Part deep
    ) {
        DddPruning.Pruned upperKept = prune(context, upper);
        DddPruning.Pruned lowerKept = prune(context, lower);
        boolean pair = upperKept != null && lowerKept != null;
        DddPruning.Pruned top = pair ? upperKept : null;
        DddPruning.Pruned bottom = pair ? lowerKept : null;
        List<BoundingBox> boxes = new ArrayList<>();
        for (DddPruning.Pruned kept : new DddPruning.Pruned[] {top, bottom}) {
            if (kept != null) {
                kept.pieces().forEach(piece -> boxes.add(piece.getBoundingBox()));
            }
        }
        DddPruning.Pruned sanctuary = LabyrinthSites.present(site, DddRuin.Level.DEEP) ? sanctuary(context, site) : null;
        List<BoundingBox> sanctuaryBoxes = sanctuary == null ? List.of() : sanctuary.pieces().stream().map(StructurePiece::getBoundingBox).toList();
        boxes.addAll(sanctuaryBoxes);
        Flight flight = sanctuary == null ? null : flight(sanctuary.doorways(), sanctuaryBoxes, site);
        List<BoundingBox> flightClear = new ArrayList<>();
        if (flight != null) {
            flight.path().subList(0, flight.path().size() - LEAD - WALL).forEach(cell -> flightClear.add(envelope(cell)));
        }
        DddPruning.Pruned middle = null;
        List<BlockPos> lowerFlight = null;
        List<ChunkPos> starts = LabyrinthSites.startChunks(context.seed(), site, DddRuin.Level.DEEP);
        for (int i = 0; i < Math.min(DEEP_TRIES, starts.size()) && (lowerFlight == null && (flight != null || middle == null)); i++) {
            Part candidate = i == 0 ? deep : part(at(context, starts.get(i)), site, DddRuin.Level.DEEP, DEEP_START, DEEP_VERTICAL_REACH);
            DddPruning.Pruned kept = prune(context, candidate);
            if (kept == null || kept.pieces().isEmpty()) {
                continue;
            }
            if (middle == null) {
                middle = kept;
            }
            if (flight != null) {
                List<BlockPos> path = stairwell(List.of(flight.landing()), kept.doorways(), clear(boxes, flightClear, kept), site, DEEP_BAND);
                if (path != null) {
                    middle = kept;
                    lowerFlight = path;
                }
            }
        }
        for (DddPruning.Pruned kept : new DddPruning.Pruned[] {middle, top, bottom}) {
            if (kept != null) {
                kept.pieces().forEach(builder::addPiece);
            }
        }
        if (middle != null) {
            middle.pieces().forEach(piece -> boxes.add(piece.getBoundingBox()));
        }
        if (lowerFlight != null) {
            List<BoundingBox> clear = clear(boxes, flightClear, null);
            stairs(builder, context, site, flight, lowerFlight, sanctuaryBoxes, clear);
            flight.path().forEach(cell -> boxes.add(envelope(cell)));
            lowerFlight.forEach(cell -> boxes.add(envelope(cell)));
        }
        join(builder, context, site, boxes, top, DddRuin.Level.PERICULUM_UPPER, bottom, DddRuin.Level.PERICULUM_LOWER);
        join(builder, context, site, boxes, middle, DddRuin.Level.DEEP, top, DddRuin.Level.PERICULUM_UPPER);
    }

    private static List<BoundingBox> clear(List<BoundingBox> boxes, List<BoundingBox> flightClear, DddPruning.Pruned deep) {
        List<BoundingBox> clear = new ArrayList<>(boxes);
        clear.addAll(flightClear);
        if (deep != null) {
            deep.pieces().forEach(piece -> clear.add(piece.getBoundingBox()));
        }
        return clear;
    }

    // The pruned Sanctuary labyrinth the site's own Sanctuary start builds, rebuilt from the world seed alone, or null when it has none.
    private DddPruning.Pruned sanctuary(GenerationContext context, LabyrinthSites.Site site) {
        if (!LabyrinthSites.present(site, DddRuin.Level.SANCTUARY)) {
            return null;
        }
        GenerationContext centre = at(context, LabyrinthSites.startChunk(context.seed(), site, DddRuin.Level.SANCTUARY));
        Part part = part(centre, site, DddRuin.Level.SANCTUARY, SANCTUARY_START, SANCTUARY_VERTICAL_REACH);
        if (part == null || !centre.isValidBiome(part.stub())) {
            return null;
        }
        BlockPos position = part.stub().position();
        LabyrinthSites.Site at = LabyrinthSites.siteAt(context.seed(), position.getX(), position.getZ());
        if (at == null || !LabyrinthSites.present(at, DddRuin.Level.SANCTUARY)) {
            return null;
        }
        DddPruning.Pruned kept = prune(centre, part);
        return kept == null || kept.pieces().isEmpty() ? null : kept;
    }

    // Builds the Sanctuary stairwell in two flights split at a landing: the upper one comes from the Sanctuary alone, so every generation builds the same blocks in the permanent rows, and the lower one is searched each generation.
    private static void stairs(
        StructurePiecesBuilder builder,
        GenerationContext context,
        LabyrinthSites.Site site,
        Flight flight,
        List<BlockPos> path,
        List<BoundingBox> sanctuaryBoxes,
        List<BoundingBox> clear
    ) {
        Band band = DEEP_BAND;
        BlockPos core = new BlockPos(site.centerX(), 0, site.centerZ());
        int sanctuaryPalette = LabyrinthPalette.choiceAt(context.seed(), context.chunkGenerator(), context.randomState(), core, DddRuin.Level.SANCTUARY);
        int deepPalette = LabyrinthPalette.choiceAt(context.seed(), context.chunkGenerator(), context.randomState(), core, DddRuin.Level.DEEP);
        builder.addPiece(new LabyrinthStairs(
            flight.path(),
            path,
            new BoundingBox(site.minX(), LANDING_Y - 1, site.minZ(), site.maxX(), DddRuin.Level.SANCTUARY.maxY(), site.maxZ()),
            sanctuaryBoxes,
            DddRuin.Level.SANCTUARY,
            sanctuaryPalette,
            DddRuin.Level.DEEP,
            deepPalette,
            DungeonDimension.SANCTUARY_BOTTOM
        ));
        builder.addPiece(new LabyrinthStairs(
            path,
            flight.path(),
            new BoundingBox(site.minX(), band.minY(), site.minZ(), site.maxX(), band.maxY(), site.maxZ()),
            clear,
            DddRuin.Level.DEEP,
            deepPalette,
            DddRuin.Level.DEEP,
            deepPalette,
            DddRuin.Level.DEEP.solidMinY()
        ));
    }

    // A flight down from a doorway on the Sanctuary's lowest floor to the landing, found from the Sanctuary's pieces alone, or null.
    private static Flight flight(List<DddPruning.Doorway> doorways, List<BoundingBox> sanctuaryBoxes, LabyrinthSites.Site site) {
        if (doorways.isEmpty()) {
            return null;
        }
        Band band = new Band(LANDING_Y - 1, DddRuin.Level.SANCTUARY.maxY());
        int lowest = doorways.stream().mapToInt(doorway -> doorway.pos().getY()).min().orElseThrow();
        BoxIndex blocked = blocked(sanctuaryBoxes);
        List<DddPruning.Doorway> candidates = doorways.stream()
            .filter(doorway -> doorway.pos().getY() <= lowest + DOORWAY_SPREAD)
            .filter(doorway -> doorway.pos().getY() >= LANDING_Y && leadClear(doorway, sanctuaryBoxes, site, band))
            .sorted(Comparator
                .comparingInt((DddPruning.Doorway doorway) -> doorway.pos().getY())
                .thenComparingInt(doorway -> doorway.pos().getX())
                .thenComparingInt(doorway -> doorway.pos().getZ())
                .thenComparingInt(doorway -> doorway.facing().ordinal()))
            .toList();
        for (int i = 0; i < Math.min(MAX_PAIRS, candidates.size()); i++) {
            Flight flight = descend(candidates.get(i), blocked, site, band);
            if (flight != null) {
                return flight;
            }
        }
        return null;
    }

    // Searches from a doorway down to the first flat cell at the landing's height, with the same steps and turns as a stairwell.
    private static Flight descend(DddPruning.Doorway top, BoxIndex blocked, LabyrinthSites.Site site, Band band) {
        BlockPos start = top.pos().relative(top.facing(), LEAD);
        Map<Node, Node> parents = new HashMap<>();
        Map<Node, Integer> costs = new HashMap<>();
        PriorityQueue<Entry> open = new PriorityQueue<>(Comparator.comparingInt(Entry::estimate));
        Node first = new Node(start.getX(), start.getY(), start.getZ(), top.facing(), false);
        costs.put(first, 0);
        open.add(new Entry(first, 0, first.y() - LANDING_Y));
        int expanded = 0;
        while (!open.isEmpty() && expanded++ < MAX_NODES) {
            Entry entry = open.poll();
            Node node = entry.node();
            if (entry.cost() > costs.getOrDefault(node, Integer.MAX_VALUE)) {
                continue;
            }
            if (node.y() == LANDING_Y && !node.stepped()) {
                List<BlockPos> path = new ArrayList<>();
                for (int step = 0; step < LEAD; step++) {
                    path.add(top.pos().relative(top.facing(), step));
                }
                List<BlockPos> searched = new ArrayList<>();
                for (Node at = node; at != null; at = parents.get(at)) {
                    searched.add(new BlockPos(at.x(), at.y(), at.z()));
                }
                path.addAll(searched.reversed());
                BlockPos end = path.getLast();
                return new Flight(path, new DddPruning.Doorway(end, node.dir(), new BoundingBox(end)));
            }
            for (Direction dir : Direction.Plane.HORIZONTAL) {
                if (node.stepped() ? dir != node.dir() : dir == node.dir().getOpposite()) {
                    continue;
                }
                for (int dy = 0; dy >= (node.y() > LANDING_Y ? -1 : 0); dy--) {
                    Node next = new Node(node.x() + dir.getStepX(), node.y() + dy, node.z() + dir.getStepZ(), dir, dy < 0);
                    int cost = entry.cost() + 1;
                    if (cost < costs.getOrDefault(next, Integer.MAX_VALUE) && open(next, blocked, site, band) && clearOfItself(next, node, parents)) {
                        costs.put(next, cost);
                        parents.put(next, node);
                        open.add(new Entry(next, cost, cost + next.y() - LANDING_Y));
                    }
                }
            }
        }
        return null;
    }

    // Adds a stairwell from the lowest floor of the upper labyrinth to the highest of the lower, and keeps later searches clear of it.
    private static void join(
        StructurePiecesBuilder builder,
        GenerationContext context,
        LabyrinthSites.Site site,
        List<BoundingBox> boxes,
        DddPruning.Pruned top,
        DddRuin.Level topLevel,
        DddPruning.Pruned bottom,
        DddRuin.Level bottomLevel
    ) {
        if (top == null || bottom == null) {
            return;
        }
        Band band = new Band(bottomLevel.minY(), topLevel.maxY());
        List<BlockPos> path = stairwell(top.doorways(), bottom.doorways(), boxes, site, band);
        if (path == null) {
            return;
        }
        BlockPos core = new BlockPos(site.centerX(), 0, site.centerZ());
        BoundingBox territory = new BoundingBox(site.minX(), band.minY(), site.minZ(), site.maxX(), band.maxY(), site.maxZ());
        builder.addPiece(new LabyrinthStairs(
            path,
            List.of(),
            territory,
            boxes,
            topLevel,
            LabyrinthPalette.choiceAt(context.seed(), context.chunkGenerator(), context.randomState(), core, topLevel),
            bottomLevel,
            LabyrinthPalette.choiceAt(context.seed(), context.chunkGenerator(), context.randomState(), core, bottomLevel),
            topLevel.solidMinY()
        ));
        path.forEach(cell -> boxes.add(envelope(cell)));
    }

    // The space a stairwell cell takes, walls and floor included.
    private static BoundingBox envelope(BlockPos cell) {
        return new BoundingBox(
            cell.getX() - WALL, cell.getY() - 1, cell.getZ() - WALL,
            cell.getX() + WALL, cell.getY() + HEIGHT, cell.getZ() + WALL
        );
    }

    // The boxes grown by the stairwell's walls, up by one and down by its height.
    private static BoxIndex blocked(List<BoundingBox> boxes) {
        return new BoxIndex(boxes.stream()
            .map(box -> new BoundingBox(box.minX() - WALL, box.minY() - HEIGHT, box.minZ() - WALL, box.maxX() + WALL, box.maxY() + 1, box.maxZ() + WALL))
            .toList());
    }

    private static DddPruning.Pruned prune(GenerationContext context, Part part) {
        if (part == null) {
            return null;
        }
        List<StructurePiece> pieces = part.stub().getPiecesBuilder().build().pieces();
        return DddPruning.prune(
            pieces,
            part.level(),
            context.seed(),
            context.chunkGenerator(),
            context.randomState(),
            context.structureTemplateManager(),
            context.heightAccessor()
        );
    }

    // The cells of a stairwell from a doorway on the upper labyrinth's lowest floor to one on the lower's top floors, or null when no pair of doorways can be joined.
    private static List<BlockPos> stairwell(
        List<DddPruning.Doorway> upper,
        List<DddPruning.Doorway> lower,
        List<BoundingBox> boxes,
        LabyrinthSites.Site site,
        Band band
    ) {
        if (upper.isEmpty() || lower.isEmpty()) {
            return null;
        }
        int lowestUpper = upper.stream().mapToInt(doorway -> doorway.pos().getY()).min().orElseThrow();
        int highestLower = lower.stream().mapToInt(doorway -> doorway.pos().getY()).max().orElseThrow();
        List<DddPruning.Doorway> tops = upper.stream()
            .filter(doorway -> doorway.pos().getY() <= lowestUpper + DOORWAY_SPREAD && leadClear(doorway, boxes, site, band))
            .toList();
        List<DddPruning.Doorway> bottoms = lower.stream()
            .filter(doorway -> doorway.pos().getY() >= highestLower - LANDING_SPREAD && leadClear(doorway, boxes, site, band))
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
        BoxIndex blocked = blocked(boxes);
        for (int i = 0; i < Math.min(MAX_PAIRS, pairs.size()); i++) {
            List<BlockPos> path = search(pairs.get(i)[0], pairs.get(i)[1], blocked, site, band);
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
    private static boolean leadClear(DddPruning.Doorway doorway, List<BoundingBox> boxes, LabyrinthSites.Site site, Band band) {
        for (int step = 1; step <= LEAD; step++) {
            BlockPos cell = doorway.pos().relative(doorway.facing(), step);
            BoundingBox envelope = new BoundingBox(
                cell.getX() - WALL, cell.getY() - 1, cell.getZ() - WALL,
                cell.getX() + WALL, cell.getY() + HEIGHT, cell.getZ() + WALL
            );
            if (!inside(cell.getX(), cell.getY(), cell.getZ(), site, band)) {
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
    private static List<BlockPos> search(DddPruning.Doorway top, DddPruning.Doorway bottom, BoxIndex blocked, LabyrinthSites.Site site, Band band) {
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
                    if (cost < costs.getOrDefault(next, Integer.MAX_VALUE) && open(next, blocked, site, band) && clearOfItself(next, node, parents)) {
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

    private static boolean open(Node node, BoxIndex blocked, LabyrinthSites.Site site, Band band) {
        return inside(node.x(), node.y(), node.z(), site, band) && !blocked.contains(node.x(), node.y(), node.z());
    }

    // Whether a cell is clear of the footprint's edge and inside the band.
    private static boolean inside(int x, int y, int z, LabyrinthSites.Site site, Band band) {
        return x >= site.minX() + EDGE_MARGIN && x <= site.maxX() - EDGE_MARGIN
            && z >= site.minZ() + EDGE_MARGIN && z <= site.maxZ() - EDGE_MARGIN
            && y - 1 >= band.minY()
            && y + HEIGHT <= band.maxY();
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

    private record Flight(List<BlockPos> path, DddPruning.Doorway landing) {
    }

    private record Band(int minY, int maxY) {
    }

    private record Part(DddRuin.Level level, GenerationStub stub) {
    }

    private record Node(int x, int y, int z, Direction dir, boolean stepped) {
    }

    private record Entry(Node node, int cost, int estimate) {
    }
}
