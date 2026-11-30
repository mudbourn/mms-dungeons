package info.mudbourn.mmsdungeons.dungeon.floors;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.JigsawBlock;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.JigsawBlockInfo;

// Removes dead ends and finds the doorways of kept pieces that lead nowhere.
public final class FloorPruner {

    public record Opening(BlockPos pos, Direction facing) {
    }

    private FloorPruner() {
    }

    private record Link(int a, int b, BlockPos posA, BlockPos posB) {
    }

    // Which pieces survive: halls and multi-doorway rooms need two live neighbors.
    public static boolean[] prune(List<FloorPiece> pieces) {
        int count = pieces.size();
        List<Link> links = chanceLinks(pieces);
        boolean[] alive = new boolean[count];
        Arrays.fill(alive, true);
        boolean changed = true;
        while (changed) {
            changed = false;
            for (int i = 0; i < count; i++) {
                FloorPiece piece = pieces.get(i);
                if (!alive[i] || piece.kind() == FloorPiece.Kind.COMMON) {
                    continue;
                }
                boolean needsTwo = piece.kind() == FloorPiece.Kind.HALL || doorways(piece) >= 2;
                if (neighbours(pieces, links, alive, i) <= (needsTwo ? 1 : 0)) {
                    alive[i] = false;
                    changed = true;
                }
            }
        }
        boolean[] reached = new boolean[count];
        for (int i = 0; i < count; i++) {
            int parent = pieces.get(i).parent();
            reached[i] = alive[i] && (parent < 0 || reached[parent]);
        }
        return reached;
    }

    // Structural doorways of kept pieces that no kept piece uses.
    public static List<Opening> openings(List<FloorPiece> pieces, boolean[] kept) {
        Set<BlockPos> used = new HashSet<>(joins(pieces, kept));
        List<Opening> openings = new ArrayList<>();
        for (int i = 0; i < pieces.size(); i++) {
            FloorPiece piece = pieces.get(i);
            if (!kept[i] || piece.kind() == FloorPiece.Kind.COMMON) {
                continue;
            }
            for (JigsawBlockInfo jigsaw : piece.jigsaws()) {
                if (isDoorway(jigsaw) && !used.contains(jigsaw.pos())) {
                    openings.add(new Opening(jigsaw.pos(), JigsawBlock.getFrontFacing(jigsaw.state())));
                }
            }
        }
        return openings;
    }

    // Jigsaw blocks of kept pieces that join two kept pieces.
    public static List<BlockPos> joins(List<FloorPiece> pieces, boolean[] kept) {
        List<BlockPos> joins = new ArrayList<>();
        for (int i = 0; i < pieces.size(); i++) {
            if (!kept[i]) {
                continue;
            }
            joins.add(pieces.get(i).ownDoor());
            if (pieces.get(i).parent() >= 0) {
                joins.add(pieces.get(i).parentDoor());
            }
        }
        for (Link link : chanceLinks(pieces)) {
            if (kept[link.a()] && kept[link.b()]) {
                joins.add(link.posA());
                joins.add(link.posB());
            }
        }
        return joins;
    }

    private static boolean isDoorway(JigsawBlockInfo jigsaw) {
        return JigsawBlock.getFrontFacing(jigsaw.state()).getAxis().isHorizontal()
            && jigsaw.pool().identifier().getPath().startsWith("dungeon/plains/");
    }

    private static int doorways(FloorPiece piece) {
        int total = 0;
        for (JigsawBlockInfo jigsaw : piece.jigsaws()) {
            total += isDoorway(jigsaw) ? 1 : 0;
        }
        return total;
    }

    private static List<Link> chanceLinks(List<FloorPiece> pieces) {
        Map<BlockPos, Integer> owners = new HashMap<>();
        Map<BlockPos, JigsawBlockInfo> blocks = new HashMap<>();
        for (int i = 0; i < pieces.size(); i++) {
            for (JigsawBlockInfo jigsaw : pieces.get(i).jigsaws()) {
                owners.put(jigsaw.pos(), i);
                blocks.put(jigsaw.pos(), jigsaw);
            }
        }
        List<Link> links = new ArrayList<>();
        for (Map.Entry<BlockPos, JigsawBlockInfo> entry : blocks.entrySet()) {
            JigsawBlockInfo a = entry.getValue();
            BlockPos target = a.pos().relative(JigsawBlock.getFrontFacing(a.state()));
            JigsawBlockInfo b = blocks.get(target);
            int ia = owners.get(a.pos());
            if (b == null || ia >= owners.get(target) || !JigsawBlock.canAttach(a, b)) {
                continue;
            }
            Link link = new Link(ia, owners.get(target), a.pos(), b.pos());
            if (!structural(pieces, link)) {
                links.add(link);
            }
        }
        return links;
    }

    private static boolean structural(List<FloorPiece> pieces, Link link) {
        FloorPiece a = pieces.get(link.a());
        FloorPiece b = pieces.get(link.b());
        return b.parent() == link.a() && b.parentDoor().equals(link.posA()) && b.ownDoor().equals(link.posB())
            || a.parent() == link.b() && a.parentDoor().equals(link.posB()) && a.ownDoor().equals(link.posA());
    }

    private static int neighbours(List<FloorPiece> pieces, List<Link> links, boolean[] alive, int index) {
        int parent = pieces.get(index).parent();
        int total = parent < 0 || alive[parent] ? 1 : 0;
        for (int j = index + 1; j < pieces.size(); j++) {
            if (pieces.get(j).parent() == index && alive[j] && pieces.get(j).kind() != FloorPiece.Kind.COMMON) {
                total++;
            }
        }
        for (Link link : links) {
            int other = link.a() == index ? link.b() : link.b() == index ? link.a() : -1;
            if (other >= 0 && alive[other] && pieces.get(other).kind() != FloorPiece.Kind.COMMON) {
                total++;
            }
        }
        return total;
    }
}
