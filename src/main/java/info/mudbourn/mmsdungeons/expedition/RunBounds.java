package info.mudbourn.mmsdungeons.expedition;

import it.unimi.dsi.fastutil.longs.LongHeapPriorityQueue;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;

public final class RunBounds {

    private static final double JUMP = 4.0;
    private static final double SPOT_SPACING = 2.0;
    private static final double VOID_DROP = 3.0;
    private static final double REACH_STEP = 0.25;
    private static final int MOST_SPOTS = 8;
    private static final int WALL_TICKS = 10;
    private static final int RELAPSE_TICKS = 40;
    private static final int ARRIVAL_TICKS = 10;
    private static final int SEARCH_LIMIT = 200000;
    private static final int SEARCH_PER_TICK = 4000;
    private static final int SEARCH_AGAIN_TICKS = 10;
    private static final int MOST_DOUBTS = 2;

    private static final Direction[] WAYS = Direction.values();
    private static final Map<UUID, Trail> TRAILS = new HashMap<>();

    private RunBounds() {
    }

    static void clear() {
        TRAILS.clear();
    }

    // Watch //

        static void tick(ServerLevel level) {
            Set<UUID> watched = new HashSet<>();

            for (ServerPlayer player : List.copyOf(level.players())) {
                ExpeditionData.Run run = Expeditions.data().runOf(player.getUUID());

                if (run == null
                    || !run.ready
                    || run.rooms.isEmpty()
                    || !player.isAlive()
                    || player.isCreative()
                    || player.isSpectator()
                    || run.haunting.isGhost(player.getUUID())) {
                    continue;
                }

                watched.add(player.getUUID());

                watch(
                    level,
                    run,
                    player,
                    TRAILS.computeIfAbsent(
                        player.getUUID(),
                        id -> new Trail()
                    )
                );
            }

            TRAILS.keySet().retainAll(watched);
        }

        private static void watch(
            ServerLevel level,
            ExpeditionData.Run run,
            ServerPlayer player,
            Trail trail
        ) {
            trail.sinceRescue++;

            if (trail.arrives(player.position())) {
                return;
            }

            boolean lost = lost(
                level,
                run,
                player,
                trail
            );

            if (lost) {
                rescue(
                    level,
                    run,
                    player,
                    trail
                );

                return;
            }

            if (trail.search == null && trail.unsure == 0 && stands(
                level,
                player
            )) {
                trail.remember(player.position());
            }

            trail.last = player.position();
        }

        private static boolean lost(
            ServerLevel level,
            ExpeditionData.Run run,
            ServerPlayer player,
            Trail trail
        ) {
            BlockPos pos = player.blockPosition();

            if (!inRooms(
                run,
                pos
            )) {
                return true;
            }

            trail.inWall = player.isInWall() ? trail.inWall + 1 : 0;

            if (trail.inWall >= WALL_TICKS) {
                return true;
            }

            Vec3 safe = trail.safe(run);

            int top = top(
                level,
                pos
            );

            if (top <= level.getMinY() && player.getY() < safe.y - VOID_DROP) {
                return true;
            }

            BlockPos home = BlockPos.containing(safe);
            boolean jumped = trail.last != null && trail.last.distanceTo(player.position()) > JUMP;
            boolean onRoof = player.onGround() && pos.getY() >= top && home.getY() < top(
                level,
                home
            );

            if (trail.unsure > 0) {
                trail.unsure--;
            }

            if (jumped || trail.search == null) {
                if (!jumped && !onRoof && trail.unsure != 1) {
                    return false;
                }

                if (jumped) {
                    trail.doubts = 0;
                }

                trail.search = new Search(
                    pos,
                    home
                );
            }

            Side side = trail.search.step(
                level,
                run
            );

            if (side == Side.SEARCHING) {
                return false;
            }

            trail.doubts = side == Side.UNSURE && trail.search.left ? trail.doubts + 1 : 0;
            trail.unsure = side == Side.UNSURE ? SEARCH_AGAIN_TICKS : 0;
            trail.search = null;

            return side == Side.OUTSIDE || trail.doubts >= MOST_DOUBTS;
        }

        private static boolean stands(
            ServerLevel level,
            ServerPlayer player
        ) {
            return player.onGround()
                && !player.isInWall()
                && !player.isInLava()
                && level.noCollision(player);
        }

    // END //

    // Rooms //

        private static boolean inRooms(
            ExpeditionData.Run run,
            BlockPos pos
        ) {
            return run.rooms.stream().anyMatch(room -> room.isInside(pos));
        }

        private static LevelChunk chunk(
            ServerLevel level,
            BlockPos pos
        ) {
            return level.getChunkSource().getChunkNow(
                SectionPos.blockToSectionCoord(pos.getX()),
                SectionPos.blockToSectionCoord(pos.getZ())
            );
        }

        private static int top(
            ServerLevel level,
            BlockPos pos
        ) {
            LevelChunk chunk = chunk(
                level,
                pos
            );

            return chunk == null ? level.getMaxY() : chunk.getHeight(
                Heightmap.Types.MOTION_BLOCKING,
                pos.getX(),
                pos.getZ()
            ) + 1;
        }

        private static boolean swings(BlockState state) {
            return state.is(BlockTags.DOORS)
                || state.is(BlockTags.TRAPDOORS)
                || state.is(BlockTags.FENCE_GATES);
        }

        private static boolean opens(
            BlockGetter blocks,
            BlockPos from,
            BlockPos to,
            Direction way
        ) {
            BlockState here = blocks.getBlockState(from);
            BlockState next = blocks.getBlockState(to);

            if (swings(here) || swings(next)) {
                return !next.isCollisionShapeFullBlock(
                    blocks,
                    to
                );
            }

            return !Shapes.mergedFaceOccludes(
                here.getCollisionShape(
                    blocks,
                    from
                ),
                next.getCollisionShape(
                    blocks,
                    to
                ),
                way
            );
        }

    // END //

    // Rescue //

        private static void rescue(
            ServerLevel level,
            ExpeditionData.Run run,
            ServerPlayer player,
            Trail trail
        ) {
            if (trail.sinceRescue < RELAPSE_TICKS) {
                trail.spots.pollLast();
            }

            while (!trail.spots.isEmpty() && !level.noCollision(
                player,
                player.getBoundingBox().move(trail.spots.peekLast().subtract(player.position()))
            )) {
                trail.spots.pollLast();
            }

            Vec3 spot = trail.safe(run);

            player.stopRiding();

            player.resetFallDistance();

            player.teleport(new TeleportTransition(
                level,
                spot,
                Vec3.ZERO,
                player.getYRot(),
                player.getXRot(),
                TeleportTransition.DO_NOTHING
            ));

            player.sendOverlayMessage(Expeditions.text("brought_back"));

            trail.arrival = spot;
            trail.sinceRescue = 0;
            trail.inWall = 0;
            trail.unsure = 0;
            trail.doubts = 0;
            trail.search = null;
        }

    // END //

    // Throws //

        public static Vec3 thrown(
            Entity target,
            double x,
            double y,
            double z
        ) {
            Vec3 asked = new Vec3(
                x,
                y,
                z
            );

            if (!RunSpawns.inDungeon(target)) {
                return asked;
            }

            Vec3 above = reach(
                target,
                target.position(),
                new Vec3(
                    target.getX(),
                    y,
                    target.getZ()
                )
            );

            return reach(
                target,
                above,
                new Vec3(
                    x,
                    above.y,
                    z
                )
            );
        }

        private static Vec3 reach(
            Entity target,
            Vec3 from,
            Vec3 to
        ) {
            AABB body = target.getBoundingBox().move(from.subtract(target.position()));
            Vec3 way = to.subtract(from);
            ExpeditionData.Run run = Expeditions.data().runOf(target.getUUID());
            int steps = (int) Math.ceil(way.length() / REACH_STEP);
            Vec3 free = Vec3.ZERO;

            for (int step = 1; step <= steps; step++) {
                Vec3 next = way.scale((double) step / steps);

                boolean leaves = run != null && !inRooms(
                    run,
                    BlockPos.containing(from.add(next))
                );

                if (leaves || !target.level().noCollision(
                    target,
                    body.move(next)
                )) {
                    break;
                }

                free = next;
            }

            return from.add(free);
        }

    // END //

    private enum Side {
        SEARCHING,
        INSIDE,
        OUTSIDE,
        UNSURE
    }

    private static final class Search {

        private final BlockPos home;
        private final LongSet seen = new LongOpenHashSet();
        private final LongHeapPriorityQueue open = new LongHeapPriorityQueue((one, other) -> Integer.compare(
            away(one),
            away(other)
        ));
        private boolean unloaded;
        private boolean left;

        private Search(
            BlockPos from,
            BlockPos home
        ) {
            this.home = home;

            seen.add(from.asLong());
            open.enqueue(from.asLong());
        }

        private int away(long pos) {
            return Math.abs(BlockPos.getX(pos) - home.getX())
                + Math.abs(BlockPos.getY(pos) - home.getY())
                + Math.abs(BlockPos.getZ(pos) - home.getZ());
        }

        private Side step(
            ServerLevel level,
            ExpeditionData.Run run
        ) {
            BlockPos.MutableBlockPos here = new BlockPos.MutableBlockPos();
            BlockPos.MutableBlockPos next = new BlockPos.MutableBlockPos();

            for (int cell = 0; cell < SEARCH_PER_TICK; cell++) {
                if (open.isEmpty()) {
                    return unloaded ? Side.UNSURE : Side.OUTSIDE;
                }

                long pos = open.dequeueLong();

                if (away(pos) <= 1) {
                    return Side.INSIDE;
                }

                if (seen.size() > SEARCH_LIMIT) {
                    return left ? Side.OUTSIDE : Side.INSIDE;
                }

                if (!inRooms(
                    run,
                    here.set(pos)
                )) {
                    left = true;
                    continue;
                }

                for (Direction way : WAYS) {
                    next.setWithOffset(
                        here,
                        way
                    );

                    long key = next.asLong();

                    if (seen.contains(key)) {
                        continue;
                    }

                    if (chunk(
                        level,
                        here
                    ) == null || chunk(
                        level,
                        next
                    ) == null) {
                        unloaded = true;
                    } else if (opens(
                        level,
                        here,
                        next,
                        way
                    )) {
                        seen.add(key);
                        open.enqueue(key);
                    }
                }
            }

            return Side.SEARCHING;
        }
    }

    private static final class Trail {

        private final Deque<Vec3> spots = new ArrayDeque<>();
        private Vec3 last;
        private Vec3 arrival;
        private int inWall;
        private int unsure;
        private int doubts;
        private Search search;
        private int sinceRescue = RELAPSE_TICKS;

        private Vec3 safe(ExpeditionData.Run run) {
            Vec3 newest = spots.peekLast();

            return newest == null
                ? Vec3.atBottomCenterOf(ExpeditionPlots.origin(run.plot))
                : newest;
        }

        private boolean arrives(Vec3 position) {
            if (arrival == null) {
                return false;
            }

            if (arrival.distanceTo(position) > JUMP && sinceRescue < ARRIVAL_TICKS) {
                return true;
            }

            arrival = null;
            last = position;

            return false;
        }

        private void remember(Vec3 spot) {
            Vec3 newest = spots.peekLast();

            if (newest != null && newest.distanceTo(spot) < SPOT_SPACING) {
                return;
            }

            spots.addLast(spot);

            if (spots.size() > MOST_SPOTS) {
                spots.removeFirst();
            }
        }
    }
}
