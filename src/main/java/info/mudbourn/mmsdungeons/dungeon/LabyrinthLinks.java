package info.mudbourn.mmsdungeons.dungeon;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.JigsawBlock;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

// Ladder shafts that join each pair of vertically adjacent layers of a site, each layer building its own half from its nearest doorway.
public final class LabyrinthLinks {

    private static final long SHAFT_SALT = 0x7368616674L;
    private static final int EDGE_MARGIN = 40;
    // Blocks under its band's top where a lower layer's half ends.
    private static final int TOP_STEP = 3;

    private LabyrinthLinks() {
    }

    private record Doorway(BlockPos pos, Direction facing) {
    }

    // The shaft halves a layer's start builds, one toward each adjacent layer that exists.
    public static List<StructurePiece> shafts(List<StructurePiece> kept, DddRuin ruin, long seed, StructureTemplateManager templates) {
        List<StructurePiece> out = new ArrayList<>();
        if (kept.isEmpty()) {
            return out;
        }
        BlockPos core = kept.get(0).getBoundingBox().getCenter();
        LabyrinthSites.Site site = LabyrinthSites.siteAt(seed, core.getX(), core.getZ());
        if (site == null) {
            return out;
        }
        DddRuin.Level level = ruin.level();
        DddRuin.Level above = level.above();
        DddRuin.Level below = level.below();
        boolean up = above != null && LabyrinthSites.present(site, above);
        boolean down = below != null && LabyrinthSites.present(site, below);
        if (!up && !down) {
            return out;
        }
        List<Doorway> doorways = doorways(kept, templates);
        if (doorways.isEmpty()) {
            return out;
        }
        BoundingBox territory = new BoundingBox(site.minX(), level.minY(), site.minZ(), site.maxX(), level.maxY(), site.maxZ());
        List<BoundingBox> ruins = kept.stream().map(StructurePiece::getBoundingBox).toList();
        if (up) {
            out.add(half(site, above.ordinal(), level.maxY() - TOP_STEP, seed, doorways, territory, ruins));
        }
        if (down) {
            out.add(half(site, level.ordinal(), level.minY(), seed, doorways, territory, ruins));
        }
        return out;
    }

    // One half of the shaft of the pair whose upper layer has the given ordinal, from the doorway nearest the pair's column to a height at the band's edge.
    private static LabyrinthCorridor half(
        LabyrinthSites.Site site,
        int pair,
        int y,
        long seed,
        List<Doorway> doorways,
        BoundingBox territory,
        List<BoundingBox> ruins
    ) {
        long shaft = LabyrinthSites.mix(seed ^ SHAFT_SALT ^ LabyrinthSites.mix(site.key() * 31L + pair));
        int span = LabyrinthSites.FOOTPRINT_BLOCKS - 2 * EDGE_MARGIN;
        int x = site.minX() + EDGE_MARGIN + (int) Math.floorMod(shaft >>> 8, (long) span);
        int z = site.minZ() + EDGE_MARGIN + (int) Math.floorMod(shaft >>> 24, (long) span);
        BlockPos target = new BlockPos(x, y, z);
        Doorway from = nearest(doorways, target);
        return new LabyrinthCorridor(plan(from.pos().relative(from.facing()), target), territory, ruins);
    }

    private static List<Doorway> doorways(List<StructurePiece> kept, StructureTemplateManager templates) {
        List<Doorway> doorways = new ArrayList<>();
        RandomSource random = RandomSource.create(0L);
        for (StructurePiece piece : kept) {
            if (!(piece instanceof PoolElementStructurePiece pool)) {
                continue;
            }
            for (StructureTemplate.JigsawBlockInfo info : pool.getElement()
                .getShuffledJigsawBlocks(templates, pool.getPosition(), pool.getRotation(), random)) {
                Direction facing = JigsawBlock.getFrontFacing(info.state());
                if (facing.getAxis().isHorizontal()) {
                    doorways.add(new Doorway(info.pos(), facing));
                }
            }
        }
        return doorways;
    }

    private static Doorway nearest(List<Doorway> doorways, BlockPos target) {
        Doorway best = doorways.get(0);
        for (Doorway doorway : doorways) {
            if (doorway.pos().distSqr(target) < best.pos().distSqr(target)) {
                best = doorway;
            }
        }
        return best;
    }

    // An L-shaped path that climbs one block per step and ends in a shaft down or up to the target height.
    private static List<BlockPos> plan(BlockPos start, BlockPos target) {
        List<BlockPos> path = new ArrayList<>();
        int x = start.getX();
        int y = start.getY();
        int z = start.getZ();
        path.add(new BlockPos(x, y, z));
        while (x != target.getX()) {
            x += Integer.signum(target.getX() - x);
            y += Integer.signum(target.getY() - y);
            path.add(new BlockPos(x, y, z));
        }
        while (z != target.getZ()) {
            z += Integer.signum(target.getZ() - z);
            y += Integer.signum(target.getY() - y);
            path.add(new BlockPos(x, y, z));
        }
        while (y != target.getY()) {
            y += Integer.signum(target.getY() - y);
            path.add(new BlockPos(x, y, z));
        }
        return path;
    }
}
