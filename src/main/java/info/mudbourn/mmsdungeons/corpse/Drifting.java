package info.mudbourn.mmsdungeons.corpse;

import info.mudbourn.mmsdungeons.config.FeaturesConfig;
import info.mudbourn.mmsdungeons.dungeon.DungeonDimension;
import info.mudbourn.mmsdungeons.expedition.Expeditions;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.dungeonz.init.DimensionInit;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.SectionPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.jspecify.annotations.Nullable;

public final class Drifting {

    private static final double NEAR = 64.0;
    private static final int SEARCH_RADIUS = 48;
    private static final int COLUMNS_PER_PASS = 128;
    private static final int WIDE_HEADROOM = 5;
    private static final int TIGHT_HEADROOM = 2;
    private static final List<BlockPos> SPIRAL = spiral();
    private static final Map<UUID, Integer> CURSORS = new HashMap<>();

    private static int turn;

    private Drifting() {
    }

    static void clear() {
        CURSORS.clear();
    }

    public static void driftAll(
        MinecraftServer server,
        ResourceKey<Level> dimension
    ) {
        for (CorpseData.Corpse corpse : CorpseData.get(server).all()) {
            if (corpse.place instanceof Place.Lying lying && lying.dimension().equals(dimension)) {
                drift(
                    server,
                    corpse
                );
            }
        }

        Caskets.driftAll(
            server,
            dimension
        );
    }

    public static void driftRun(
        MinecraftServer server,
        UUID run
    ) {
        for (CorpseData.Corpse corpse : CorpseData.get(server).all()) {
            if (corpse.place instanceof Place.Lying lying
                && lying.dimension().equals(DimensionInit.DUNGEON_WORLD)
                && lying.run().filter(run::equals).isPresent()) {
                drift(
                    server,
                    corpse
                );
            }
        }

        Caskets.driftRun(
            server,
            run
        );
    }

    public static void rebuilt(
        MinecraftServer server,
        boolean wipe
    ) {
        CorpseData data = CorpseData.get(server);

        for (CorpseData.Corpse corpse : data.all()) {
            GlobalPos pos = switch (corpse.place) {
                case Place.Lying lying -> GlobalPos.of(
                    lying.dimension(),
                    lying.pos()
                );
                case Place.Casket casket when casket.placed() -> casket.at();
                default -> null;
            };

            if (pos != null
                && pos.dimension().equals(DungeonDimension.LEVEL)
                && (wipe || pos.pos().getY() < DungeonDimension.SANCTUARY_BOTTOM)) {
                boolean casket = corpse.place instanceof Place.Casket;

                setAdrift(
                    server,
                    corpse,
                    pos.pos()
                );

                if (casket) {
                    notice(
                        server,
                        corpse
                    );
                }
            }
        }
    }

    static void drift(
        MinecraftServer server,
        CorpseData.Corpse corpse
    ) {
        FeaturesConfig config = FeaturesConfig.get();
        ServerLevel cavern = server.getLevel(DungeonDimension.LEVEL);

        if (cavern == null) {
            return;
        }

        RandomSource random = cavern.getRandom();
        double distance = config.driftMinDistance + random.nextDouble() * (config.driftMaxDistance - config.driftMinDistance);
        double angle = random.nextDouble() * Math.PI * 2.0;
        Vec3 spot = cavern.getWorldBorder().clampVec3ToBound(
            corpse.portal.getX() + Math.cos(angle) * distance,
            0.0,
            corpse.portal.getZ() + Math.sin(angle) * distance
        );
        Place.Adrift adrift = new Place.Adrift(
            (int) Math.floor(spot.x),
            (int) Math.floor(spot.z),
            corpse.level.driftTarget()
        );

        CorpseMarkers.remove(
            server,
            corpse
        );

        corpse.place = adrift;
        notice(
            server,
            corpse
        );
    }

    private static void notice(
        MinecraftServer server,
        CorpseData.Corpse corpse
    ) {
        corpse.drifted = true;
        corpse.noticePending = true;
        CorpseData.get(server).setDirty();

        ServerPlayer owner = server.getPlayerList().getPlayer(corpse.owner);

        if (owner != null) {
            tell(owner);
        }
    }

    static void tell(ServerPlayer owner) {
        CorpseData data = CorpseData.get(owner.level().getServer());

        for (CorpseData.Corpse corpse : data.of(owner.getUUID())) {
            if (!corpse.noticePending) {
                continue;
            }

            BlockPos pos = corpse.place.in(DungeonDimension.LEVEL);

            if (pos != null) {
                owner.sendSystemMessage(Component.translatable(
                    "gui.mms_dungeons.death.drifted",
                    DeathLevel.byDepth(pos.getY()).regionName(),
                    pos.getX(),
                    pos.getZ()
                ));
            }

            corpse.noticePending = false;
            data.setDirty();
        }
    }

    static void tick(MinecraftServer server) {
        int columns = COLUMNS_PER_PASS;
        List<CorpseData.Corpse> corpses = new ArrayList<>(CorpseData.get(server).all());

        Collections.rotate(
            corpses,
            -turn++
        );

        for (CorpseData.Corpse corpse : corpses) {
            if (corpse.place instanceof Place.Lying lying) {
                tend(
                    server,
                    corpse,
                    lying
                );
            } else if (corpse.place instanceof Place.Adrift adrift && columns > 0) {
                columns -= settle(
                    server,
                    corpse,
                    adrift,
                    columns
                );
            }
        }
    }

    private static void setAdrift(
        MinecraftServer server,
        CorpseData.Corpse corpse,
        BlockPos pos
    ) {
        CorpseMarkers.remove(
            server,
            corpse
        );

        corpse.place = new Place.Adrift(
            pos.getX(),
            pos.getZ(),
            DeathLevel.byDepth(pos.getY())
        );
        CorpseData.get(server).setDirty();
    }

    private static void tend(
        MinecraftServer server,
        CorpseData.Corpse corpse,
        Place.Lying lying
    ) {
        boolean expedition = lying.dimension().equals(DimensionInit.DUNGEON_WORLD);

        if (expedition && !lying.run().map(Expeditions::isRunning).orElse(false)) {
            drift(
                server,
                corpse
            );

            return;
        }

        ServerLevel level = server.getLevel(lying.dimension());

        if (level == null
            || !level.areEntitiesLoaded(ChunkPos.pack(lying.pos()))
            || !level.isPositionEntityTicking(lying.pos())
            || lying.marker().map(level::getEntity).isPresent()
            || CorpseMarkers.carried(
                server,
                corpse
            )) {
            return;
        }

        if (DungeonDimension.isDungeon(level) && !stillFloor(
            level,
            lying.pos()
        )) {
            setAdrift(
                server,
                corpse,
                lying.pos()
            );

            return;
        }

        CorpseMarkers.stand(
            level,
            corpse,
            Vec3.atBottomCenterOf(lying.pos().atY(Math.max(
                lying.pos().getY(),
                level.getMinY() + 1
            ))),
            lying.facing(),
            CollisionContext.empty()
        );
    }

    private static boolean stillFloor(
        ServerLevel level,
        BlockPos pos
    ) {
        boolean support = !level.getBlockState(pos).getCollisionShape(
            level,
            pos
        ).isEmpty() || !level.getBlockState(pos.below()).getCollisionShape(
            level,
            pos.below()
        ).isEmpty();

        return support
            && level.getBlockState(pos).getFluidState().isEmpty()
            && !level.getBlockState(pos.above()).isCollisionShapeFullBlock(
                level,
                pos.above()
            );
    }

    private static int settle(
        MinecraftServer server,
        CorpseData.Corpse corpse,
        Place.Adrift adrift,
        int budget
    ) {
        ServerLevel cavern = server.getLevel(DungeonDimension.LEVEL);

        if (cavern == null || cavern.players().stream().noneMatch(player -> near(
            player,
            adrift
        ))) {
            return 0;
        }

        int cursor = CURSORS.getOrDefault(
            corpse.id,
            0
        );
        int used = 0;

        while (used < budget && cursor < SPIRAL.size() * 2) {
            BlockPos offset = SPIRAL.get(cursor % SPIRAL.size());
            BlockPos floor = floorAt(
                cavern,
                adrift.x() + offset.getX(),
                adrift.z() + offset.getZ(),
                adrift.region(),
                cursor < SPIRAL.size() ? WIDE_HEADROOM : TIGHT_HEADROOM
            );

            used++;
            cursor++;

            if (floor != null) {
                CURSORS.remove(corpse.id);
                CorpseMarkers.stand(
                    cavern,
                    corpse,
                    Vec3.atBottomCenterOf(floor),
                    cavern.getRandom().nextFloat() * 360.0F,
                    CollisionContext.empty()
                );

                return used;
            }
        }

        CURSORS.put(
            corpse.id,
            cursor < SPIRAL.size() * 2 ? cursor : 0
        );

        return used;
    }

    private static boolean near(
        ServerPlayer player,
        Place.Adrift adrift
    ) {
        double x = player.getX() - adrift.x();
        double z = player.getZ() - adrift.z();

        return x * x + z * z <= NEAR * NEAR;
    }

    private static @Nullable BlockPos floorAt(
        ServerLevel level,
        int x,
        int z,
        DeathLevel region,
        int headroom
    ) {
        LevelChunk chunk = level.getChunkSource().getChunkNow(
            SectionPos.blockToSectionCoord(x),
            SectionPos.blockToSectionCoord(z)
        );
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

        if (chunk == null || !level.areEntitiesLoaded(ChunkPos.pack(pos.set(
            x,
            0,
            z
        )))) {
            return null;
        }

        int bottom = Math.max(
            region.bottom(),
            level.getMinY() + 1
        );

        BlockPos floor = null;
        int most = headroom - 1;
        int open = 0;

        for (int y = region.top(); y >= bottom; y--) {
            if (!openAir(
                level,
                chunk,
                pos.set(
                    x,
                    y,
                    z
                )
            )) {
                open = 0;

                continue;
            }

            open++;

            if (open <= most) {
                continue;
            }

            BlockState below = chunk.getBlockState(pos.set(
                x,
                y - 1,
                z
            ));

            if (below.getFluidState().isEmpty() && below.isFaceSturdy(
                level,
                pos,
                Direction.UP
            )) {
                floor = new BlockPos(
                    x,
                    y,
                    z
                );
                most = open;
            }
        }

        return floor;
    }

    private static boolean openAir(
        ServerLevel level,
        LevelChunk chunk,
        BlockPos pos
    ) {
        BlockState state = chunk.getBlockState(pos);

        return state.getFluidState().isEmpty() && state.getCollisionShape(
            level,
            pos
        ).isEmpty();
    }

    private static List<BlockPos> spiral() {
        List<BlockPos> offsets = new ArrayList<>();

        for (int x = -SEARCH_RADIUS; x <= SEARCH_RADIUS; x++) {
            for (int z = -SEARCH_RADIUS; z <= SEARCH_RADIUS; z++) {
                if (x * x + z * z <= SEARCH_RADIUS * SEARCH_RADIUS) {
                    offsets.add(new BlockPos(
                        x,
                        0,
                        z
                    ));
                }
            }
        }

        offsets.sort(Comparator.comparingDouble(offset -> offset.distSqr(BlockPos.ZERO)));

        return List.copyOf(offsets);
    }
}
