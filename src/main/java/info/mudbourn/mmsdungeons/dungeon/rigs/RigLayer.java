package info.mudbourn.mmsdungeons.dungeon.rigs;

import java.util.Arrays;
import java.util.Optional;

// The labyrinth layers a rig can be built for, with the spare blocks above its floors and the plains tiers listed from the top floor down.
public enum RigLayer {
    SANCTUARY("sanctuary", 4, 1, 2, 3),
    DEEP("deep", 9, 2, 3, 4),
    UPPER_PERICULUM("upper_periculum", 16, 3, 4),
    LOWER_PERICULUM("lower_periculum", 16, 4, 4);

    private final String id;
    private final int spare;
    private final int[] tiers;

    RigLayer(String id, int spare, int... tiers) {
        this.id = id;
        this.spare = spare;
        this.tiers = tiers;
    }

    public static Optional<RigLayer> byId(String id) {
        return Arrays.stream(values()).filter(layer -> layer.id.equals(id)).findFirst();
    }

    public String id() {
        return id;
    }

    public int spare() {
        return spare;
    }

    public int floors() {
        return tiers.length;
    }

    public int tier(int floor) {
        return tiers[floors() - 1 - floor];
    }
}
