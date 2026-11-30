package info.mudbourn.mmsdungeons.dungeon.rigs;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.resources.Identifier;

// One laid out and pruned floor of a rig.
public record RigFloor(
    int tier,
    long seed,
    boolean top,
    FloorCatalog catalog,
    List<FloorPiece> pieces,
    boolean[] kept,
    List<FloorPruner.Opening> sealed,
    List<FloorSlots.Entry> walled,
    List<FloorSlots.Entry> walledCore
) {

    public List<Identifier> keptIds() {
        List<Identifier> ids = new ArrayList<>();
        for (int i = 0; i < pieces.size(); i++) {
            if (kept[i]) {
                ids.add(pieces.get(i).id());
            }
        }
        return ids;
    }

    // The entries no kept piece opens onto.
    public static List<FloorSlots.Entry> unconnected(
        List<FloorPiece> pieces,
        boolean[] kept,
        List<FloorSlots.Entry> entries
    ) {
        List<FloorSlots.Entry> missing = new ArrayList<>();
        for (FloorSlots.Entry entry : entries) {
            boolean found = false;
            for (int i = 0; i < pieces.size() && !found; i++) {
                found = kept[i] && pieces.get(i).parent() < 0 && pieces.get(i).parentDoor().equals(entry.pos());
            }
            if (!found) {
                missing.add(entry);
            }
        }
        return missing;
    }
}
