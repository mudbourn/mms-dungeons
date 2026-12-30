package info.mudbourn.mmsdungeons.dungeon;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class NearSpawns {

    private static final int INTERVAL_TICKS = 40;
    private static final int ATTEMPTS = 6;
    private static final int MIN_DISTANCE = 12;
    private static final int MAX_DISTANCE = 28;
    private static final int VERTICAL_RANGE = 12;
    private static final int SEARCH_LIMIT = 6000;
    private static final double CAP_RADIUS = 40.0;
    private static final int BASE_CAP = 7;
    private static final int CAVE_DIVISOR = 2;
    private static final double GATHER_RADIUS = 96.0;
    private static final double WATCH_RADIUS = 64.0;
    private static final int ENDEMIC_CAP = 10;
    private static final int ENDEMIC_TYPE_CAP = 3;
    private static final int WATER_TRIES = 200;
    private static final Direction[] FLAT = {Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST};

    private NearSpawns() {
    }

    public static void register() {
        ServerTickEvents.END_LEVEL_TICK.register(NearSpawns::tick);
    }

    private static void tick(ServerLevel level) {
        if (!DungeonDimension.isDungeon(level) || level.getGameTime() % INTERVAL_TICKS != 0) {
            return;
        }
        if (level.getDifficulty() == Difficulty.PEACEFUL || !level.getGameRules().get(GameRules.SPAWN_MONSTERS)) {
            return;
        }
        if (level.getGameTime() / INTERVAL_TICKS % CAVE_DIVISOR != 0) {
            return;
        }
        for (ServerPlayer player : level.players()) {
            if (player.isSpectator()) {
                continue;
            }
            boolean crowded = localMonsters(level, player) >= capAt(player.getBlockY()) / CAVE_DIVISOR;
            boolean inAlexsCaves = AlexsCavesMobs.inBiome(
                level,
                player.blockPosition()
            );
            if (crowded && !inAlexsCaves) {
                continue;
            }
            List<BlockPos> spots = reachableSpots(level, player);
            if (inAlexsCaves) {
                spots.addAll(waterSpots(
                    level,
                    player.blockPosition(),
                    level.getRandom()
                ));
                spawnEndemic(
                    level,
                    player,
                    spots,
                    level.getRandom(),
                    crowded
                );
            } else if (!spots.isEmpty()) {
                gatherOne(
                    level,
                    player,
                    spots,
                    level.getRandom()
                );
                spawnOne(
                    level,
                    spots,
                    level.getRandom()
                );
            }
        }
    }

    private static int localMonsters(ServerLevel level, ServerPlayer player) {
        return level.getEntitiesOfClass(Monster.class, new AABB(player.blockPosition()).inflate(CAP_RADIUS)).size();
    }

    private static int capAt(int y) {
        return Math.round(BASE_CAP * DepthSpawns.multiplier(y));
    }

    private static List<BlockPos> reachableSpots(ServerLevel level, ServerPlayer player) {
        List<BlockPos> spots = new ArrayList<>();
        BlockPos start = standingStart(level, player.blockPosition());
        if (start == null) {
            return spots;
        }
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        seen.add(start);
        queue.add(start);
        while (!queue.isEmpty() && seen.size() < SEARCH_LIMIT) {
            BlockPos pos = queue.poll();
            if (pos.distSqr(start) >= (double) MIN_DISTANCE * MIN_DISTANCE && roomy(level, pos)) {
                spots.add(pos);
            }
            for (Direction direction : FLAT) {
                for (int dy = -1; dy <= 1; dy++) {
                    BlockPos next = pos.relative(direction).above(dy);
                    boolean inRange = Math.abs(next.getY() - start.getY()) <= VERTICAL_RANGE
                        && next.distSqr(start) <= (double) MAX_DISTANCE * MAX_DISTANCE;
                    if (inRange && !seen.contains(next) && canStep(level, pos, next, dy)) {
                        seen.add(next);
                        queue.add(next);
                    }
                }
            }
        }
        return spots;
    }

    private static BlockPos standingStart(ServerLevel level, BlockPos feet) {
        for (int i = 0; i < 4; i++) {
            if (standable(level, feet.below(i))) {
                return feet.below(i);
            }
        }
        return null;
    }

    private static boolean canStep(ServerLevel level, BlockPos from, BlockPos to, int dy) {
        if (!standable(level, to)) {
            return false;
        }
        if (dy > 0) {
            return open(level, from.above(2));
        }
        return dy == 0 || open(level, to.above(2));
    }

    private static boolean standable(ServerLevel level, BlockPos feet) {
        BlockPos floor = feet.below();
        if (!open(level, feet) || !open(level, feet.above())) {
            return false;
        }
        BlockState below = stateNow(level, floor);
        return below != null && below.isFaceSturdy(level, floor, Direction.UP);
    }

    private static boolean roomy(ServerLevel level, BlockPos feet) {
        if (!open(level, feet.above(2))) {
            return false;
        }
        for (Direction direction : FLAT) {
            BlockPos side = feet.relative(direction);
            if (standable(level, side) && open(level, side.above(2))) {
                return true;
            }
        }
        return false;
    }

    private static boolean open(ServerLevel level, BlockPos pos) {
        BlockState state = stateNow(level, pos);
        return state != null && state.getCollisionShape(level, pos).isEmpty() && state.getFluidState().isEmpty();
    }

    private static @Nullable BlockState stateNow(ServerLevel level, BlockPos pos) {
        LevelChunk chunk = level.getChunkSource().getChunkNow(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ()));
        return chunk == null ? null : chunk.getBlockState(pos);
    }

    private static boolean watched(ServerLevel level, BlockPos spot) {
        Vec3 feet = Vec3.atBottomCenterOf(spot);
        for (ServerPlayer player : level.players()) {
            if (player.isSpectator() || player.position().distanceToSqr(feet) > WATCH_RADIUS * WATCH_RADIUS) {
                continue;
            }
            if (sees(level, player, feet.add(0.0, 0.5, 0.0)) || sees(level, player, feet.add(0.0, 1.5, 0.0))) {
                return true;
            }
        }
        return false;
    }

    private static boolean sees(ServerLevel level, ServerPlayer player, Vec3 target) {
        ClipContext clip = new ClipContext(player.getEyePosition(), target, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player);
        return level.clip(clip).getType() == HitResult.Type.MISS;
    }

    private static void gatherOne(ServerLevel level, ServerPlayer player, List<BlockPos> spots, RandomSource random) {
        AABB area = new AABB(player.blockPosition()).inflate(GATHER_RADIUS);
        for (Monster monster : level.getEntitiesOfClass(Monster.class, area, monster -> movable(level, player, monster))) {
            for (int attempt = 0; attempt < ATTEMPTS; attempt++) {
                BlockPos spot = spots.get(random.nextInt(spots.size()));
                if (AlexsCavesMobs.inBiome(
                    level,
                    spot
                )) {
                    continue;
                }
                Vec3 target = Vec3.atBottomCenterOf(spot);
                if (!watched(level, spot) && level.noCollision(monster, monster.getBoundingBox().move(target.subtract(monster.position())))) {
                    monster.teleportTo(target.x, target.y, target.z);
                    monster.getNavigation().stop();
                    return;
                }
            }
        }
    }

    private static boolean movable(ServerLevel level, ServerPlayer player, Monster monster) {
        if (!monster.isAlive() || monster.isPersistenceRequired() || !monster.removeWhenFarAway(0.0)) {
            return false;
        }
        if (monster.isPassenger() || monster.isVehicle() || monster.isLeashed() || monster.getTarget() != null) {
            return false;
        }
        return monster.distanceTo(player) > CAP_RADIUS && !watched(level, monster.blockPosition());
    }

    private static List<BlockPos> waterSpots(
        ServerLevel level,
        BlockPos center,
        RandomSource random
    ) {
        List<BlockPos> spots = new ArrayList<>();

        for (int attempt = 0; attempt < WATER_TRIES; attempt++) {
            BlockPos pos = center.offset(
                random.nextIntBetweenInclusive(
                    -MAX_DISTANCE,
                    MAX_DISTANCE
                ),
                random.nextIntBetweenInclusive(
                    -VERTICAL_RANGE,
                    VERTICAL_RANGE
                ),
                random.nextIntBetweenInclusive(
                    -MAX_DISTANCE,
                    MAX_DISTANCE
                )
            );
            double distance = pos.distSqr(center);
            BlockState state = stateNow(
                level,
                pos
            );
            boolean inRange = distance >= MIN_DISTANCE * MIN_DISTANCE && distance <= MAX_DISTANCE * MAX_DISTANCE;

            if (inRange && state != null && !state.getFluidState().isEmpty()) {
                spots.add(pos);
            }
        }

        return spots;
    }

    private static void spawnEndemic(
        ServerLevel level,
        ServerPlayer player,
        List<BlockPos> spots,
        RandomSource random,
        boolean crowded
    ) {
        Map<EntityType<?>, Long> near = level.getEntitiesOfClass(
            Mob.class,
            new AABB(player.blockPosition()).inflate(CAP_RADIUS),
            mob -> AlexsCavesMobs.owns(mob.getType())
        )
            .stream()
            .collect(Collectors.groupingBy(
                Mob::getType,
                Collectors.counting()
            ));
        long counted = near.values()
            .stream()
            .mapToLong(count -> Math.min(count, ENDEMIC_TYPE_CAP))
            .sum();

        if (spots.isEmpty() || counted >= ENDEMIC_CAP) {
            return;
        }

        for (int attempt = 0; attempt < ATTEMPTS; attempt++) {
            BlockPos spot = spots.get(random.nextInt(spots.size()));

            if (!AlexsCavesMobs.inBiome(
                level,
                spot
            ) || watched(
                level,
                spot
            )) {
                continue;
            }

            List<EntityType<?>> endemic = endemicAt(
                level,
                spot,
                random,
                crowded
            );
            endemic.removeIf(type -> near.getOrDefault(
                type,
                0L
            ) >= ENDEMIC_TYPE_CAP);
            Collections.shuffle(
                endemic,
                new Random(random.nextLong())
            );

            for (EntityType<?> type : endemic) {
                if (spawnAt(
                    level,
                    spot,
                    random,
                    type
                )) {
                    return;
                }
            }
        }
    }

    private static List<EntityType<?>> endemicAt(
        ServerLevel level,
        BlockPos spot,
        RandomSource random,
        boolean crowded
    ) {
        List<EntityType<?>> picks = new ArrayList<>();

        for (MobCategory category : MobCategory.values()) {
            if (crowded && category == MobCategory.MONSTER) {
                continue;
            }

            mobsAt(
                level,
                spot,
                category
            )
                .getRandom(random)
                .map(SpawnerData::type)
                .filter(AlexsCavesMobs::owns)
                .ifPresent(picks::add);
        }

        return picks;
    }

    private static WeightedList<SpawnerData> mobsAt(
        ServerLevel level,
        BlockPos pos,
        MobCategory category
    ) {
        return level.getChunkSource().getGenerator().getMobsAt(
            level,
            level.structureManager(),
            category,
            pos
        );
    }

    private static void spawnOne(
        ServerLevel level,
        List<BlockPos> spots,
        RandomSource random
    ) {
        for (int attempt = 0; attempt < ATTEMPTS; attempt++) {
            BlockPos spot = spots.get(random.nextInt(spots.size()));

            if (watched(
                level,
                spot
            )) {
                continue;
            }

            Optional<SpawnerData> entry = mobsAt(
                level,
                spot,
                MobCategory.MONSTER
            ).getRandom(random);

            if (entry.isPresent() && spawnAt(
                level,
                spot,
                random,
                entry.get().type()
            )) {
                return;
            }
        }
    }

    private static boolean spawnAt(
        ServerLevel level,
        BlockPos pos,
        RandomSource random,
        EntityType<?> type
    ) {
        boolean allowed = SpawnPlacements.isSpawnPositionOk(
            type,
            level,
            pos
        ) && SpawnPlacements.checkSpawnRules(
            type,
            level,
            EntitySpawnReason.NATURAL,
            pos,
            random
        );

        if (!allowed || !(type.create(
            level,
            EntitySpawnReason.NATURAL
        ) instanceof Mob mob)) {
            return false;
        }

        mob.snapTo(
            Vec3.atBottomCenterOf(pos),
            random.nextFloat() * 360.0f,
            0.0f
        );

        if (!level.noCollision(mob) || !mob.checkSpawnRules(
            level,
            EntitySpawnReason.NATURAL
        ) || !mob.checkSpawnObstruction(level)) {
            mob.discard();
            return false;
        }

        mob.finalizeSpawn(
            level,
            level.getCurrentDifficultyAt(pos),
            EntitySpawnReason.NATURAL,
            null
        );
        level.addFreshEntityWithPassengers(mob);

        return true;
    }
}
