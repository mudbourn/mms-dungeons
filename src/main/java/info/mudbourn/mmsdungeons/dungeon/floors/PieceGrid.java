package info.mudbourn.mmsdungeons.dungeon.floors;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

// Spatial grid of placed boxes on 16-block columns, answering overlap tests.
public final class PieceGrid {

    private static final int SHIFT = 4;

    private final Long2ObjectOpenHashMap<List<BoundingBox>> columns = new Long2ObjectOpenHashMap<>();

    public void add(BoundingBox box) {
        for (int cx = box.minX() >> SHIFT; cx <= box.maxX() >> SHIFT; cx++) {
            for (int cz = box.minZ() >> SHIFT; cz <= box.maxZ() >> SHIFT; cz++) {
                columns.computeIfAbsent(key(cx, cz), k -> new ArrayList<>()).add(box);
            }
        }
    }

    public boolean intersects(BoundingBox box) {
        for (int cx = box.minX() >> SHIFT; cx <= box.maxX() >> SHIFT; cx++) {
            for (int cz = box.minZ() >> SHIFT; cz <= box.maxZ() >> SHIFT; cz++) {
                List<BoundingBox> boxes = columns.get(key(cx, cz));
                if (boxes == null) {
                    continue;
                }
                for (BoundingBox other : boxes) {
                    if (other.intersects(box)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static long key(int cx, int cz) {
        return ((long) cx << 32) ^ (cz & 0xFFFFFFFFL);
    }
}
