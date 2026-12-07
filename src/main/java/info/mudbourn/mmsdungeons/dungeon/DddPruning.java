package info.mudbourn.mmsdungeons.dungeon;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2BooleanOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.JigsawBlock;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pools.JigsawJunction;
import net.minecraft.world.level.levelgen.structure.pools.SinglePoolElement;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.jspecify.annotations.Nullable;

// Cuts dead ends out of labyrinths and opens a few side tunnels as entrances.
public final class DddPruning {

    private enum Kind {
        START,
        HALL,
        ROOM,
        ATTACHMENT,
        REMOVED
    }

    private static final String[] ATTACHMENT_FOLDERS = {"decoration", "feature", "spawner", "cleaner", "loot"};
    private static final String[] ROADBLOCKS = {"dungeon_obstructed_hall", "fallen_hall", "floded_hall", "death_stairs"};

    private static final int SHELL_REACH = 12;

    private static final int TUNNEL_LENGTH = 160;
    // How far a junction's ground height may sit outside the box of the piece it joins.
    private static final int JUNCTION_SLACK = 2;
    // Floor to ceiling blocks above a tunnel's floor cell, the roof being one more.
    private static final int TUNNEL_HEIGHT = 4;
    private static final int[] FLAT_RUNS = {0, 2, 4, 8, 12, 16, 24, 32};
    private static final int[] FLIGHT_DROPS = {1, 2, 3, 4, 6, 8};
    private static final List<boolean[]> ONE_FLIGHT = oneFlight();
    private static final List<boolean[]> TWO_FLIGHTS = twoFlights();
    // Blocks a person can stand in or walk through at a doorway.
    private static final Block[] PASSABLE = {Blocks.AIR, Blocks.CAVE_AIR, Blocks.SNOW, Blocks.CARPET.red()};
    private static final int TUNNEL_SPACING = 24;
    // Doorways farthest from the core that are tried as tunnel starts.
    private static final int MAX_DOORWAYS = 48;
    // Fluid samples one labyrinth's tunnel search may take; past it every further passage counts as flooded.
    private static final int FLUID_BUDGET = 40_000;
    private static final int MIN_LANDING = 32;
    private static final int LANDING_CAP = 96;
    private static final int LANDING_RADIUS = 32;
    private static final int MAX_FALL = 3;

    private DddPruning() {
    }

    // A doorway block of a labyrinth, the way it faces out, the box of the piece it belongs to and whether its template is open there.
    public record Doorway(BlockPos pos, Direction facing, BoundingBox owner, boolean open) {

        public Doorway(BlockPos pos, Direction facing, BoundingBox owner) {
            this(pos, facing, owner, true);
        }
    }

    // The pieces that survive pruning, entrance tunnels included, and the open doorways of the reached rooms and halls.
    public record Pruned(List<StructurePiece> pieces, List<Doorway> doorways) {
    }

    public static @Nullable Pruned prune(
        List<StructurePiece> pieces,
        DddRuin.Level level,
        long seed,
        ChunkGenerator generator,
        RandomState randomState,
        StructureTemplateManager templates,
        LevelHeightAccessor heights
    ) {
        int count = pieces.size();
        if (count == 0 || !(pieces.get(0) instanceof PoolElementStructurePiece)) {
            return new Pruned(pieces, List.of());
        }
        BlockPos core = pieces.get(0).getBoundingBox().getCenter();
        LabyrinthSites.Site site = LabyrinthSites.siteAt(core.getX(), core.getZ());
        if (site == null || !allowed(pieces.get(0), level, site)) {
            return null;
        }
        Kind[] kinds = new Kind[count];
        for (int i = 0; i < count; i++) {
            kinds[i] = i == 0 ? Kind.START : allowed(pieces.get(i), level, site) ? classify(pieces.get(i), level) : Kind.REMOVED;
        }
        boolean[][] links = links(pieces);
        boolean[] alive = new boolean[count];
        for (int i = 0; i < count; i++) {
            alive[i] = kinds[i] != Kind.REMOVED;
        }

        boolean changed = true;
        while (changed) {
            changed = false;
            for (int i = 0; i < count; i++) {
                if (alive[i] && kinds[i] == Kind.HALL && structuralNeighbours(i, links, kinds, alive) <= 1) {
                    alive[i] = false;
                    changed = true;
                }
            }
        }

        boolean[] reached = reachable(links, alive);
        List<Doorway> doorways = doorways(pieces, kinds, reached, templates);
        int palette = LabyrinthPalette.choiceAt(seed, generator, randomState, core, level);
        List<DddEntranceTunnel> tunnels = findTunnels(pieces, doorways, reached, level, palette, generator, randomState, heights);
        if (tunnels.isEmpty() && !LabyrinthSites.anchored(site)) {
            return null;
        }
        List<StructurePiece> kept = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            if (reached[i]) {
                kept.add(pieces.get(i));
            }
        }
        kept.addAll(tunnels);
        return new Pruned(kept, doorways);
    }

    // Inside the layer's Y band and its own site's footprint.
    private static boolean allowed(StructurePiece piece, DddRuin.Level level, LabyrinthSites.Site site) {
        BoundingBox box = piece.getBoundingBox();
        return box.minY() >= level.minY() && box.maxY() <= level.maxY() && LabyrinthSites.insideFootprint(box, site);
    }

    // Aerial Hell portal rooms stay only in the Periculum lower layer.
    private static Kind classify(StructurePiece piece, DddRuin.Level level) {
        if (!(piece instanceof PoolElementStructurePiece pool) || !(pool.getElement() instanceof SinglePoolElement single)) {
            return Kind.ATTACHMENT;
        }
        if (level != DddRuin.Level.PERICULUM_LOWER && AerialPortalRoom.isRoom(single.getTemplateLocation())) {
            return Kind.REMOVED;
        }
        String path = single.getTemplateLocation().getPath();
        for (String roadblock : ROADBLOCKS) {
            if (path.contains(roadblock)) {
                return Kind.REMOVED;
            }
        }
        if (path.contains("/terminals")) {
            return Kind.REMOVED;
        }
        for (String folder : ATTACHMENT_FOLDERS) {
            if (path.contains(folder)) {
                return Kind.ATTACHMENT;
            }
        }
        return path.contains("/halls") ? Kind.HALL : Kind.ROOM;
    }

    private static int structuralNeighbours(int index, boolean[][] links, Kind[] kinds, boolean[] alive) {
        int total = 0;
        for (int other = 0; other < links.length; other++) {
            if (links[index][other] && alive[other] && kinds[other] != Kind.ATTACHMENT) {
                total++;
            }
        }
        return total;
    }

    private static boolean[] reachable(boolean[][] links, boolean[] alive) {
        boolean[] seen = new boolean[alive.length];
        Deque<Integer> queue = new ArrayDeque<>();
        seen[0] = true;
        queue.add(0);
        while (!queue.isEmpty()) {
            int current = queue.poll();
            for (int other = 0; other < alive.length; other++) {
                if (links[current][other] && alive[other] && !seen[other]) {
                    seen[other] = true;
                    queue.add(other);
                }
            }
        }
        return seen;
    }

    // Links a piece to another only where the doorway between them lies in both, horizontally and vertically, so a room stacked on another floor is not joined to the one beneath it.
    private static boolean[][] links(List<StructurePiece> pieces) {
        int count = pieces.size();
        boolean[][] links = new boolean[count][count];
        BoundingBox[] reach = new BoundingBox[count];
        Long2ObjectOpenHashMap<IntArrayList> columns = new Long2ObjectOpenHashMap<>();
        boolean anyJunctions = false;
        for (int i = 0; i < count; i++) {
            StructurePiece piece = pieces.get(i);
            reach[i] = piece.getBoundingBox().inflatedBy(1);
            for (int cx = reach[i].minX() >> 4; cx <= reach[i].maxX() >> 4; cx++) {
                for (int cz = reach[i].minZ() >> 4; cz <= reach[i].maxZ() >> 4; cz++) {
                    columns.computeIfAbsent(column(cx, cz), k -> new IntArrayList()).add(i);
                }
            }
            if (piece instanceof PoolElementStructurePiece pool && !pool.getJunctions().isEmpty()) {
                anyJunctions = true;
            }
        }
        for (int a = 0; a < count; a++) {
            if (anyJunctions) {
                if (!(pieces.get(a) instanceof PoolElementStructurePiece pool)) {
                    continue;
                }
                for (JigsawJunction junction : pool.getJunctions()) {
                    int x = junction.getSourceX();
                    int z = junction.getSourceZ();
                    int y = junction.getSourceGroundY();
                    IntArrayList near = columns.get(column(x >> 4, z >> 4));
                    if (near == null) {
                        continue;
                    }
                    for (int k = 0; k < near.size(); k++) {
                        int b = near.getInt(k);
                        if (b != a && !links[a][b]
                            && x >= reach[b].minX() && x <= reach[b].maxX()
                            && z >= reach[b].minZ() && z <= reach[b].maxZ()
                            && y >= reach[b].minY() - JUNCTION_SLACK && y <= reach[b].maxY() + JUNCTION_SLACK
                            && reach[a].intersects(pieces.get(b).getBoundingBox())) {
                            links[a][b] = true;
                            links[b][a] = true;
                        }
                    }
                }
            } else {
                for (int b = a + 1; b < count; b++) {
                    if (reach[a].intersects(pieces.get(b).getBoundingBox())) {
                        links[a][b] = true;
                        links[b][a] = true;
                    }
                }
            }
        }
        return links;
    }

    private static long column(int cx, int cz) {
        return ((long) cx << 32) ^ (cz & 0xFFFFFFFFL);
    }

    // The horizontal doorways of the reached rooms and halls.
    private static List<Doorway> doorways(List<StructurePiece> pieces, Kind[] kinds, boolean[] alive, StructureTemplateManager templates) {
        RandomSource random = RandomSource.create(0L);
        List<Doorway> doorways = new ArrayList<>();
        for (int i = 0; i < pieces.size(); i++) {
            if (!alive[i] || kinds[i] == Kind.ATTACHMENT || !(pieces.get(i) instanceof PoolElementStructurePiece pool)) {
                continue;
            }
            LongOpenHashSet passable = passableCells(pool, templates);
            for (StructureTemplate.JigsawBlockInfo doorway : pool.getElement()
                .getShuffledJigsawBlocks(templates, pool.getPosition(), pool.getRotation(), random)) {
                Direction facing = JigsawBlock.getFrontFacing(doorway.state());
                if (facing.getAxis().isHorizontal()) {
                    doorways.add(new Doorway(doorway.pos(), facing, pieces.get(i).getBoundingBox(), opens(doorway.pos(), facing, passable)));
                }
            }
        }
        return doorways;
    }

    // Where the piece's template holds a block a person can pass through, in world positions.
    private static LongOpenHashSet passableCells(PoolElementStructurePiece pool, StructureTemplateManager templates) {
        LongOpenHashSet cells = new LongOpenHashSet();
        if (!(pool.getElement() instanceof SinglePoolElement single)) {
            return cells;
        }
        StructureTemplate template = templates.getOrCreate(single.getTemplateLocation());
        StructurePlaceSettings settings = new StructurePlaceSettings().setRotation(pool.getRotation());
        for (Block block : PASSABLE) {
            for (StructureTemplate.StructureBlockInfo info : template.filterBlocks(pool.getPosition(), settings, block, true)) {
                cells.add(info.pos().asLong());
            }
        }
        return cells;
    }

    // Whether the two blocks above the doorway and the two above the cell inside it are passable.
    private static boolean opens(BlockPos door, Direction facing, LongOpenHashSet passable) {
        BlockPos inside = door.relative(facing.getOpposite());
        return passable.contains(door.above().asLong())
            && passable.contains(door.above(2).asLong())
            && passable.contains(inside.above().asLong())
            && passable.contains(inside.above(2).asLong());
    }

    // Tunnels, a few per layer, from doorways spread around it out to cave air.
    private static List<DddEntranceTunnel> findTunnels(
        List<StructurePiece> pieces,
        List<Doorway> doorways,
        boolean[] alive,
        DddRuin.Level level,
        int palette,
        ChunkGenerator generator,
        RandomState randomState,
        LevelHeightAccessor heights
    ) {
        List<BoundingBox> ruins = new ArrayList<>();
        for (int i = 0; i < pieces.size(); i++) {
            if (alive[i]) {
                ruins.add(pieces.get(i).getBoundingBox());
            }
        }
        BlockPos center = pieces.get(0).getBoundingBox().getCenter();
        return tunnels(doorways, ruins, level, palette, center, generator, randomState, heights);
    }

    private static List<DddEntranceTunnel> tunnels(
        List<Doorway> doorways,
        List<BoundingBox> ruins,
        DddRuin.Level level,
        int palette,
        BlockPos center,
        ChunkGenerator generator,
        RandomState randomState,
        LevelHeightAccessor heights
    ) {
        BoxIndex alive = new BoxIndex(ruins);
        BoxIndex reachBoxes = new BoxIndex(ruins.stream().map(box -> box.inflatedBy(SHELL_REACH)).toList());
        Search search = new Search(reachBoxes, new TerrainFluid(generator, randomState), generator, randomState, heights, level);
        List<Doorway> usable = new ArrayList<>();
        for (Doorway doorway : doorways) {
            BlockPos first = doorway.pos().relative(doorway.facing());
            if (doorway.open() && !alive.contains(first.getX(), first.getY() + 1, first.getZ())) {
                usable.add(doorway);
            }
        }
        usable.sort(Comparator.comparingDouble((Doorway doorway) -> doorway.pos().distSqr(center)).reversed());

        List<Candidate> candidates = new ArrayList<>();
        for (Doorway doorway : usable.subList(0, Math.min(MAX_DOORWAYS, usable.size()))) {
            List<BlockPos> shortest = shortest(doorway, ONE_FLIGHT, level, search);
            if (shortest == null) {
                shortest = shortest(doorway, TWO_FLIGHTS, level, search);
            }
            if (shortest != null) {
                candidates.add(new Candidate(shortest, doorway.facing(), search.landing(shortest.getLast())));
            }
        }
        if (candidates.stream().anyMatch(candidate -> candidate.landing() >= MIN_LANDING)) {
            candidates.removeIf(candidate -> candidate.landing() < MIN_LANDING);
        }
        candidates.sort(Comparator.comparingInt((Candidate candidate) -> -candidate.landing())
            .thenComparingInt(candidate -> candidate.path().size()));
        List<BlockPos> doors = new ArrayList<>();
        List<DddEntranceTunnel> tunnels = new ArrayList<>();
        for (Candidate candidate : candidates) {
            BlockPos door = candidate.path().get(0);
            if (tunnels.size() >= level.maxTunnels() || doors.stream().anyMatch(other -> other.distSqr(door) < TUNNEL_SPACING * TUNNEL_SPACING)) {
                continue;
            }
            doors.add(door);
            tunnels.add(new DddEntranceTunnel(candidate.path(), candidate.facing(), ruins, palette, level.periculum()));
        }
        return tunnels;
    }

    private record Candidate(List<BlockPos> path, Direction facing, int landing) {
    }

    private static @Nullable List<BlockPos> shortest(Doorway doorway, List<boolean[]> profiles, DddRuin.Level level, Search search) {
        List<BlockPos> shortest = null;
        for (boolean[] drops : profiles) {
            int limit = shortest == null ? TUNNEL_LENGTH : shortest.size() - 2;
            List<BlockPos> path = walk(doorway, drops, limit, level, search);
            if (path != null) {
                shortest = path;
            }
        }
        return shortest;
    }

    private static @Nullable List<BlockPos> walk(Doorway doorway, boolean[] drops, int maxSteps, DddRuin.Level level, Search search) {
        List<BlockPos> path = new ArrayList<>();
        BlockPos pos = doorway.pos().relative(doorway.facing());
        for (int step = 0; step <= maxSteps; step++) {
            if (pos.getY() < level.minY() || pos.getY() + TUNNEL_HEIGHT + 1 > level.maxY()) {
                return null;
            }
            path.add(pos);
            if (search.floods(pos)) {
                return null;
            }
            if (!search.reach.contains(pos.getX(), pos.getY(), pos.getZ()) && search.open(pos)) {
                return path;
            }
            pos = pos.relative(doorway.facing());
            if (drops[step]) {
                pos = pos.below();
            }
        }
        return null;
    }

    private static final class Search {

        private final BoxIndex reach;
        private final TerrainFluid fluid;
        private final ChunkGenerator generator;
        private final RandomState randomState;
        private final LevelHeightAccessor heights;
        private final DddRuin.Level level;
        private final Long2BooleanOpenHashMap flooded = new Long2BooleanOpenHashMap();
        private final Long2BooleanOpenHashMap opened = new Long2BooleanOpenHashMap();
        private final Long2BooleanOpenHashMap air = new Long2BooleanOpenHashMap();
        private final Long2IntOpenHashMap landings = new Long2IntOpenHashMap();

        private Search(BoxIndex reach, TerrainFluid fluid, ChunkGenerator generator, RandomState randomState, LevelHeightAccessor heights, DddRuin.Level level) {
            this.reach = reach;
            this.level = level;
            this.fluid = fluid;
            this.generator = generator;
            this.randomState = randomState;
            this.heights = heights;
        }

        private boolean floods(BlockPos floor) {
            long key = floor.asLong();
            if (flooded.containsKey(key)) {
                return flooded.get(key);
            }
            if (fluid.samples() >= FLUID_BUDGET) {
                return true;
            }
            boolean result = false;
            for (int dx = -1; dx <= 1 && !result; dx++) {
                for (int dz = -1; dz <= 1 && !result; dz++) {
                    for (int dy = 1; dy <= TUNNEL_HEIGHT && !result; dy++) {
                        result = fluid.isLiquid(floor.getX() + dx, floor.getY() + dy, floor.getZ() + dz);
                    }
                }
            }
            flooded.put(key, result);
            return result;
        }

        private boolean open(BlockPos floor) {
            long key = floor.asLong();
            if (opened.containsKey(key)) {
                return opened.get(key);
            }
            boolean result = openAir(floor.above(), generator, randomState, heights);
            opened.put(key, result);
            return result;
        }

        private int landing(BlockPos mouth) {
            long start = mouth.asLong();
            if (landings.containsKey(start)) {
                return landings.get(start);
            }
            LongOpenHashSet seen = new LongOpenHashSet();
            LongArrayFIFOQueue queue = new LongArrayFIFOQueue();
            seen.add(start);
            queue.enqueue(start);
            int count = 0;
            while (!queue.isEmpty() && count < LANDING_CAP) {
                long node = queue.dequeueLong();
                int x = BlockPos.getX(node);
                int y = BlockPos.getY(node);
                int z = BlockPos.getZ(node);
                if (node != start) {
                    count++;
                }
                for (Direction direction : Direction.Plane.HORIZONTAL) {
                    int nx = x + direction.getStepX();
                    int nz = z + direction.getStepZ();
                    if (Math.abs(nx - mouth.getX()) > LANDING_RADIUS || Math.abs(nz - mouth.getZ()) > LANDING_RADIUS) {
                        continue;
                    }
                    int ny = step(x, y, z, nx, nz);
                    if (ny == Integer.MIN_VALUE) {
                        continue;
                    }
                    long next = BlockPos.asLong(nx, ny, nz);
                    if (seen.add(next)) {
                        queue.enqueue(next);
                    }
                }
            }
            landings.put(start, count);
            return count;
        }

        private int step(int x, int y, int z, int nx, int nz) {
            if (stands(nx, y, nz)) {
                return y;
            }
            if (air(x, y + 3, z) && stands(nx, y + 1, nz)) {
                return y + 1;
            }
            if (!air(nx, y + 1, nz) || !air(nx, y + 2, nz)) {
                return Integer.MIN_VALUE;
            }
            for (int fall = 1; fall <= MAX_FALL; fall++) {
                if (stands(nx, y - fall, nz)) {
                    return y - fall;
                }
                if (!air(nx, y - fall + 1, nz)) {
                    return Integer.MIN_VALUE;
                }
            }
            return Integer.MIN_VALUE;
        }

        private boolean stands(int x, int floorY, int z) {
            return !air(x, floorY, z) && air(x, floorY + 1, z) && air(x, floorY + 2, z);
        }

        private boolean air(int x, int y, int z) {
            long key = BlockPos.asLong(x, y, z);
            if (air.containsKey(key)) {
                return air.get(key);
            }
            boolean result = y >= heights.getMinY() && y < heights.getMaxY()
                && (level.holds(y) || !LabyrinthSites.isSolid(x, y, z))
                && TerrainAir.isAir(randomState, TerrainAir.finalDensity(randomState), x, y, z);
            air.put(key, result);
            return result;
        }
    }

    private static List<boolean[]> oneFlight() {
        List<boolean[]> profiles = new ArrayList<>();
        profiles.add(new boolean[TUNNEL_LENGTH + 1]);
        for (int run : FLAT_RUNS) {
            for (int drop : FLIGHT_DROPS) {
                boolean[] drops = new boolean[TUNNEL_LENGTH + 1];
                addFlight(drops, run, drop);
                profiles.add(drops);
            }
        }
        return profiles;
    }

    private static List<boolean[]> twoFlights() {
        List<boolean[]> profiles = new ArrayList<>();
        for (int run : new int[] {2, 6, 12, 20}) {
            for (int first : new int[] {2, 4}) {
                for (int gap : new int[] {4, 10}) {
                    for (int second : new int[] {2, 4}) {
                        boolean[] drops = new boolean[TUNNEL_LENGTH + 1];
                        addFlight(drops, run, first);
                        addFlight(drops, run + first + gap, second);
                        profiles.add(drops);
                    }
                }
            }
        }
        return profiles;
    }

    // Marks the steps from start that descend, one block each.
    private static void addFlight(boolean[] drops, int start, int length) {
        for (int i = start; i < start + length && i < drops.length; i++) {
            drops[i] = true;
        }
    }

    private static boolean openAir(BlockPos pos, ChunkGenerator generator, RandomState randomState, LevelHeightAccessor heights) {
        if (pos.getY() < heights.getMinY() || pos.getY() + 1 >= heights.getMaxY()) {
            return false;
        }
        if (LabyrinthSites.isSolid(pos.getX(), pos.getY(), pos.getZ())) {
            return false;
        }
        DensityFunction density = TerrainAir.finalDensity(randomState);
        return TerrainAir.isAir(randomState, density, pos.getX(), pos.getY(), pos.getZ())
            && TerrainAir.isAir(randomState, density, pos.getX(), pos.getY() + 1, pos.getZ());
    }
}
