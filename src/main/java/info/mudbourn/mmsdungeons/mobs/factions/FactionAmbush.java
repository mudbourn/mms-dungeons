package info.mudbourn.mmsdungeons.mobs.factions;

import info.mudbourn.mmsdungeons.mobs.factions.entity.FactionMember;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

// A killed martyr's warband, spawned around its killer out of sight, behind cover, and already hunting the killer.
public final class FactionAmbush {

    private static final double MIN_DISTANCE = 10.0;
    private static final double MAX_DISTANCE = 32.0;
    private static final double MIN_ANGLE = Math.toRadians(80.0);
    private static final double MAX_ANGLE = Math.PI;
    private static final int HEIGHT_RANGE = 3;
    private static final int WINDOW_TICKS = 100;
    private static final int ATTEMPTS_PER_TICK = 8;
    private static final double SPOT_SPACING_SQUARED = 2.0 * 2.0;
    private static final double FEET_HEIGHT = 0.1;
    private static final double EYE_HEIGHT = 1.62;

    private enum Sight {
        CLEAR,
        BLOCKED,
        UNLOADED
    }

    private static final class Pending {

        private final UUID player;
        private final ServerLevel level;
        private final Faction faction;
        private final int size;
        private final long deadline;
        private final List<BlockPos> spots = new ArrayList<>();

        private Pending(ServerPlayer player, ServerLevel level, Faction faction, int size, long deadline) {
            this.player = player.getUUID();
            this.level = level;
            this.faction = faction;
            this.size = size;
            this.deadline = deadline;
        }
    }

    private static final List<Pending> PENDING = new ArrayList<>();

    private FactionAmbush() {
    }

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(FactionAmbush::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> PENDING.clear());
    }

    // Starts hunting hidden spots for the faction's warband around a player who killed its martyr.
    public static void begin(ServerPlayer player, Faction faction) {
        if (!(player.level() instanceof ServerLevel level)) {
            return;
        }
        int size = faction.minGroup() + level.getRandom().nextInt(faction.maxGroup() - faction.minGroup() + 1);
        PENDING.add(new Pending(player, level, faction, size, level.getGameTime() + WINDOW_TICKS));
    }

    private static void tick(MinecraftServer server) {
        if (PENDING.isEmpty()) {
            return;
        }
        Iterator<Pending> iterator = PENDING.iterator();
        while (iterator.hasNext()) {
            Pending pending = iterator.next();
            ServerPlayer player = server.getPlayerList().getPlayer(pending.player);
            if (player == null || !player.isAlive() || player.level() != pending.level) {
                iterator.remove();
                continue;
            }
            for (int attempt = 0; attempt < ATTEMPTS_PER_TICK && pending.spots.size() < pending.size; attempt++) {
                BlockPos spot = candidate(pending.level, player, pending.level.getRandom());
                if (spot != null && hidden(pending.level, player, spot) && apart(pending, spot)) {
                    pending.spots.add(spot);
                }
            }
            if (pending.spots.size() >= pending.size || pending.level.getGameTime() >= pending.deadline) {
                iterator.remove();
                spawn(pending, player);
            }
        }
    }

    // A standable spot 10 to 32 blocks from the player and more than 80 degrees off the way they face, or null.
    private static @Nullable BlockPos candidate(ServerLevel level, ServerPlayer player, RandomSource random) {
        double angle = MIN_ANGLE + random.nextDouble() * (MAX_ANGLE - MIN_ANGLE);
        double turn = random.nextBoolean() ? angle : -angle;
        double facing = Math.toRadians(player.getYRot());
        double distance = MIN_DISTANCE + random.nextDouble() * (MAX_DISTANCE - MIN_DISTANCE);
        double heading = facing + turn;
        int x = (int) Math.floor(player.getX() - Math.sin(heading) * distance);
        int z = (int) Math.floor(player.getZ() + Math.cos(heading) * distance);
        int y = player.blockPosition().getY();
        for (int dy = HEIGHT_RANGE; dy >= -HEIGHT_RANGE; dy--) {
            BlockPos feet = new BlockPos(x, y + dy, z);
            if (FactionSpawns.standable(level, feet)) {
                return feet;
            }
        }
        return null;
    }

    private static boolean apart(Pending pending, BlockPos spot) {
        for (BlockPos taken : pending.spots) {
            if (taken.distSqr(spot) < SPOT_SPACING_SQUARED) {
                return false;
            }
        }
        return true;
    }

    // Whether blocks the player cannot see through cover both the feet and the eyes of someone standing at the spot.
    private static boolean hidden(ServerLevel level, ServerPlayer player, BlockPos spot) {
        Vec3 from = player.getEyePosition();
        Vec3 feet = new Vec3(spot.getX() + 0.5, spot.getY() + FEET_HEIGHT, spot.getZ() + 0.5);
        Vec3 eyes = new Vec3(spot.getX() + 0.5, spot.getY() + EYE_HEIGHT, spot.getZ() + 0.5);
        return sight(level, from, feet) == Sight.BLOCKED && sight(level, from, eyes) == Sight.BLOCKED;
    }

    // A visual-shape block ray, so glass and other see-through blocks are no cover. Every chunk the ray could cross must already be loaded.
    private static Sight sight(ServerLevel level, Vec3 from, Vec3 to) {
        if (!loaded(level, from, to)) {
            return Sight.UNLOADED;
        }
        ClipContext context = new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, CollisionContext.empty());
        return BlockGetter.traverseBlocks(from, to, context, (clip, pos) -> {
            BlockState state = FactionSpawns.stateNow(level, pos);
            if (state == null) {
                return Sight.UNLOADED;
            }
            VoxelShape shape = clip.getBlockShape(state, level, pos);
            return shape.clip(from, to, pos) != null ? Sight.BLOCKED : null;
        }, clip -> Sight.CLEAR);
    }

    private static boolean loaded(ServerLevel level, Vec3 from, Vec3 to) {
        int minX = SectionPos.blockToSectionCoord((int) Math.floor(Math.min(from.x, to.x)));
        int maxX = SectionPos.blockToSectionCoord((int) Math.floor(Math.max(from.x, to.x)));
        int minZ = SectionPos.blockToSectionCoord((int) Math.floor(Math.min(from.z, to.z)));
        int maxZ = SectionPos.blockToSectionCoord((int) Math.floor(Math.max(from.z, to.z)));
        for (int cx = minX; cx <= maxX; cx++) {
            for (int cz = minZ; cz <= maxZ; cz++) {
                if (level.getChunkSource().getChunkNow(cx, cz) == null) {
                    return false;
                }
            }
        }
        return true;
    }

    // Spawns the warband on the spots found: the first member leads, the rest follow it, and all hunt the player.
    private static void spawn(Pending pending, ServerPlayer player) {
        ServerLevel level = pending.level;
        EntityType<FactionMember> type = HumanFactions.typeOf(pending.faction);
        FactionSpawns.Crew crew = null;
        for (BlockPos spot : pending.spots) {
            FactionMember member = type.create(level, EntitySpawnReason.MOB_SUMMONED);
            if (member == null) {
                continue;
            }
            member.snapTo(Vec3.atBottomCenterOf(spot), level.getRandom().nextFloat() * 360.0f, 0.0f);
            SpawnGroupData data = member.finalizeSpawn(level, level.getCurrentDifficultyAt(spot), EntitySpawnReason.MOB_SUMMONED, crew == null ? new FactionSpawns.Founder() : crew);
            if (crew == null && data instanceof FactionSpawns.Crew founded) {
                crew = founded;
            }
            member.turnOn(player);
            level.addFreshEntityWithPassengers(member);
        }
    }
}
