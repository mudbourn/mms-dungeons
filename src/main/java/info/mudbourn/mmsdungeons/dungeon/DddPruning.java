package info.mudbourn.mmsdungeons.dungeon;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.block.JigsawBlock;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pools.JigsawJunction;
import net.minecraft.world.level.levelgen.structure.pools.SinglePoolElement;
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
        SURFACE,
        REMOVED
    }

    private static final String[] ATTACHMENT_FOLDERS = {"decoration", "feature", "spawner", "cleaner", "loot"};
    private static final String[] ROADBLOCKS = {"dungeon_obstructed_hall", "fallen_hall", "floded_hall", "death_stairs"};

    private static final int ENCAPSULATE_REACH = 12;
    private static final int[] DROP_INTERVALS = {0, 3, 2};

    // Blocks the core keeps above its highest side doorway, which sits at its base.
    public static final int CORE_HEADROOM = 8;
    private static final int TUNNEL_SPACING = 24;
    // Doorways farthest from the core that are tried as tunnel starts.
    private static final int MAX_DOORWAYS = 48;

    private DddPruning() {
    }

    // A doorway block of a labyrinth and the way it faces out.
    public record Doorway(BlockPos pos, Direction facing) {
    }

    // Returns the surviving pieces inside the labyrinth's Y band with a trimmed tower and entrance tunnels, or an empty list when no entrance reaches cave air.
    public static List<StructurePiece> prune(
        List<StructurePiece> pieces,
        DddRuin ruin,
        ChunkGenerator generator,
        RandomState randomState,
        StructureTemplateManager templates,
        LevelHeightAccessor heights
    ) {
        int count = pieces.size();
        if (count == 0 || !(pieces.get(0) instanceof PoolElementStructurePiece)) {
            return pieces;
        }
        BlockPos core = pieces.get(0).getBoundingBox().getCenter();
        LabyrinthSites.Site site = LabyrinthSites.siteAt(core.getX(), core.getZ());
        capCore(pieces, templates);
        if (site == null || !allowed(pieces.get(0), ruin, site)) {
            return List.of();
        }
        Kind[] kinds = new Kind[count];
        for (int i = 0; i < count; i++) {
            kinds[i] = i == 0 ? Kind.START : allowed(pieces.get(i), ruin, site) ? classify(pieces.get(i)) : Kind.REMOVED;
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
        boolean towered = trimTowers(pieces, kinds, reached, randomState, heights);
        List<DddEntranceTunnel> tunnels = findTunnels(pieces, kinds, reached, ruin, generator, randomState, templates, heights);
        if (!towered && tunnels.isEmpty()) {
            return List.of();
        }
        List<StructurePiece> kept = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            if (reached[i]) {
                kept.add(pieces.get(i));
            }
        }
        kept.addAll(tunnels);
        return kept;
    }

    // Whether a template pool holds Deadly Deadly Dungeon cores.
    public static boolean isCorePool(Identifier pool) {
        return pool.getNamespace().equals("ddd") && pool.getPath().startsWith("dungeon/") && pool.getPath().endsWith("/cores");
    }

    // Whether a start piece is a Deadly Deadly Dungeon core.
    public static boolean isCore(PoolElementStructurePiece piece) {
        if (!(piece.getElement() instanceof SinglePoolElement element)) {
            return false;
        }
        Identifier template = element.getTemplateLocation();
        return template.getNamespace().equals("ddd") && template.getPath().startsWith("dungeon/") && template.getPath().contains("/cores/");
    }

    // A core's box cut to the height pruning caps it to, for the world height check.
    public static BoundingBox cappedCore(BoundingBox box) {
        return new BoundingBox(box.minX(), box.minY(), box.minZ(), box.maxX(), Math.min(box.maxY(), box.minY() + CORE_HEADROOM), box.maxZ());
    }

    // Cuts the core's spire off a few blocks above its highest side doorway.
    private static void capCore(List<StructurePiece> pieces, StructureTemplateManager templates) {
        if (!(pieces.get(0) instanceof PoolElementStructurePiece core)) {
            return;
        }
        int highest = Integer.MIN_VALUE;
        for (StructureTemplate.JigsawBlockInfo doorway : core.getElement()
            .getShuffledJigsawBlocks(templates, core.getPosition(), core.getRotation(), RandomSource.create(0L))) {
            if (JigsawBlock.getFrontFacing(doorway.state()).getAxis().isHorizontal()) {
                highest = Math.max(highest, doorway.pos().getY());
            }
        }
        if (highest != Integer.MIN_VALUE) {
            ((TowerPiece) (Object) core).mmsDungeons$setTowerTop(highest + CORE_HEADROOM);
        }
    }

    // Inside the labyrinth's Y band and its own site's footprint.
    private static boolean allowed(StructurePiece piece, DddRuin ruin, LabyrinthSites.Site site) {
        BoundingBox box = piece.getBoundingBox();
        int top = piece instanceof PoolElementStructurePiece ? ((TowerPiece) (Object) piece).mmsDungeons$towerTop() : TowerPiece.UNSET;
        int maxY = top == TowerPiece.UNSET ? box.maxY() : Math.min(box.maxY(), top);
        if (box.minY() < ruin.minY() || maxY > ruin.maxY()) {
            return false;
        }
        return LabyrinthSites.insideFootprint(box, site);
    }

    // Trims each reachable tower to the cave air it meets and drops the ones that never meet any.
    private static boolean trimTowers(
        List<StructurePiece> pieces,
        Kind[] kinds,
        boolean[] reached,
        RandomState randomState,
        LevelHeightAccessor heights
    ) {
        List<BoundingBox> reachList = new ArrayList<>();
        for (int i = 0; i < pieces.size(); i++) {
            if (reached[i] && kinds[i] != Kind.SURFACE) {
                reachList.add(pieces.get(i).getBoundingBox().inflatedBy(ENCAPSULATE_REACH));
            }
        }
        BoxIndex reachBoxes = new BoxIndex(reachList);
        boolean towered = false;
        for (int i = 0; i < pieces.size(); i++) {
            if (!reached[i] || kinds[i] != Kind.SURFACE) {
                continue;
            }
            int top = DddTowerTrim.trimTop(pieces.get(i).getBoundingBox(), reachBoxes, randomState, heights);
            if (top == TowerPiece.UNSET) {
                reached[i] = false;
            } else {
                ((TowerPiece) (Object) pieces.get(i)).mmsDungeons$setTowerTop(top);
                towered = true;
            }
        }
        return towered;
    }

    private static Kind classify(StructurePiece piece) {
        if (!(piece instanceof PoolElementStructurePiece pool) || !(pool.getElement() instanceof SinglePoolElement single)) {
            return Kind.ATTACHMENT;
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
        if (path.contains("/surfaces")) {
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
            if (links[index][other] && alive[other] && kinds[other] != Kind.ATTACHMENT && kinds[other] != Kind.SURFACE) {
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
                    IntArrayList near = columns.get(column(x >> 4, z >> 4));
                    if (near == null) {
                        continue;
                    }
                    for (int k = 0; k < near.size(); k++) {
                        int b = near.getInt(k);
                        if (b != a && !links[a][b]
                            && x >= reach[b].minX() && x <= reach[b].maxX()
                            && z >= reach[b].minZ() && z <= reach[b].maxZ()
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

    // Tunnels, a few per ruin, from doorways spread around the ruin out to cave air.
    private static List<DddEntranceTunnel> findTunnels(
        List<StructurePiece> pieces,
        Kind[] kinds,
        boolean[] alive,
        DddRuin ruin,
        ChunkGenerator generator,
        RandomState randomState,
        StructureTemplateManager templates,
        LevelHeightAccessor heights
    ) {
        List<BoundingBox> ruins = new ArrayList<>();
        for (int i = 0; i < pieces.size(); i++) {
            if (alive[i]) {
                ruins.add(pieces.get(i).getBoundingBox());
            }
        }
        RandomSource random = RandomSource.create(0L);
        List<Doorway> doorways = new ArrayList<>();
        for (int i = 0; i < pieces.size(); i++) {
            if (!alive[i] || kinds[i] == Kind.ATTACHMENT || !(pieces.get(i) instanceof PoolElementStructurePiece pool)) {
                continue;
            }
            for (StructureTemplate.JigsawBlockInfo doorway : pool.getElement()
                .getShuffledJigsawBlocks(templates, pool.getPosition(), pool.getRotation(), random)) {
                if (JigsawBlock.getFrontFacing(doorway.state()).getAxis().isHorizontal()) {
                    doorways.add(new Doorway(doorway.pos(), JigsawBlock.getFrontFacing(doorway.state())));
                }
            }
        }
        BlockPos center = pieces.get(0).getBoundingBox().getCenter();
        return tunnels(doorways, ruins, ruin, center, null, generator, randomState, heights);
    }

    // Tunnels, a few per labyrinth, from the doorways farthest from the center out to cave air, each staying inside the reach box when one is given.
    public static List<DddEntranceTunnel> tunnels(
        List<Doorway> doorways,
        List<BoundingBox> ruins,
        DddRuin ruin,
        BlockPos center,
        @Nullable BoundingBox reach,
        ChunkGenerator generator,
        RandomState randomState,
        LevelHeightAccessor heights
    ) {
        BoxIndex reachBoxes = new BoxIndex(ruins.stream().map(box -> box.inflatedBy(ENCAPSULATE_REACH)).toList());
        List<Doorway> sorted = new ArrayList<>(doorways);
        sorted.sort(Comparator.comparingDouble((Doorway doorway) -> doorway.pos().distSqr(center)).reversed());

        List<List<BlockPos>> candidates = new ArrayList<>();
        for (Doorway doorway : sorted.subList(0, Math.min(MAX_DOORWAYS, sorted.size()))) {
            List<BlockPos> shortest = null;
            for (int dropEvery : DROP_INTERVALS) {
                int limit = shortest == null ? ruin.maxTunnelLength() : shortest.size() - 2;
                List<BlockPos> path = walk(doorway.pos(), doorway.facing(), dropEvery, limit, ruin, reachBoxes, generator, randomState, heights);
                if (path != null && (shortest == null || path.size() < shortest.size())) {
                    shortest = path;
                }
            }
            if (shortest != null && (reach == null || shortest.stream().allMatch(reach::isInside))) {
                candidates.add(shortest);
            }
        }
        candidates.sort(Comparator.comparingInt(List::size));
        List<BlockPos> doors = new ArrayList<>();
        List<DddEntranceTunnel> tunnels = new ArrayList<>();
        for (List<BlockPos> path : candidates) {
            BlockPos door = path.get(0);
            if (tunnels.size() >= ruin.maxTunnels() || doors.stream().anyMatch(other -> other.distSqr(door) < TUNNEL_SPACING * TUNNEL_SPACING)) {
                continue;
            }
            doors.add(door);
            tunnels.add(new DddEntranceTunnel(path, ruins));
        }
        return tunnels;
    }

    // Steps outward from a doorway until two stacked air blocks lie outside every ruin reach box.
    private static List<BlockPos> walk(
        BlockPos doorway,
        Direction facing,
        int dropEvery,
        int maxSteps,
        DddRuin ruin,
        BoxIndex reachBoxes,
        ChunkGenerator generator,
        RandomState randomState,
        LevelHeightAccessor heights
    ) {
        List<BlockPos> path = new ArrayList<>();
        BlockPos pos = doorway.relative(facing);
        for (int step = 0; step <= maxSteps; step++) {
            path.add(pos);
            if (!reachBoxes.contains(pos.getX(), pos.getY(), pos.getZ()) && openAir(pos, generator, randomState, heights)) {
                return path;
            }
            pos = pos.relative(facing);
            if (dropEvery > 0 && (step + 1) % dropEvery == 0) {
                pos = pos.below();
            }
            if (pos.getY() < ruin.minY() || pos.getY() + 3 > ruin.maxY()) {
                return null;
            }
        }
        return null;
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
