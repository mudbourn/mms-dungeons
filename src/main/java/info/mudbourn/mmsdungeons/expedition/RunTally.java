package info.mudbourn.mmsdungeons.expedition;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

final class RunTally {

    private static final Codec<Map<String, Integer>> COUNTS = Codec.unboundedMap(
        Codec.STRING,
        Codec.INT
    );

    static final Codec<RunTally> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Codec.LONG.fieldOf("started").forGetter(tally -> tally.started),
        Codec.INT.fieldOf("downs").forGetter(tally -> tally.downs),
        Codec.INT.fieldOf("mobs").forGetter(tally -> tally.mobs),
        UUIDUtil.CODEC.listOf().fieldOf("mobs_left").forGetter(tally -> List.copyOf(tally.mobsLeft)),
        Codec.INT.fieldOf("rooms").forGetter(tally -> tally.rooms),
        BoundingBox.CODEC.listOf().fieldOf("rooms_left").forGetter(tally -> tally.roomsLeft),
        Codec.INT.fieldOf("chests").forGetter(tally -> tally.chests),
        BlockPos.CODEC.listOf().fieldOf("chests_left").forGetter(tally -> tally.chestsLeft),
        Codec.LONG.fieldOf("offered").forGetter(tally -> tally.offered),
        COUNTS.fieldOf("taken").forGetter(tally -> tally.taken),
        Codec.unboundedMap(
            UUIDUtil.STRING_CODEC,
            COUNTS
        ).fieldOf("carried").forGetter(tally -> tally.carried),
        Codec.STRING.listOf().fieldOf("names").forGetter(tally -> List.copyOf(tally.names)),
        Codec.BOOL.fieldOf("ranked").forGetter(tally -> tally.ranked),
        UUIDUtil.CODEC.listOf().fieldOf("credited").forGetter(tally -> List.copyOf(tally.credited))
    ).apply(
        instance,
        RunTally::new
    ));

    private final List<BoundingBox> roomsLeft = new ArrayList<>();
    private final List<BlockPos> chestsLeft = new ArrayList<>();
    private final Set<UUID> mobsLeft = new HashSet<>();
    private final Map<String, Integer> taken = new HashMap<>();
    private final Map<UUID, Map<String, Integer>> carried = new HashMap<>();
    private final Set<String> names = new LinkedHashSet<>();
    private final Set<UUID> credited = new LinkedHashSet<>();
    private final Set<UUID> down = new HashSet<>();
    private int downs;
    private int mobs;
    private int rooms;
    private int chests;
    private long offered;
    long started;
    boolean ranked;

    RunTally() {
    }

    private RunTally(
        long started,
        int downs,
        int mobs,
        List<UUID> mobsLeft,
        int rooms,
        List<BoundingBox> roomsLeft,
        int chests,
        List<BlockPos> chestsLeft,
        long offered,
        Map<String, Integer> taken,
        Map<UUID, Map<String, Integer>> carried,
        List<String> names,
        boolean ranked,
        List<UUID> credited
    ) {
        this.started = started;
        this.downs = downs;
        this.mobs = mobs;
        this.mobsLeft.addAll(mobsLeft);
        this.rooms = rooms;
        this.roomsLeft.addAll(roomsLeft);
        this.chests = chests;
        this.chestsLeft.addAll(chestsLeft);
        this.offered = offered;
        this.taken.putAll(taken);
        this.carried.putAll(carried);
        this.names.addAll(names);
        this.ranked = ranked;
        this.credited.addAll(credited);
    }

    // Dungeon //

        void addRooms(Collection<BoundingBox> boxes) {
            rooms += boxes.size();
            roomsLeft.addAll(boxes);
        }

        void addChest(BlockPos pos) {
            chests++;
            chestsLeft.add(pos.immutable());
        }

        void addMob(UUID mob) {
            mobs++;
            mobsLeft.add(mob);
        }

        void offer(long value) {
            offered += value;
        }

    // END //

    // Progress //

        void credit(Set<UUID> members) {
            credited.addAll(members);
        }

        List<UUID> credited() {
            return List.copyOf(credited);
        }

        List<BlockPos> chestsLeft() {
            return List.copyOf(chestsLeft);
        }

        boolean visit(BlockPos pos) {
            return roomsLeft.removeIf(room -> room.isInside(pos));
        }

        boolean loot(BlockPos pos) {
            return chestsLeft.remove(pos);
        }

        boolean kill(UUID mob) {
            return mobsLeft.remove(mob);
        }

        boolean convert(
            UUID before,
            UUID after
        ) {
            return mobsLeft.remove(before) && mobsLeft.add(after);
        }

        boolean setDown(
            UUID player,
            boolean isDown
        ) {
            if (!isDown) {
                down.remove(player);

                return false;
            }

            if (!down.add(player)) {
                return false;
            }

            downs++;

            return true;
        }

        void died(UUID player) {
            if (!down.remove(player)) {
                downs++;
            }
        }

    // END //

    // Items //

        void arrive(
            UUID player,
            String name,
            Map<String, Integer> items
        ) {
            names.add(name);

            Map<String, Integer> before = carried.remove(player);

            if (before != null) {
                before.forEach((item, count) -> taken.merge(
                    item,
                    count,
                    Integer::sum
                ));
            }

            items.forEach((item, count) -> taken.merge(
                item,
                -count,
                Integer::sum
            ));
        }

        void carry(
            UUID player,
            Map<String, Integer> items
        ) {
            carried.put(
                player,
                items
            );
        }

        private long haul() {
            Map<String, Integer> total = new HashMap<>(taken);

            carried.values().forEach(items -> items.forEach((item, count) -> total.merge(
                item,
                count,
                Integer::sum
            )));

            return Haul.value(total);
        }

    // END //

    RunResult result(
        long ended,
        int size,
        int party,
        int dead
    ) {
        return RunResult.grade(
            (int) Math.max(
                0,
                ended - started
            ),
            size,
            downs,
            new RunResult.Share(
                party - dead,
                party
            ),
            new RunResult.Share(
                rooms - roomsLeft.size(),
                rooms
            ),
            new RunResult.Share(
                mobs - mobsLeft.size(),
                mobs
            ),
            new RunResult.Share(
                chests - chestsLeft.size(),
                chests
            ),
            haul(),
            offered,
            List.copyOf(names)
        );
    }
}
