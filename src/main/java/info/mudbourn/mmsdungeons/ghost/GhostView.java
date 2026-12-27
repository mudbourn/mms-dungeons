package info.mudbourn.mmsdungeons.ghost;

import java.util.List;
import java.util.Set;
import java.util.UUID;

public final class GhostView {

    private static volatile Set<UUID> ghosts = Set.of();
    private static volatile Set<Integer> glowing = Set.of();
    private static int charge;
    private static int recharge = 1;

    private GhostView() {
    }

    public static void update(
        List<UUID> ghostIds,
        List<Integer> glowingIds,
        int chargeTicks,
        int rechargeTicks
    ) {
        ghosts = Set.copyOf(ghostIds);
        glowing = Set.copyOf(glowingIds);
        charge = chargeTicks;
        recharge = Math.max(
            1,
            rechargeTicks
        );
    }

    public static void clear() {
        update(
            List.of(),
            List.of(),
            0,
            1
        );
    }

    public static boolean isGhost(UUID player) {
        return ghosts.contains(player);
    }

    public static boolean isGlowing(int entity) {
        return glowing.contains(entity);
    }

    public static int chargePercent() {
        return 100 - Math.min(
            100,
            charge * 100 / recharge
        );
    }
}
