package info.mudbourn.mmsdungeons.dungeon.rigs;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

// The JSON record of one saved rig.
public final class RigManifest {

    private RigManifest() {
    }

    public static JsonObject build(
        RigLayer layer,
        long seed,
        Archetype archetype,
        int height,
        List<RigFloor> floors,
        List<BoundingBox> boxes
    ) {
        JsonObject root = new JsonObject();
        root.addProperty("layer", layer.id());
        root.addProperty("seed", seed);
        root.addProperty("archetype", archetype.id());
        root.addProperty("height", height);
        JsonArray tiers = new JsonArray();
        JsonArray list = new JsonArray();
        for (int f = 0; f < floors.size(); f++) {
            tiers.add(floors.get(f).tier());
            list.add(floor(f, floors.get(f)));
        }
        root.add("tiers", tiers);
        root.add("floors", list);
        root.add("stairwells", stairwells(floors.size()));
        root.add("core", core(floors.size()));
        root.add("boxes", boxes(boxes));
        root.add("openings", openings(floors));
        return root;
    }

    private static JsonArray boxes(List<BoundingBox> boxes) {
        JsonArray list = new JsonArray();
        for (BoundingBox box : boxes) {
            JsonArray entry = new JsonArray();
            entry.add(box.minX());
            entry.add(box.minY());
            entry.add(box.minZ());
            entry.add(box.maxX());
            entry.add(box.maxY());
            entry.add(box.maxZ());
            list.add(entry);
        }
        return list;
    }

    private static JsonArray openings(List<RigFloor> floors) {
        JsonArray list = new JsonArray();
        for (int f = 0; f < floors.size(); f++) {
            for (FloorPruner.Opening opening : floors.get(f).sealed()) {
                list.add(doorway(opening.pos().above(f * FloorSlots.HEIGHT), opening.facing()));
            }
        }
        return list;
    }

    private static JsonObject floor(int index, RigFloor floor) {
        JsonObject root = new JsonObject();
        root.addProperty("tier", floor.tier());
        root.addProperty("seed", floor.seed());
        root.addProperty("top", floor.top());
        root.addProperty("y", index * FloorSlots.HEIGHT);
        JsonArray pieces = new JsonArray();
        for (int i = 0; i < floor.pieces().size(); i++) {
            if (floor.kept()[i]) {
                FloorPiece piece = floor.pieces().get(i);
                JsonObject entry = new JsonObject();
                entry.addProperty("template", piece.id().toString());
                entry.add("pos", position(piece.pos()));
                entry.addProperty("rotation", piece.rotation().name());
                pieces.add(entry);
            }
        }
        root.add("pieces", pieces);
        JsonArray sealed = new JsonArray();
        for (FloorPruner.Opening opening : floor.sealed()) {
            sealed.add(doorway(opening.pos(), opening.facing()));
        }
        root.add("sealed", sealed);
        JsonArray walled = new JsonArray();
        for (FloorSlots.Entry entry : floor.walled()) {
            walled.add(doorway(entry.pos(), entry.facing()));
        }
        root.add("walledLandings", walled);
        JsonArray walledCore = new JsonArray();
        for (FloorSlots.Entry entry : floor.walledCore()) {
            walledCore.add(doorway(entry.pos(), entry.facing()));
        }
        root.add("walledCore", walledCore);
        return root;
    }

    private static JsonObject stairwells(int floors) {
        JsonArray columns = new JsonArray();
        List<BoundingBox> reserved = FloorSlots.reserved(true);
        for (BoundingBox box : reserved.subList(1, reserved.size())) {
            JsonObject column = new JsonObject();
            column.add("min", position(new BlockPos(box.minX(), 0, box.minZ())));
            column.add("max", position(new BlockPos(box.maxX(), RigStairwells.ceiling(floors), box.maxZ())));
            columns.add(column);
        }
        JsonArray doorways = new JsonArray();
        for (int y = FloorSlots.LEVEL_B; y <= RigStairwells.top(floors); y += FloorSlots.LEVEL_B) {
            for (FloorSlots.Entry entry : FloorSlots.stairEntries(false)) {
                BlockPos pos = entry.pos();
                doorways.add(doorway(new BlockPos(pos.getX(), y, pos.getZ()), entry.facing()));
            }
        }
        JsonObject root = new JsonObject();
        root.add("columns", columns);
        root.add("doorways", doorways);
        return root;
    }

    private static JsonObject core(int floors) {
        JsonObject core = new JsonObject();
        core.addProperty("template", RigCore.TEMPLATE.toString());
        core.add("pos", position(new BlockPos(FloorSlots.CORE_MIN, 0, FloorSlots.CORE_MIN)));
        JsonArray landings = new JsonArray();
        RigCore.landings(floors).forEach(landings::add);
        core.add("landings", landings);
        JsonArray entries = new JsonArray();
        for (FloorSlots.Entry entry : FloorSlots.coreEntries()) {
            entries.add(doorway(entry.pos(), entry.facing()));
        }
        core.add("doorways", entries);
        JsonArray faces = new JsonArray();
        for (FloorSlots.Entry entry : FloorSlots.landingEntries()) {
            faces.add(doorway(entry.pos(), entry.facing()));
        }
        core.add("landingDoorways", faces);
        return core;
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
