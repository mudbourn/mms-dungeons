package info.mudbourn.mmsdungeons.dungeon.floors;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

// The JSON record of one saved floor.
public final class FloorManifest {

    private FloorManifest() {
    }

    public static JsonObject build(
        int tier,
        long seed,
        boolean top,
        List<FloorPiece> pieces,
        boolean[] kept,
        List<FloorPruner.Opening> sealed
    ) {
        JsonObject root = new JsonObject();
        root.addProperty("tier", tier);
        root.addProperty("seed", seed);
        root.addProperty("top", top);
        JsonArray list = new JsonArray();
        for (int i = 0; i < pieces.size(); i++) {
            if (kept[i]) {
                FloorPiece piece = pieces.get(i);
                JsonObject entry = new JsonObject();
                entry.addProperty("template", piece.id().toString());
                entry.add("pos", position(piece.pos()));
                entry.addProperty("rotation", piece.rotation().name());
                list.add(entry);
            }
        }
        root.add("pieces", list);
        JsonArray walls = new JsonArray();
        for (FloorPruner.Opening opening : sealed) {
            walls.add(doorway(opening.pos(), opening.facing()));
        }
        root.add("sealed", walls);
        root.add("slots", slots());
        return root;
    }

    private static JsonObject slots() {
        JsonObject slots = new JsonObject();
        BoundingBox core = FloorSlots.core();
        slots.add("core", column(core));
        JsonArray stairwells = new JsonArray();
        List<BoundingBox> reserved = FloorSlots.reserved();
        for (BoundingBox box : reserved.subList(1, reserved.size())) {
            stairwells.add(column(box));
        }
        slots.add("stairwells", stairwells);
        JsonArray entries = new JsonArray();
        for (FloorSlots.Entry entry : FloorSlots.entries()) {
            entries.add(doorway(entry.pos(), entry.facing()));
        }
        slots.add("entries", entries);
        return slots;
    }

    private static JsonObject column(BoundingBox box) {
        JsonObject column = new JsonObject();
        column.add("min", position(new BlockPos(box.minX(), box.minY(), box.minZ())));
        column.add("max", position(new BlockPos(box.maxX(), box.maxY(), box.maxZ())));
        return column;
    }

    private static JsonObject doorway(BlockPos pos, Direction facing) {
        JsonObject doorway = new JsonObject();
        doorway.add("pos", position(pos));
        doorway.addProperty("facing", facing.getName());
        return doorway;
    }

    private static JsonArray position(BlockPos pos) {
        JsonArray array = new JsonArray();
        array.add(pos.getX());
        array.add(pos.getY());
        array.add(pos.getZ());
        return array;
    }
}
