package info.mudbourn.mmsdungeons.dungeon.rigs;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

// The boxes of a rig that hold built space, in the rig's own coordinates.
public final class RigBoxes {

    private RigBoxes() {
    }

    public static List<BoundingBox> of(List<RigFloor> floors, BoundingBox core) {
        List<BoundingBox> boxes = new ArrayList<>();
        for (int f = 0; f < floors.size(); f++) {
            RigFloor floor = floors.get(f);
            for (int i = 0; i < floor.pieces().size(); i++) {
                if (floor.kept()[i]) {
                    BoundingBox box = floor.pieces().get(i).box();
                    int dy = f * FloorSlots.HEIGHT;
                    boxes.add(new BoundingBox(box.minX(), box.minY() + dy, box.minZ(), box.maxX(), box.maxY() + dy, box.maxZ()));
                }
            }
        }
        boxes.add(core);
        for (int landing : RigCore.landings(floors.size())) {
            boxes.add(RigCore.landingBox(landing));
        }
        List<BoundingBox> reserved = FloorSlots.reserved(true);
        for (BoundingBox column : reserved.subList(1, reserved.size())) {
            boxes.add(new BoundingBox(
                column.minX(),
                0,
                column.minZ(),
                column.maxX(),
                RigStairwells.ceiling(floors.size()),
                column.maxZ()
            ));
        }
        return boxes;
    }
}
