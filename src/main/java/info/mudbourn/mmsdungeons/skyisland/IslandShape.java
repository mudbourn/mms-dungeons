package info.mudbourn.mmsdungeons.skyisland;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.XoroshiroRandomSource;

public final class IslandShape {

    public record Waterfall(int axisX, int axisZ, int last, int waterY) {
    }

    public record Cloud(double x, double z, double radius) {
    }

    public static final int TOP = 201;
    public static final int RADIUS = 62;
    public static final int REACH = 88;
    public static final int FLOOR = 63;
    public static final int CEILING = 215;
    public static final int RING_Y = 189;
    public static final int SOIL = 3;

    private static final int FLAT = 6;
    private static final int BLEND = 8;
    private static final int HILL = 3;
    private static final int CONE = 36;
    private static final int LIP = 4;
    private static final int CLOUDS = 72;
    private static final double RING_RADIUS = 68;
    private static final double GAP = Math.toRadians(28);
    private static final int[][] AXES = {{1, 0}, {0, 1}, {-1, 0}, {0, -1}};

    private final long seed;
    private final double phaseA;
    private final double phaseB;
    private final double phaseC;
    private final List<Waterfall> waterfalls = new ArrayList<>();
    private final List<Cloud> clouds = new ArrayList<>();

    public IslandShape(long seed) {
        this.seed = seed;

        RandomSource random = new XoroshiroRandomSource(seed);

        this.phaseA = random.nextDouble() * Math.PI * 2;

        this.phaseB = random.nextDouble() * Math.PI * 2;

        this.phaseC = random.nextDouble() * Math.PI * 2;

        int skipped = random.nextInt(4);

        boolean fourth = random.nextBoolean();

        List<Double> gaps = new ArrayList<>();

        for (int axis = 0; axis < AXES.length; axis++) {
            if (axis == skipped && !fourth) {
                continue;
            }

            int axisX = AXES[axis][0];

            int axisZ = AXES[axis][1];

            int last = Mth.floor(edge(axisX * RADIUS, axisZ * RADIUS));

            int waterY = surface(axisX * last, axisZ * last) - 1;

            waterfalls.add(new Waterfall(axisX, axisZ, last, waterY));

            gaps.add(Math.atan2(axisZ, axisX));
        }

        for (int i = 0; i < CLOUDS; i++) {
            double angle = (i + random.nextDouble() * 0.6) * Math.PI * 2 / CLOUDS;

            if (gaps.stream().anyMatch(gap -> angular(angle, gap) < GAP)) {
                continue;
            }

            double ring = RING_RADIUS - 4 + random.nextDouble() * 8;

            clouds.add(new Cloud(Math.cos(angle) * ring, Math.sin(angle) * ring, 4 + random.nextDouble() * 3));
        }
    }

    public List<Waterfall> waterfalls() {
        return waterfalls;
    }

    public List<Cloud> clouds() {
        return clouds;
    }

    public double edge(int dx, int dz) {
        double angle = Math.atan2(dz, dx);

        return RADIUS
            + 5 * Math.sin(3 * angle + phaseA)
            + 3 * Math.sin(5 * angle + phaseB)
            + 2 * Math.sin(9 * angle + phaseC);
    }

    public int surface(int dx, int dz) {
        double distance = Math.sqrt((double) dx * dx + (double) dz * dz);

        double blend = Mth.clamp((distance - FLAT) / BLEND, 0.0, 1.0);

        double smooth = blend * blend * (3 - 2 * blend);

        return TOP + (int) Math.round(smooth * HILL * noise(dx / 20.0, dz / 20.0, 1));
    }

    public int bottom(int dx, int dz) {
        double distance = Math.sqrt((double) dx * dx + (double) dz * dz);

        double t = Math.min(1.0, distance / edge(dx, dz));

        int bottom = (int) Math.round(surface(dx, dz) - LIP - (1 - t) * CONE + 4 * noise(dx / 7.0, dz / 7.0, 2));

        return Math.min(bottom, surface(dx, dz) - 2);
    }

    public boolean inside(int dx, int dz) {
        return Math.sqrt((double) dx * dx + (double) dz * dz) <= edge(dx, dz);
    }

    public double soil(int dx, int y, int dz) {
        return noise(dx / 5.0 + y / 7.0, dz / 5.0 - y / 7.0, 3);
    }

    public double shade(int dx, int y, int dz) {
        return noise(dx / 3.0 + y, dz / 3.0 - y, 4);
    }

    private static double angular(double a, double b) {
        double difference = Math.abs(a - b) % (Math.PI * 2);

        return Math.min(difference, Math.PI * 2 - difference);
    }

    private double noise(double x, double z, int salt) {
        int x0 = Mth.floor(x);

        int z0 = Mth.floor(z);

        double fx = x - x0;

        double fz = z - z0;

        double sx = fx * fx * (3 - 2 * fx);

        double sz = fz * fz * (3 - 2 * fz);

        double top = Mth.lerp(sx, lattice(x0, z0, salt), lattice(x0 + 1, z0, salt));

        double bottom = Mth.lerp(sx, lattice(x0, z0 + 1, salt), lattice(x0 + 1, z0 + 1, salt));

        return Mth.lerp(sz, top, bottom);
    }

    private double lattice(int x, int z, int salt) {
        long hash = seed + salt * 0x9E3779B97F4A7C15L + x * 0x632BE59BD9B4E019L + z * 0xC2B2AE3D27D4EB4FL;

        hash = (hash ^ (hash >>> 33)) * 0xFF51AFD7ED558CCDL;

        hash = (hash ^ (hash >>> 33)) * 0xC4CEB9FE1A85EC53L;

        hash ^= hash >>> 33;

        return (hash >>> 11) / (double) (1L << 53) * 2 - 1;
    }
}
