package info.mudbourn.mmsdungeons.expedition;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.util.Util;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

final class RunPacks {

    private static final int PACK_SIZE = 4;
    private static final int FEWEST = 2;
    private static final int MOST_SOLO = 10;
    private static final int MOST_PAIR = 13;
    private static final int ODD_ONE_OUT = 3;
    private static final double SPACING_SQR = 4.0;
    private static final double SHALLOW = 0.75;
    private static final double DEEPENING = 0.5;
    private static final double BOSS_ROOM = 0.5;
    private static final int SHULKERS_PER_ROOM = 2;
    private static final Set<EntityType<?>> ELITE = Set.of(
        EntityTypes.WITHER_SKELETON,
        EntityTypes.WITCH
    );

    private final ExpeditionData.Run run;
    private final MobSets.Roster roster;
    private final BlockPos boss;
    private final RandomSource random;
    private final List<Spawn> spawns = new ArrayList<>();
    private int shulkers;

    private RunPacks(
        ExpeditionData.Run run,
        BlockPos boss,
        RandomSource random
    ) {
        this.run = run;
        this.roster = MobSets.roster(run);
        this.boss = boss;
        this.random = random;
    }

    static List<Spawn> plan(
        ExpeditionData.Run run,
        List<Marker> markers,
        BoundingBox entrance,
        BlockPos boss,
        RandomSource random
    ) {
        Map<BoundingBox, List<Marker>> rooms = new LinkedHashMap<>();

        for (Marker marker : markers) {
            if (!entrance.isInside(marker.pos())) {
                rooms.computeIfAbsent(
                    marker.room(),
                    key -> new ArrayList<>()
                ).add(marker);
            }
        }

        List<BoundingBox> order = new ArrayList<>(rooms.keySet());
        order.sort(Comparator.comparingDouble(room -> distance(
            room,
            entrance
        )));

        double farthest = order.isEmpty() ? 1.0 : Math.max(
            1.0,
            distance(
                order.getLast(),
                entrance
            )
        );
        RunPacks packs = new RunPacks(
            run,
            boss,
            random
        );

        for (BoundingBox room : order) {
            packs.fill(
                room,
                rooms.get(room),
                distance(
                    room,
                    entrance
                ) / farthest
            );
        }

        return packs.spawns;
    }

    private static double distance(
        BoundingBox room,
        BoundingBox entrance
    ) {
        return Math.sqrt(room.getCenter().distSqr(entrance.getCenter()));
    }

    private void fill(
        BoundingBox room,
        List<Marker> markers,
        double depth
    ) {
        shulkers = 0;

        Map<Kind, List<Marker>> kinds = new EnumMap<>(Kind.class);

        for (Marker marker : markers) {
            kinds.computeIfAbsent(
                Kind.of(marker.filed()),
                key -> new ArrayList<>()
            ).add(marker);
        }

        Map<Kind, Integer> counts = new EnumMap<>(Kind.class);

        kinds.forEach((kind, places) -> counts.put(
            kind,
            count(
                places.size(),
                depth,
                boss != null && room.isInside(boss)
            )
        ));
        thin(counts);

        kinds.forEach((kind, places) -> gather(
            kind,
            places,
            counts.get(kind),
            depth
        ));
    }

    private void thin(Map<Kind, Integer> counts) {
        int most = mostForGroup();
        int total = counts.values()
            .stream()
            .mapToInt(Integer::intValue)
            .sum();

        for (; total > most; total--) {
            Kind largest = Collections.max(
                counts.entrySet(),
                Map.Entry.comparingByValue()
            ).getKey();

            counts.merge(
                largest,
                -1,
                Integer::sum
            );
        }
    }

    private int count(
        int places,
        double depth,
        boolean bossRoom
    ) {
        Crowd crowd = Crowd.of(run.difficulty);
        double wanted = Math.sqrt(places)
            * crowd.factor()
            * (SHALLOW + DEEPENING * depth)
            * (bossRoom ? BOSS_ROOM : 1.0);

        return Math.min(
            places,
            Math.clamp(
                Math.round(wanted),
                FEWEST,
                crowd.most()
            )
        );
    }

    private int mostForGroup() {
        return switch (run.entered.size()) {
            case 0, 1 -> MOST_SOLO;
            case 2 -> MOST_PAIR;
            default -> Integer.MAX_VALUE;
        };
    }

    private void gather(
        Kind kind,
        List<Marker> places,
        int count,
        double depth
    ) {
        List<Marker> free = new ArrayList<>(places);
        List<Marker> anchors = new ArrayList<>();
        List<BlockPos> spare = new ArrayList<>();
        int packs = Math.ceilDiv(
            count,
            PACK_SIZE
        );

        for (int pack = 0; pack < packs; pack++) {
            Marker anchor = anchor(
                free,
                anchors
            );
            int size = count / packs + (pack < count % packs ? 1 : 0);

            anchors.add(anchor);

            spawnPack(
                kind,
                members(
                    free,
                    anchor,
                    size
                ),
                spare,
                depth
            );
        }

        free.forEach(marker -> spare.add(marker.pos()));
    }

    private Marker anchor(
        List<Marker> free,
        List<Marker> anchors
    ) {
        if (anchors.isEmpty()) {
            List<Marker> elite = free.stream()
                .filter(Marker::elite)
                .toList();

            return Util.getRandom(
                elite.isEmpty() ? free : elite,
                random
            );
        }

        return free.stream()
            .max(Comparator.comparingDouble(marker -> nearest(
                marker,
                anchors
            )))
            .orElseThrow();
    }

    private static List<Marker> members(
        List<Marker> free,
        Marker anchor,
        int size
    ) {
        List<Marker> members = new ArrayList<>(List.of(anchor));

        free.remove(anchor);
        free.sort(Comparator.comparingDouble(marker -> marker.pos().distSqr(anchor.pos())));

        while (members.size() < size) {
            Marker next = free.stream()
                .filter(marker -> nearest(
                    marker,
                    members
                ) >= SPACING_SQR)
                .findFirst()
                .orElseGet(free::getFirst);

            free.remove(next);
            members.add(next);
        }

        return members;
    }

    private static double nearest(
        Marker marker,
        List<Marker> others
    ) {
        return others.stream()
            .mapToDouble(other -> other.pos().distSqr(marker.pos()))
            .min()
            .orElse(Double.MAX_VALUE);
    }

    private void spawnPack(
        Kind kind,
        List<Marker> members,
        List<BlockPos> spare,
        double depth
    ) {
        Marker anchor = members.getFirst();
        List<EntityType<?>> mains = roster == null ? List.of() : roster.tiers()
            .stream()
            .<EntityType<?>>map(tier -> Util.getRandom(
                tier,
                random
            ))
            .toList();

        for (Marker member : members) {
            boolean better = member == anchor && (anchor.elite() || random.nextDouble() < depth);

            spawns.add(new Spawn(
                types(
                    kind,
                    member,
                    mains,
                    better
                ),
                member.pos(),
                spare
            ));
        }
    }

    private List<EntityType<?>> types(
        Kind kind,
        Marker member,
        List<EntityType<?>> mains,
        boolean better
    ) {
        if (roster == null || kind == Kind.WATER) {
            return List.of(member.filed());
        }

        if (kind == Kind.FLYING) {
            return List.of(roster.flying());
        }

        int tier = roster.tier(
            better,
            random
        );
        List<EntityType<?>> types = new ArrayList<>();

        types.add(random.nextInt(ODD_ONE_OUT) > 0 ? mains.get(tier) : roster.pick(
            tier,
            random
        ));

        for (int lower = tier - 1; lower >= 0; lower--) {
            types.add(mains.get(lower));
        }

        if (types.contains(EntityTypes.SHULKER) && ++shulkers > SHULKERS_PER_ROOM) {
            types.remove(EntityTypes.SHULKER);
        }

        return types;
    }

    record Marker(
        BlockPos pos,
        BoundingBox room,
        EntityType<?> filed
    ) {

        private boolean elite() {
            return ELITE.contains(filed);
        }
    }

    record Spawn(
        List<EntityType<?>> types,
        BlockPos pos,
        List<BlockPos> spare
    ) {
    }

    private enum Kind {
        GROUND,
        FLYING,
        WATER;

        private static Kind of(EntityType<?> filed) {
            if (filed == EntityTypes.DROWNED) {
                return WATER;
            }

            return filed == EntityTypes.PHANTOM || filed == EntityTypes.VEX ? FLYING : GROUND;
        }
    }

    private record Crowd(
        double factor,
        int most
    ) {

        private static Crowd of(String difficulty) {
            return switch (difficulty) {
                case Difficulties.NORMAL -> new Crowd(
                    0.9,
                    9
                );
                case Difficulties.HARD -> new Crowd(
                    1.1,
                    11
                );
                case Difficulties.EXTREME -> new Crowd(
                    1.3,
                    13
                );
                case Difficulties.INSANE -> new Crowd(
                    1.6,
                    16
                );
                default -> new Crowd(
                    0.75,
                    8
                );
            };
        }
    }
}
