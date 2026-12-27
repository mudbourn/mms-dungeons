package info.mudbourn.mmsdungeons.dungeon;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.biome.MobSpawnSettings;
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
    private static final TagKey<Biome> ALEXS_CAVES = TagKey.create(Registries.BIOME, Identifier.fromNamespaceAndPath("alexscaves", "alexs_caves_biomes"));
    private static final String CAVE_CREATURE = "cave_creature";
    private static final int ENDEMIC_CAP = 10;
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
            if (localMonsters(level, player) >= capAt(player.getBlockY()) / CAVE_DIVISOR) {
                continue;
            }
            List<BlockPos> spots = reachableSpots(level, player);
            if (!spots.isEmpty() && inAlexsCaves(level, player.blockPosition())) {
                spawnEndemic(level, player, spots, level.getRandom());
            } else if (!spots.isEmpty()) {
                gatherOne(level, player, spots, level.getRandom());
                spawnOne(level, spots, level.getRandom(), MobCategory.MONSTER);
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
                if (inAlexsCaves(level, spot)) {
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

    private static boolean inAlexsCaves(ServerLevel level, BlockPos pos) {
        return level.getBiome(pos).is(ALEXS_CAVES);
    }

    private static void spawnEndemic(ServerLevel level, ServerPlayer player, List<BlockPos> spots, RandomSource random) {
        MobCategory category = caveCreature();
        if (category == null) {
            return;
        }
        AABB area = new AABB(player.blockPosition()).inflate(CAP_RADIUS);
        if (level.getEntitiesOfClass(Mob.class, area, mob -> mob.getType().getCategory() == category).size() >= ENDEMIC_CAP) {
            return;
        }
        List<BlockPos> local = spots.stream().filter(spot -> inAlexsCaves(level, spot)).toList();
        if (!local.isEmpty()) {
            spawnOne(level, local, random, random.nextBoolean() ? category : MobCategory.MONSTER);
        }
    }

    private static MobCategory caveCreature() {
        for (MobCategory category : MobCategory.values()) {
            if (category.getName().contains(CAVE_CREATURE)) {
                return category;
            }
        }
        return null;
    }

    private static void spawnOne(ServerLevel level, List<BlockPos> spots, RandomSource random, MobCategory category) {
        for (int attempt = 0; attempt < ATTEMPTS; attempt++) {
            BlockPos spot = spots.get(random.nextInt(spots.size()));
            if (!watched(level, spot) && spawnAt(level, spot, random, category)) {
                return;
            }
        }
    }

    private static boolean spawnAt(ServerLevel level, BlockPos pos, RandomSource random, MobCategory category) {
        Optional<MobSpawnSettings.SpawnerData> entry = level.getChunkSource().getGenerator()
            .getMobsAt(level, level.structureManager(), category, pos)
            .getRandom(random);
        if (entry.isEmpty()) {
            return false;
        }
        EntityType<?> type = entry.get().type();
        if (!SpawnPlacements.checkSpawnRules(type, level, EntitySpawnReason.NATURAL, pos, random)) {
            return false;
        }
        if (!(type.create(level, EntitySpawnReason.NATURAL) instanceof Mob mob)) {
            return false;
        }
        mob.snapTo(Vec3.atBottomCenterOf(pos), random.nextFloat() * 360.0f, 0.0f);
        if (!mob.checkSpawnRules(level, EntitySpawnReason.NATURAL) || !mob.checkSpawnObstruction(level)) {
            mob.discard();
            return false;
        }
        mob.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), EntitySpawnReason.NATURAL, null);
        level.addFreshEntityWithPassengers(mob);
        return true;
    }
}
