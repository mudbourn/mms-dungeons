package info.mudbourn.mmsdungeons.dungeon;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.JigsawBlock;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pools.JigsawJunction;
import net.minecraft.world.level.levelgen.structure.pools.SinglePoolElement;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.jspecify.annotations.Nullable;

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
    private static final int JUNCTION_SLACK = 2;
    private static final Block[] PASSABLE = {Blocks.AIR, Blocks.CAVE_AIR, Blocks.SNOW, Blocks.CARPET.red()};

    private DddPruning() {
    }

    public record Doorway(
        BlockPos pos,
        Direction facing,
        BoundingBox owner,
        boolean open
    ) {
    }

    public record Pruned(
        List<StructurePiece> pieces,
        List<Doorway> doorways
    ) {
    }

    public static @Nullable Pruned prune(
        List<StructurePiece> pieces,
        BoundingBox bounds,
        StructureTemplateManager templates
    ) {
        int count = pieces.size();
        if (count == 0 || !(pieces.get(0) instanceof PoolElementStructurePiece)) {
            return new Pruned(
                pieces,
                List.of()
            );
        }
        if (!inside(
            pieces.get(0),
            bounds
        )) {
            return null;
        }

        Kind[] kinds = new Kind[count];
        for (int i = 0; i < count; i++) {
            boolean allowed = inside(
                pieces.get(i),
                bounds
            );
            kinds[i] = i == 0 ? Kind.START : allowed ? classify(pieces.get(i)) : Kind.REMOVED;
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

        boolean[] reached = reachable(
            links,
            alive
        );
        List<StructurePiece> kept = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            if (reached[i]) {
                kept.add(pieces.get(i));
            }
        }

        return new Pruned(
            kept,
            doorways(
                pieces,
                kinds,
                reached,
                templates
            )
        );
    }

    private static boolean inside(
        StructurePiece piece,
        BoundingBox bounds
    ) {
        BoundingBox box = piece.getBoundingBox();
        return box.minX() >= bounds.minX() && box.maxX() <= bounds.maxX()
            && box.minY() >= bounds.minY() && box.maxY() <= bounds.maxY()
            && box.minZ() >= bounds.minZ() && box.maxZ() <= bounds.maxZ();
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

    private static boolean opens(BlockPos door, Direction facing, LongOpenHashSet passable) {
        BlockPos inside = door.relative(facing.getOpposite());
        return passable.contains(door.above().asLong())
            && passable.contains(door.above(2).asLong())
            && passable.contains(inside.above().asLong())
            && passable.contains(inside.above(2).asLong());
    }
}
