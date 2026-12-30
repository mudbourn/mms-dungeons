package info.mudbourn.mmsdungeons.dungeon;

import com.mojang.serialization.MapCodec;
import info.mudbourn.mmsdungeons.MmsDungeons;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Interval;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.DfRewriteRule;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;

public record RegionPasses() implements DensityFunction {

    public static final MapCodec<RegionPasses> CODEC = MapCodec.unit(new RegionPasses());
    private static final float FAR = 16.0F;
    private static final int CELL = 208;
    private static final int JITTER = 32;
    private static final int UPPER_GALLERY = -1;
    private static final int LOWER_GALLERY = RegionFloor.COUNT;
    private static final int DESCENT_POINTS = 25;
    private static final int LINK_POINTS = 24;
    private static final double HALF_DROP = 27.0;
    private static final double HALF_RUN = 46.0;
    private static final double BEND = 15.0;
    private static final double THROAT = 6.0;
    private static final double MOUTH = 8.0;
    private static final double SQUASH = 1.4;
    private static final double GALLERY_ARC = 8.0;
    private static final double SWEEP = 90.0;
    private static final double MARGIN = 32.0;
    private static final double TAU = Math.PI * 2.0;
    private static final Map<Key, Route> ROUTES = new ConcurrentHashMap<>();

    private static volatile Long seed;

    private record Key(
        int floor,
        int cellX,
        int cellZ
    ) {

        Key at(
            int otherFloor,
            int stepX,
            int stepZ
        ) {
            return new Key(
                otherFloor,
                cellX + stepX,
                cellZ + stepZ
            );
        }
    }

    private record Descent(
        double centerX,
        double centerY,
        double centerZ,
        double alongX,
        double alongZ,
        double bend,
        double swell
    ) {

        End top() {
            return new End(
                x(-1.0),
                y(-1.0),
                z(-1.0),
                -alongX,
                -alongZ
            );
        }

        End bottom() {
            return new End(
                x(1.0),
                y(1.0),
                z(1.0),
                alongX,
                alongZ
            );
        }

        double x(double t) {
            return centerX + alongX * t * HALF_RUN - alongZ * across(t);
        }

        double y(double t) {
            return centerY - t * HALF_DROP;
        }

        double z(double t) {
            return centerZ + alongZ * t * HALF_RUN + alongX * across(t);
        }

        double radius(double t) {
            return THROAT + MOUTH * t * t * t * t + Math.sin(t * 9.0 + swell);
        }

        private double across(double t) {
            return BEND * Math.sin(t * 4.0 + bend);
        }
    }

    private record End(
        double x,
        double y,
        double z,
        double outX,
        double outZ
    ) {
    }

    private record Route(Leg[] legs, Box box) {
    }

    private record Leg(
        double x,
        double y,
        double z,
        double stepX,
        double stepY,
        double stepZ,
        double length,
        double radius,
        double growth
    ) {

        double distance(
            int atX,
            int atY,
            int atZ
        ) {
            double fromX = atX - x;
            double fromY = atY - y;
            double fromZ = atZ - z;
            double t = Math.clamp(
                (fromX * stepX + fromY * stepY + fromZ * stepZ) / length,
                0.0,
                1.0
            );
            double offX = fromX - t * stepX;
            double offY = (fromY - t * stepY) * SQUASH;
            double offZ = fromZ - t * stepZ;
            return Math.sqrt(offX * offX + offY * offY + offZ * offZ) - radius - t * growth;
        }

        double aside(int atX, int atZ) {
            double fromX = atX - x;
            double fromZ = atZ - z;
            double run = stepX * stepX + stepZ * stepZ;
            double t = run == 0.0 ? 0.0 : Math.clamp(
                (fromX * stepX + fromZ * stepZ) / run,
                0.0,
                1.0
            );
            double offX = fromX - t * stepX;
            double offZ = fromZ - t * stepZ;
            return offX * offX + offZ * offZ;
        }

        double widest() {
            return radius + Math.max(0.0, growth);
        }
    }

    private static final class Path {

        private final double[] x;
        private final double[] y;
        private final double[] z;
        private final double[] radius;
        private int size;

        private Path(int points) {
            x = new double[points];
            y = new double[points];
            z = new double[points];
            radius = new double[points];
        }

        private void add(
            double pointX,
            double pointY,
            double pointZ,
            double pointRadius
        ) {
            x[size] = pointX;
            y[size] = pointY;
            z[size] = pointZ;
            radius[size] = pointRadius;
            size++;
        }

        private void sweep(
            End from,
            End to,
            double arc
        ) {
            for (int i = 1; i <= LINK_POINTS; i++) {
                double t = (double) i / LINK_POINTS;
                double rest = 1.0 - t;
                double near = rest * rest * (1.0 + 2.0 * t);
                double far = t * t * (3.0 - 2.0 * t);
                double leave = SWEEP * t * rest * rest;
                double arrive = SWEEP * t * t * rest;
                add(
                    from.x * near + to.x * far + from.outX * leave + to.outX * arrive,
                    from.y * rest + to.y * t + Math.sin(t * Math.PI) * arc,
                    from.z * near + to.z * far + from.outZ * leave + to.outZ * arrive,
                    THROAT + Math.sin(t * 17.0 + from.x)
                );
            }
        }

        private Route route() {
            Leg[] legs = new Leg[x.length - 1];
            for (int i = 0; i < legs.length; i++) {
                double stepX = x[i + 1] - x[i];
                double stepY = y[i + 1] - y[i];
                double stepZ = z[i + 1] - z[i];
                legs[i] = new Leg(
                    x[i],
                    y[i],
                    z[i],
                    stepX,
                    stepY,
                    stepZ,
                    stepX * stepX + stepY * stepY + stepZ * stepZ,
                    radius[i],
                    radius[i + 1] - radius[i]
                );
            }

            return new Route(
                legs,
                Box.around(
                    x,
                    y,
                    z
                )
            );
        }
    }

    private record Box(
        double minX,
        double minY,
        double minZ,
        double maxX,
        double maxY,
        double maxZ
    ) {

        static Box around(
            double[] x,
            double[] y,
            double[] z
        ) {
            return new Box(
                Arrays.stream(x).min().orElseThrow() - MARGIN,
                Arrays.stream(y).min().orElseThrow() - MARGIN,
                Arrays.stream(z).min().orElseThrow() - MARGIN,
                Arrays.stream(x).max().orElseThrow() + MARGIN,
                Arrays.stream(y).max().orElseThrow() + MARGIN,
                Arrays.stream(z).max().orElseThrow() + MARGIN
            );
        }

        boolean covers(int x, int z) {
            return x >= minX && x <= maxX && z >= minZ && z <= maxZ;
        }
    }

    public static void register() {
        Registry.register(
            BuiltInRegistries.DENSITY_FUNCTION_TYPE,
            MmsDungeons.id("region_passes"),
            CODEC
        );
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            ServerLevel level = server.getLevel(DungeonDimension.LEVEL);
            reset();
            seed = level == null ? null : level.getSeed();
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> seed = null);
    }

    public static void reset() {
        ROUTES.clear();
    }

    @Override
    public DensitySampler compileSampler(CompileContext context) {
        return new Sampler();
    }

    @Override
    public DensityFunction rewriteChildren(DfRewriteRule rule) {
        return this;
    }

    @Override
    public Interval range() {
        return Interval.INFINITE;
    }

    @Override
    public int domainAxes() {
        return ALL_AXES;
    }

    @Override
    public MapCodec<? extends DensityFunction> codec() {
        return CODEC;
    }

    // Layout of the routes //

        private static List<Route> near(
            int minX,
            int minZ,
            int maxX,
            int maxZ
        ) {
            Long worldSeed = seed;
            if (worldSeed == null) {
                return List.of();
            }

            List<Route> found = new ArrayList<>();
            for (int floor = UPPER_GALLERY; floor <= LOWER_GALLERY; floor++) {
                int shift = shift(floor);
                int cellX = Math.floorDiv(minX + shift, CELL);
                int cellZ = Math.floorDiv(minZ + shift, CELL);
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        Key key = new Key(
                            floor,
                            cellX + dx,
                            cellZ + dz
                        );
                        Route route = ROUTES.computeIfAbsent(key, missing -> route(missing, worldSeed));
                        Box box = route.box;
                        if (maxX >= box.minX && minX <= box.maxX && maxZ >= box.minZ && minZ <= box.maxZ) {
                            found.add(route);
                        }
                    }
                }
            }
            return found;
        }

        private static Route route(Key key, long worldSeed) {
            if (key.floor == UPPER_GALLERY) {
                return gallery(
                    descent(key.at(0, 0, 0), worldSeed).top(),
                    descent(key.at(0, 1, 0), worldSeed).top()
                );
            }

            if (key.floor == LOWER_GALLERY) {
                int last = RegionFloor.COUNT - 1;
                return gallery(
                    descent(key.at(last, 0, 0), worldSeed).bottom(),
                    descent(key.at(last, 0, 1), worldSeed).bottom()
                );
            }

            boolean linked = key.floor < RegionFloor.COUNT - 1;
            Path path = new Path(linked ? DESCENT_POINTS + LINK_POINTS : DESCENT_POINTS);
            Descent descent = descent(key, worldSeed);
            for (int i = 0; i < DESCENT_POINTS; i++) {
                double t = 2.0 * i / (DESCENT_POINTS - 1) - 1.0;
                path.add(
                    descent.x(t),
                    descent.y(t),
                    descent.z(t),
                    descent.radius(t)
                );
            }

            if (linked) {
                path.sweep(
                    descent.bottom(),
                    descent(key.at(key.floor + 1, 0, 0), worldSeed).top(),
                    0.0
                );
            }
            return path.route();
        }

        private static Route gallery(End from, End to) {
            Path path = new Path(LINK_POINTS + 1);
            path.add(
                from.x,
                from.y,
                from.z,
                THROAT
            );
            path.sweep(
                from,
                to,
                GALLERY_ARC
            );
            return path.route();
        }

        private static Descent descent(Key key, long worldSeed) {
            long layout = key.floor == 0 ? worldSeed : DungeonGeneration.layoutSeed(worldSeed);
            long hash = SeedMix.mix(layout ^ key.cellX * 341873128712L ^ key.cellZ * 132897987541L ^ key.floor * 42317861L);
            double heading = phase(hash, 2) * TAU;
            return new Descent(
                (key.cellX + 0.5) * CELL - shift(key.floor) + (phase(hash, 0) * 2.0 - 1.0) * JITTER,
                RegionFloor.height(key.floor),
                (key.cellZ + 0.5) * CELL - shift(key.floor) + (phase(hash, 1) * 2.0 - 1.0) * JITTER,
                Math.cos(heading),
                Math.sin(heading),
                phase(hash, 3) * TAU,
                phase(hash, 4) * TAU
            );
        }

        private static int shift(int floor) {
            return Math.clamp(floor, 0, RegionFloor.COUNT - 1) * CELL / RegionFloor.COUNT;
        }

        private static double phase(long hash, int slot) {
            return ((hash >>> (slot * 10)) & 1023L) / 1023.0;
        }
    // END Layout of the routes //

    // Distance to a route //

        private static void carve(
            Leg leg,
            DensityBuffer buffer,
            DensityVolume volume,
            int ix,
            int iz
        ) {
            int x = volume.blockX(ix);
            int z = volume.blockZ(iz);
            double reach = FAR + leg.widest();
            double left = reach * reach - leg.aside(x, z);
            if (left <= 0.0) {
                return;
            }

            double tall = Math.sqrt(left) / SQUASH;
            double low = Math.min(leg.y, leg.y + leg.stepY) - tall;
            double high = Math.max(leg.y, leg.y + leg.stepY) + tall;
            int first = Math.max(0, (int) Math.ceil((low - volume.minBlockY()) / volume.stepBlockY()));
            int last = Math.min(volume.sizeY() - 1, (int) Math.floor((high - volume.minBlockY()) / volume.stepBlockY()));
            for (int iy = first; iy <= last; iy++) {
                int index = volume.indexUnchecked(
                    ix,
                    iy,
                    iz
                );
                float distance = (float) leg.distance(
                    x,
                    volume.blockY(iy),
                    z
                );
                if (distance < buffer.get(index)) {
                    buffer.set(index, distance);
                }
            }
        }
    // END Distance to a route //

    private record Sampler() implements DensitySampler {

        @Override
        public void sampleVolume(
            SamplerContext context,
            DensityBuffer buffer,
            DensityVolume volume
        ) {
            int lastX = volume.blockX(volume.sizeX() - 1);
            int lastZ = volume.blockZ(volume.sizeZ() - 1);
            List<Route> routes = near(
                volume.blockX(0),
                volume.blockZ(0),
                lastX,
                lastZ
            );
            buffer.fill(FAR);
            for (Route route : routes) {
                for (int iz = 0; iz < volume.sizeZ(); iz++) {
                    for (int ix = 0; ix < volume.sizeX(); ix++) {
                        if (!route.box.covers(volume.blockX(ix), volume.blockZ(iz))) {
                            continue;
                        }

                        for (Leg leg : route.legs) {
                            carve(
                                leg,
                                buffer,
                                volume,
                                ix,
                                iz
                            );
                        }
                    }
                }
            }
        }

        @Override
        public float sampleValue(
            SamplerContext context,
            int x,
            int y,
            int z
        ) {
            double best = FAR;
            for (Route route : near(
                x,
                z,
                x,
                z
            )) {
                for (Leg leg : route.legs) {
                    best = Math.min(best, leg.distance(
                        x,
                        y,
                        z
                    ));
                }
            }
            return (float) best;
        }
    }
}
