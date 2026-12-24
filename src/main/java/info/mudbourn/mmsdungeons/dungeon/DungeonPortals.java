package info.mudbourn.mmsdungeons.dungeon;

import info.mudbourn.mmsdungeons.MmsDungeons;
import info.mudbourn.mmsdungeons.expedition.ExpeditionMenu;
import info.mudbourn.mmsdungeons.expedition.Expeditions;
import info.mudbourn.mmsdungeons.guild.GuildPortals;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.SectionPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class DungeonPortals {

    private static final Logger LOG = LoggerFactory.getLogger(MmsDungeons.MOD_ID);

    private static final int ARRIVAL_SEARCH = 32;
    private static final int ARRIVAL_STEP = 4;
    private static final int ARRIVAL_CLEARANCE = 2;
    private static final int MAX_PORTAL_BLOCKS = 256;
    private static final int ROOF_Y = 157;
    private static final int ROOF_GAP = 2;
    private static final int MIN_HEADROOM = 5;
    private static final int SEARCH_TOP = ROOF_Y - ROOF_GAP - MIN_HEADROOM;
    private static final int SEARCH_BOTTOM = DungeonDimension.SANCTUARY_BOTTOM;
    private static final int EXIT_BOTTOM = 130;
    private static final int FALLBACK_Y = 140;
    private static final int OPENING = 3;
    private static final int SITE_RADIUS = 4096;
    private static final int CHUNK_ATTEMPTS = 16;
    private static final int SITE_ATTEMPTS = 24;
    private static final int ROOM_MARGIN = 2;
    private static final int ROOM_DEPTH = 5;
    private static final int TUNNEL_REACH = 48;
    private static final int TUNNEL_DROP = 48;
    private static final int OPEN_AREA = 64;
    static final int EXIT_LOAD_RADIUS = 4;
    private static final int TUNNEL_MARGIN = 2;
    private static final int TUNNEL_HEIGHT = 3;
    private static final int STAND_RADIUS = 4;

    private static final Set<UUID> PORTAL_MOVES = new HashSet<>();
    private static final int ARRIVAL_RADIUS = 3;
    private static final Set<UUID> PENDING_ARRIVALS = new HashSet<>();

    private static final Set<GlobalPos> OPENING_EXITS = new HashSet<>();

    private static final Set<GlobalPos> LOADING_ARRIVALS = new HashSet<>();

    private static final Component OPENING_MESSAGE = Component.literal("The portal is opening. Stay in it for a moment.");

    private DungeonPortals() {
    }

    static boolean takePortalMove(ServerPlayer player) {
        return PORTAL_MOVES.remove(player.getUUID());
    }

    static void markPortalMove(ServerPlayer player) {
        PORTAL_MOVES.add(player.getUUID());
    }

    static BlockPos arrivalColumn(int x, int z) {
        LabyrinthSites.Site site = LabyrinthSites.siteAt(x, z);
        if (site == null || !LabyrinthSites.present(site, DddRuin.Level.SANCTUARY)) {
            return new BlockPos(x, 0, z);
        }
        int west = x - site.minX();
        int east = site.maxX() - x;
        int north = z - site.minZ();
        int south = site.maxZ() - z;
        int nearest = Math.min(Math.min(west, east), Math.min(north, south));
        if (nearest == west) {
            return new BlockPos(site.minX() - ARRIVAL_CLEARANCE, 0, z);
        }
        if (nearest == east) {
            return new BlockPos(site.maxX() + ARRIVAL_CLEARANCE, 0, z);
        }
        return nearest == north
            ? new BlockPos(x, 0, site.minZ() - ARRIVAL_CLEARANCE)
            : new BlockPos(x, 0, site.maxZ() + ARRIVAL_CLEARANCE);
    }

    static void sendToArrival(ServerPlayer player, ServerLevel dungeon, int requestedX, int requestedZ, Runnable after) {
        if (!PENDING_ARRIVALS.add(player.getUUID())) {
            return;
        }
        BlockPos column = arrivalColumn(requestedX, requestedZ);
        ChunkPos chunk = new ChunkPos(column.getX() >> 4, column.getZ() >> 4);
        dungeon.getChunkSource().addTicketAndLoadWithRadius(TicketType.PORTAL, chunk, ARRIVAL_RADIUS).whenCompleteAsync(
            (loaded, error) -> {
                PENDING_ARRIVALS.remove(player.getUUID());
                if (error == null && !player.hasDisconnected() && player.level() == dungeon) {
                    Vec3 spot = arrivalSpot(dungeon, requestedX, requestedZ);
                    player.teleportTo(spot.x, spot.y, spot.z);
                    after.run();
                }
            },
            dungeon.getServer()
        );
    }

    private static Vec3 arrivalSpot(ServerLevel dungeon, int requestedX, int requestedZ) {
        BlockPos column = arrivalColumn(requestedX, requestedZ);
        int x = column.getX();
        int z = column.getZ();
        for (int ring = 0; ring <= ARRIVAL_SEARCH; ring += ARRIVAL_STEP) {
            for (int dx = -ring; dx <= ring; dx += ARRIVAL_STEP) {
                for (int dz = -ring; dz <= ring; dz += ARRIVAL_STEP) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != ring || LabyrinthSites.isSanctuaryColumn(x + dx, z + dz)) {
                        continue;
                    }
                    if (dungeon.getChunkSource().getChunkNow((x + dx) >> 4, (z + dz) >> 4) == null) {
                        continue;
                    }
                    int floor = highestOpenFloor(dungeon, x + dx, z + dz, SEARCH_BOTTOM);
                    BlockPos feet = new BlockPos(x + dx, floor, z + dz);
                    if (hasHeadroom(dungeon, feet) && dungeon.getBlockState(feet.below()).isFaceSturdy(dungeon, feet.below(), Direction.UP)) {
                        return Vec3.atBottomCenterOf(feet);
                    }
                }
            }
        }
        return Vec3.atBottomCenterOf(carveRoom(dungeon, new BlockPos(x, FALLBACK_Y, z)));
    }

    private static BlockPos carveRoom(ServerLevel dungeon, BlockPos feet) {
        BlockState air = Blocks.AIR.defaultBlockState();
        BlockState stone = Blocks.STONE.defaultBlockState();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                dungeon.setBlockAndUpdate(feet.offset(dx, -1, dz), stone);
                for (int dy = 0; dy < MIN_HEADROOM; dy++) {
                    dungeon.setBlockAndUpdate(feet.offset(dx, dy, dz), air);
                }
            }
        }
        return feet;
    }

    public static TeleportTransition destination(ServerPlayer player, ServerLevel level, BlockPos pos) {
        BlockPos anchor = anchorOf(level, pos);
        if (DungeonDimension.isDungeon(level)) {
            return leaveDungeon(player, anchor);
        }

        GlobalPos portal = GlobalPos.of(
            level.dimension(),
            anchor
        );

        if (GuildPortals.ownerOf(portal) != null && !Expeditions.boundForCaverns(player)) {
            return openExpeditions(
                player,
                level,
                anchor
            );
        }

        return enterDungeon(player, level, anchor);
    }

    private static TeleportTransition openExpeditions(
        ServerPlayer player,
        ServerLevel level,
        BlockPos anchor
    ) {
        Component refusal = GuildPortals.refusal(
            player,
            GlobalPos.of(
                level.dimension(),
                anchor
            )
        );

        if (refusal == null && !GateCheck.passes(player)) {
            refusal = GateCheck.shortfall(false);
        }

        if (refusal != null) {
            return turnBack(
                player,
                level,
                anchor,
                refusal
            );
        }

        ExpeditionMenu.open(
            player,
            anchor
        );

        return null;
    }

    private static TeleportTransition enterDungeon(ServerPlayer player, ServerLevel level, BlockPos anchor) {
        if (DeepRebuild.isClosed()) {
            player.sendSystemMessage(DeepRebuild.CLOSED, true);
            Expeditions.clearCaverns(player);
            return null;
        }
        Component refusal = GuildPortals.refusal(player, GlobalPos.of(level.dimension(), anchor));
        if (refusal != null) {
            return turnBack(player, level, anchor, refusal);
        }
        if (!GateCheck.passes(player)) {
            return turnBack(player, level, anchor, GateCheck.shortfall(false));
        }
        ServerLevel dungeon = level.getServer().getLevel(DungeonDimension.LEVEL);
        if (dungeon == null) {
            return null;
        }
        PortalLinks links = PortalLinks.get(level.getServer());
        GlobalPos surface = GlobalPos.of(level.dimension(), anchor);
        BlockPos exit = links.exitFor(surface);
        if (exit != null && !arrivalLoaded(dungeon, exit)) {
            LOG.debug("The portal at {} waits for its exit chunks at {} to load", surface, exit);
            waitInPortal(player);
            return null;
        }
        if (exit == null || !dungeon.getBlockState(exit).is(DungeonBlocks.DUNGEON_PORTAL)) {
            if (OPENING_EXITS.add(surface)) {
                LOG.info("Opening a dungeon exit for the portal at {}, linked exit {}", surface, exit);
                openExit(dungeon, surface);
            }
            waitInPortal(player);
            return null;
        }
        Expeditions.clearCaverns(player);
        return transition(player, dungeon, Vec3.atBottomCenterOf(standingSpotNear(dungeon, exit)));
    }

    private static void waitInPortal(ServerPlayer player) {
        player.sendSystemMessage(OPENING_MESSAGE, true);
        player.setPortalCooldown(0);
    }

    private static TeleportTransition turnBack(ServerPlayer player, ServerLevel level, BlockPos anchor, Component message) {
        player.sendSystemMessage(message, true);
        Expeditions.clearCaverns(player);
        Vec3 spot = Vec3.atBottomCenterOf(standingSpotNear(level, anchor));
        player.teleportTo(spot.x, spot.y, spot.z);
        return null;
    }

    private static TeleportTransition leaveDungeon(ServerPlayer player, BlockPos anchor) {
        GlobalPos surface = PortalLinks.get(player.level().getServer()).surfaceFor(anchor);
        ServerLevel target = surface == null ? null : player.level().getServer().getLevel(surface.dimension());
        if (target != null && !arrivalLoaded(target, surface.pos())) {
            waitInPortal(player);
            return null;
        }
        PORTAL_MOVES.add(player.getUUID());
        if (target == null) {
            return player.findRespawnPositionAndUseSpawnBlock(false, TeleportTransition.PLAY_PORTAL_SOUND);
        }
        return transition(player, target, Vec3.atBottomCenterOf(standingSpotNear(target, surface.pos())));
    }

    private static TeleportTransition transition(ServerPlayer player, ServerLevel level, Vec3 position) {
        PORTAL_MOVES.add(player.getUUID());
        return new TeleportTransition(
            level,
            position,
            Vec3.ZERO,
            player.getYRot(),
            player.getXRot(),
            TeleportTransition.PLAY_PORTAL_SOUND.then(moved -> PORTAL_MOVES.remove(moved.getUUID()))
        );
    }

    public static BlockPos anchorOf(ServerLevel level, BlockPos start) {
        BlockPos anchor = start;
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        queue.add(start);
        seen.add(start);
        while (!queue.isEmpty() && seen.size() < MAX_PORTAL_BLOCKS) {
            BlockPos pos = queue.poll();
            if (pos.compareTo(anchor) < 0) {
                anchor = pos;
            }
            for (Direction direction : Direction.values()) {
                BlockPos next = pos.relative(direction);
                if (!seen.contains(next) && level.getBlockState(next).is(DungeonBlocks.DUNGEON_PORTAL)) {
                    seen.add(next);
                    queue.add(next);
                }
            }
        }
        return anchor;
    }

    private static void openExit(ServerLevel dungeon, GlobalPos surface) {
        LabyrinthExit.Plan plan = LabyrinthExit.plan(surface.pos().getX(), surface.pos().getZ());
        if (plan != null) {
            LabyrinthSites.reserve(plan.site());
        }
        ChunkPos chunk = plan == null ? exitChunk(dungeon.getRandom()) : plan.chunk();
        dungeon.getChunkSource().addTicketAndLoadWithRadius(TicketType.PORTAL, chunk, EXIT_LOAD_RADIUS).whenCompleteAsync(
            (loaded, error) -> {
                OPENING_EXITS.remove(surface);
                if (error != null) {
                    LOG.warn("Could not load the dungeon exit chunk {}", chunk, error);
                    return;
                }
                try {
                    PortalLinks links = PortalLinks.get(dungeon.getServer());
                    BlockPos corridor = plan == null ? null : LabyrinthExit.find(dungeon, plan, links.exits());
                    BlockPos exit;
                    if (corridor != null) {
                        exit = LabyrinthExit.build(dungeon, corridor);
                    } else {
                        BlockPos site = findExitSite(dungeon, chunk);
                        exit = roomIsSafe(dungeon, site) ? buildExit(dungeon, site) : buildWalledExit(dungeon, site);
                    }
                    links.link(surface, exit);
                    LOG.info("Opened the dungeon exit at {} for the portal at {}", exit, surface);
                } catch (RuntimeException exception) {
                    LOG.error("Could not build the dungeon exit in chunk {} for the portal at {}", chunk, surface, exception);
                }
            },
            dungeon.getServer()
        );
    }

    private static ChunkPos exitChunk(RandomSource random) {
        int chunkX;
        int chunkZ;
        int tries = 0;
        do {
            chunkX = random.nextIntBetweenInclusive(-SITE_RADIUS, SITE_RADIUS) >> 4;
            chunkZ = random.nextIntBetweenInclusive(-SITE_RADIUS, SITE_RADIUS) >> 4;
        } while (LabyrinthSites.isSanctuaryColumn(chunkX << 4, chunkZ << 4) && ++tries < CHUNK_ATTEMPTS);
        return new ChunkPos(chunkX, chunkZ);
    }

    private static BlockPos findExitSite(ServerLevel dungeon, ChunkPos chunk) {
        RandomSource random = dungeon.getRandom();
        int chunkX = chunk.x();
        int chunkZ = chunk.z();
        int minX = (chunkX << 4) + 1 + ROOM_MARGIN;
        int maxX = (chunkX << 4) + 15 - OPENING - ROOM_MARGIN;
        int minZ = (chunkZ << 4) + ROOM_MARGIN;
        int maxZ = (chunkZ << 4) + 15 - ROOM_MARGIN;
        BlockPos site = null;
        for (int attempt = 0; attempt < SITE_ATTEMPTS; attempt++) {
            int x = random.nextIntBetweenInclusive(minX, maxX);
            int z = random.nextIntBetweenInclusive(minZ, maxZ);
            site = new BlockPos(x, highestOpenFloor(dungeon, x, z, EXIT_BOTTOM), z);
            if (roomIsSafe(dungeon, site)) {
                return site;
            }
        }
        return site;
    }

    private static boolean roomIsSafe(ServerLevel dungeon, BlockPos site) {
        for (int dx = -1 - ROOM_MARGIN; dx <= OPENING + ROOM_MARGIN; dx++) {
            for (int dz = -ROOM_MARGIN; dz <= ROOM_MARGIN; dz++) {
                BlockPos feet = site.offset(dx, 0, dz);
                BlockState floor = dungeon.getBlockState(feet.below());
                boolean dry = floor.getFluidState().isEmpty();
                if (!dry || !hasHeadroom(dungeon, feet) || !floor.isFaceSturdy(dungeon, feet.below(), Direction.UP)) {
                    return false;
                }
            }
        }
        return true;
    }

    private static BlockPos buildExit(ServerLevel dungeon, BlockPos site) {
        int x = site.getX();
        int z = site.getZ();
        int floor = site.getY();
        dungeon.getChunk(x >> 4, z >> 4);
        BlockState air = Blocks.AIR.defaultBlockState();
        BlockState stone = Blocks.STONE.defaultBlockState();
        for (int dx = -1 - ROOM_MARGIN; dx <= OPENING + ROOM_MARGIN; dx++) {
            for (int dz = -ROOM_MARGIN; dz <= ROOM_MARGIN; dz++) {
                dungeon.setBlockAndUpdate(new BlockPos(x + dx, floor - 1, z + dz), stone);
                for (int dy = 0; dy < MIN_HEADROOM; dy++) {
                    sealBeside(dungeon, new BlockPos(x + dx, floor + dy, z + dz));
                    dungeon.setBlockAndUpdate(new BlockPos(x + dx, floor + dy, z + dz), air);
                }
            }
        }
        placePortal(dungeon, x, floor, z);
        return new BlockPos(x, floor, z);
    }

    private static BlockPos buildWalledExit(ServerLevel dungeon, BlockPos site) {
        int x = site.getX();
        int z = site.getZ();
        int floor = site.getY();
        BlockState air = Blocks.AIR.defaultBlockState();
        BlockState stone = Blocks.STONE.defaultBlockState();
        for (int dx = -1; dx <= OPENING; dx++) {
            for (int dy = -1; dy <= OPENING; dy++) {
                dungeon.setBlockAndUpdate(new BlockPos(x + dx, floor + dy, z - 1), stone);
            }
        }
        for (int dx = -1 - ROOM_MARGIN; dx <= OPENING + ROOM_MARGIN; dx++) {
            for (int dz = 1; dz <= ROOM_DEPTH; dz++) {
                dungeon.setBlockAndUpdate(new BlockPos(x + dx, floor - 1, z + dz), stone);
                for (int dy = 0; dy < MIN_HEADROOM; dy++) {
                    sealBeside(dungeon, new BlockPos(x + dx, floor + dy, z + dz));
                    dungeon.setBlockAndUpdate(new BlockPos(x + dx, floor + dy, z + dz), air);
                }
            }
        }
        placePortal(dungeon, x, floor, z);
        BlockPos door = new BlockPos(x + 1, floor, z + ROOM_DEPTH);
        BlockPos open = nearestOpen(dungeon, door);
        if (open != null) {
            digTunnel(dungeon, site, door, open);
        }
        return new BlockPos(x, floor, z);
    }

    static void placePortal(ServerLevel dungeon, int x, int floor, int z) {
        BlockState bedrock = Blocks.BEDROCK.defaultBlockState();
        for (int dx = -1; dx <= OPENING; dx++) {
            for (int dy = -1; dy <= OPENING; dy++) {
                boolean frame = dx == -1 || dx == OPENING || dy == -1 || dy == OPENING;
                BlockState state = frame ? bedrock : DungeonBlocks.DUNGEON_PORTAL.defaultBlockState();
                dungeon.setBlockAndUpdate(new BlockPos(x + dx, floor + dy, z), state);
            }
        }
    }

    private static BlockPos nearestOpen(ServerLevel dungeon, BlockPos door) {
        int clear = ROOM_DEPTH + OPENING + ROOM_MARGIN;
        List<BlockPos> floors = new ArrayList<>();
        int bottom = Math.max(SEARCH_BOTTOM, door.getY() - TUNNEL_DROP);
        int top = Math.min(SEARCH_TOP, door.getY() + TUNNEL_DROP);
        for (int y = bottom; y <= top; y++) {
            for (int dx = -TUNNEL_REACH; dx <= TUNNEL_REACH; dx += 2) {
                for (int dz = -TUNNEL_REACH; dz <= TUNNEL_REACH; dz += 2) {
                    BlockPos feet = new BlockPos(door.getX() + dx, y, door.getZ() + dz);
                    if ((Math.abs(dx) > clear || Math.abs(dz) > clear) && openFloor(dungeon, feet)) {
                        floors.add(feet);
                    }
                }
            }
        }
        floors.sort(Comparator.comparingDouble(feet -> feet.distSqr(door)));
        Set<BlockPos> small = new HashSet<>();
        for (BlockPos feet : floors) {
            if (!small.contains(feet) && largeArea(dungeon, door, feet, small)) {
                return feet;
            }
        }
        return null;
    }

    private static boolean largeArea(ServerLevel dungeon, BlockPos door, BlockPos start, Set<BlockPos> small) {
        int bound = TUNNEL_REACH + ROOM_DEPTH;
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        seen.add(start);
        queue.add(start);
        while (!queue.isEmpty()) {
            if (seen.size() >= OPEN_AREA) {
                return true;
            }
            BlockPos feet = queue.poll();
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                for (int dy = -1; dy <= 1; dy++) {
                    BlockPos next = feet.relative(direction).above(dy);
                    if (Math.abs(next.getX() - door.getX()) <= bound && Math.abs(next.getZ() - door.getZ()) <= bound
                        && !seen.contains(next) && openFloor(dungeon, next)) {
                        seen.add(next);
                        queue.add(next);
                    }
                }
            }
        }
        small.addAll(seen);
        return false;
    }

    private static boolean openFloor(ServerLevel dungeon, BlockPos feet) {
        return hasHeadroom(dungeon, feet)
            && dungeon.getBlockState(feet.below()).isFaceSturdy(dungeon, feet.below(), Direction.UP)
            && isDry(dungeon, feet);
    }

    private static void sealBeside(ServerLevel dungeon, BlockPos pos) {
        for (Direction direction : Direction.values()) {
            BlockPos side = pos.relative(direction);
            if (!dungeon.getFluidState(side).isEmpty()) {
                dungeon.setBlockAndUpdate(side, Blocks.STONE.defaultBlockState());
            }
        }
    }

    private static void digTunnel(ServerLevel dungeon, BlockPos site, BlockPos from, BlockPos to) {
        RandomSource random = dungeon.getRandom();
        double x = from.getX() + 0.5;
        double y = from.getY();
        double z = from.getZ() + 0.5;
        double heading = Math.atan2(to.getZ() + 0.5 - z, to.getX() + 0.5 - x);
        int loaded = 16 * EXIT_LOAD_RADIUS;
        int minX = SectionPos.blockToSectionCoord(site.getX()) * 16 - loaded + TUNNEL_MARGIN;
        int maxX = SectionPos.blockToSectionCoord(site.getX()) * 16 + 15 + loaded - TUNNEL_MARGIN;
        int minZ = SectionPos.blockToSectionCoord(site.getZ()) * 16 - loaded + TUNNEL_MARGIN;
        int maxZ = SectionPos.blockToSectionCoord(site.getZ()) * 16 + 15 + loaded - TUNNEL_MARGIN;
        for (int step = 0; step < TUNNEL_REACH * 3; step++) {
            double towardX = to.getX() + 0.5 - x;
            double towardZ = to.getZ() + 0.5 - z;
            if (towardX * towardX + towardZ * towardZ < 4.0 && Math.abs(to.getY() - y) < 1.0) {
                return;
            }
            double turn = Mth.wrapDegrees(Math.toDegrees(Math.atan2(towardZ, towardX) - heading));
            heading += Math.toRadians(turn) * 0.3 + (random.nextDouble() - 0.5) * 0.6;
            x += Math.cos(heading);
            z += Math.sin(heading);
            y += Mth.clamp(to.getY() - y, -0.75, 0.75);
            if (!carveTunnelStep(dungeon, BlockPos.containing(x, y, z), minX, maxX, minZ, maxZ)) {
                return;
            }
        }
    }

    private static boolean carveTunnelStep(ServerLevel dungeon, BlockPos feet, int minX, int maxX, int minZ, int maxZ) {
        if (feet.getX() < minX || feet.getX() > maxX || feet.getZ() < minZ || feet.getZ() > maxZ) {
            return false;
        }
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                BlockPos column = feet.offset(dx, 0, dz);
                LevelChunk chunk = dungeon.getChunkSource().getChunkNow(
                    SectionPos.blockToSectionCoord(column.getX()),
                    SectionPos.blockToSectionCoord(column.getZ())
                );
                if (chunk == null) {
                    return false;
                }
                for (int dy = 0; dy < TUNNEL_HEIGHT; dy++) {
                    if (!chunk.getBlockState(column.above(dy)).getFluidState().isEmpty()) {
                        return false;
                    }
                }
            }
        }
        BlockState air = Blocks.AIR.defaultBlockState();
        BlockState stone = Blocks.STONE.defaultBlockState();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                BlockPos column = feet.offset(dx, 0, dz);
                for (int dy = 0; dy < TUNNEL_HEIGHT; dy++) {
                    BlockPos pos = column.above(dy);
                    sealBeside(dungeon, pos);
                    BlockState state = dungeon.getBlockState(pos);
                    if (!state.isAir() && !state.is(Blocks.BEDROCK) && !state.is(DungeonBlocks.DUNGEON_PORTAL)) {
                        dungeon.setBlockAndUpdate(pos, air);
                    }
                }
                BlockPos below = column.below();
                BlockState under = dungeon.getBlockState(below);
                if (under.isAir() || !under.getFluidState().isEmpty()) {
                    dungeon.setBlockAndUpdate(below, stone);
                }
            }
        }
        return true;
    }

    private static int highestOpenFloor(ServerLevel level, int x, int z, int bottom) {
        for (int y = SEARCH_TOP; y >= bottom; y--) {
            BlockPos feet = new BlockPos(x, y, z);
            if (hasHeadroom(level, feet) && level.getBlockState(feet.below()).isFaceSturdy(level, feet.below(), Direction.UP)) {
                return y;
            }
        }
        return FALLBACK_Y;
    }

    private static boolean isDry(ServerLevel level, BlockPos feet) {
        if (!level.getFluidState(feet.below()).isEmpty()) {
            return false;
        }
        for (int dy = 0; dy < MIN_HEADROOM; dy++) {
            if (!level.getFluidState(feet.above(dy)).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private static boolean hasHeadroom(ServerLevel level, BlockPos feet) {
        for (int dy = 0; dy < MIN_HEADROOM; dy++) {
            if (!level.getBlockState(feet.above(dy)).isAir()) {
                return false;
            }
        }
        return true;
    }

    private static boolean arrivalLoaded(ServerLevel level, BlockPos anchor) {
        int minX = SectionPos.blockToSectionCoord(anchor.getX() - STAND_RADIUS);
        int maxX = SectionPos.blockToSectionCoord(anchor.getX() + STAND_RADIUS);
        int minZ = SectionPos.blockToSectionCoord(anchor.getZ() - STAND_RADIUS);
        int maxZ = SectionPos.blockToSectionCoord(anchor.getZ() + STAND_RADIUS);
        for (int cx = minX; cx <= maxX; cx++) {
            for (int cz = minZ; cz <= maxZ; cz++) {
                if (level.getChunkSource().getChunkNow(cx, cz) == null) {
                    GlobalPos target = GlobalPos.of(level.dimension(), anchor);
                    if (LOADING_ARRIVALS.add(target)) {
                        ChunkPos center = new ChunkPos(
                            SectionPos.blockToSectionCoord(anchor.getX()),
                            SectionPos.blockToSectionCoord(anchor.getZ())
                        );
                        LOG.info("Loading the portal arrival chunks at {}", target);
                        level.getChunkSource().addTicketAndLoadWithRadius(TicketType.PORTAL, center, 1).whenCompleteAsync(
                            (loaded, error) -> {
                                LOADING_ARRIVALS.remove(target);
                                if (error != null) {
                                    LOG.warn("Could not load the portal arrival chunks at {}", target, error);
                                }
                            },
                            level.getServer()
                        );
                    }
                    return false;
                }
            }
        }
        return true;
    }

    public static BlockPos standingSpotNear(ServerLevel level, BlockPos anchor) {
        BlockPos best = anchor.above(OPENING + 1);
        double bestDistance = Double.MAX_VALUE;
        for (BlockPos spot : BlockPos.betweenClosed(anchor.offset(-STAND_RADIUS, -1, -STAND_RADIUS), anchor.offset(STAND_RADIUS, OPENING, STAND_RADIUS))) {
            BlockPos floor = spot.below();
            boolean open = level.getBlockState(spot).isAir() && level.getBlockState(spot.above()).isAir();
            boolean closer = spot.distSqr(anchor) < bestDistance;
            if (open && closer && level.getBlockState(floor).isFaceSturdy(level, floor, Direction.UP)) {
                best = spot.immutable();
                bestDistance = spot.distSqr(anchor);
            }
        }
        return best;
    }
}
