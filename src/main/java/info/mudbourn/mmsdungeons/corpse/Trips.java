package info.mudbourn.mmsdungeons.corpse;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.factionbedrock.aerialhell.Registry.Worldgen.AerialHellDimensions;
import info.mudbourn.mmsdungeons.MmsDungeons;
import info.mudbourn.mmsdungeons.dungeon.DungeonDimension;
import info.mudbourn.mmsdungeons.dungeon.PortalLinks;
import info.mudbourn.mmsdungeons.expedition.Expeditions;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.dungeonz.init.DimensionInit;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import org.jspecify.annotations.Nullable;

public final class Trips extends SavedData {

    private static final int FALL_TICKS = 1200;
    private static final int FALL_GRACE_TICKS = 20;
    private static final double EXIT_REACH = 64.0;

    private static final Codec<Trips> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Trip.CODEC.listOf().fieldOf("trips").forGetter(data -> List.copyOf(data.trips.values()))
    ).apply(
        instance,
        Trips::new
    ));

    private static final SavedDataType<Trips> TYPE = new SavedDataType<>(
        MmsDungeons.id("trips"),
        Trips::new,
        CODEC,
        DataFixTypes.LEVEL
    );

    private final Map<UUID, Trip> trips = new HashMap<>();

    private Trips() {
    }

    private Trips(List<Trip> loaded) {
        for (Trip trip : loaded) {
            trips.put(
                trip.player,
                trip
            );
        }
    }

    static final class Trip {

        private static final Codec<Trip> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.CODEC.fieldOf("player").forGetter(trip -> trip.player),
            Codec.unboundedMap(
                Identifier.CODEC,
                Codec.INT
            ).optionalFieldOf("brought").forGetter(trip -> Optional.ofNullable(trip.brought)),
            BlockPos.CODEC.optionalFieldOf("portal").forGetter(trip -> Optional.ofNullable(trip.portal)),
            BlockPos.CODEC.optionalFieldOf("aerial").forGetter(trip -> Optional.ofNullable(trip.aerial)),
            BlockPos.CODEC.optionalFieldOf("ground").forGetter(trip -> Optional.ofNullable(trip.ground)),
            Codec.INT.fieldOf("fall").forGetter(trip -> trip.fall)
        ).apply(
            instance,
            Trip::new
        ));

        private final UUID player;
        @Nullable Map<Identifier, Integer> brought;
        @Nullable BlockPos portal;
        @Nullable BlockPos aerial;
        @Nullable BlockPos ground;
        int fall;

        private Trip(UUID player) {
            this.player = player;
        }

        private Trip(
            UUID player,
            Optional<Map<Identifier, Integer>> brought,
            Optional<BlockPos> portal,
            Optional<BlockPos> aerial,
            Optional<BlockPos> ground,
            int fall
        ) {
            this.player = player;
            this.brought = brought.map(HashMap::new).orElse(null);
            this.portal = portal.orElse(null);
            this.aerial = aerial.orElse(null);
            this.ground = ground.orElse(null);
            this.fall = fall;
        }
    }

    private static Trips get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    public static void forgetGround(MinecraftServer server) {
        Trips data = get(server);

        data.trips.values().forEach(trip -> trip.ground = null);
        data.setDirty();
    }

    static @Nullable Trip of(ServerPlayer player) {
        return get(player.level().getServer()).trips.get(player.getUUID());
    }

    private static boolean isTripLevel(Level level) {
        return DungeonDimension.isDungeon(level)
            || level.dimension().equals(AerialHellDimensions.AERIAL_HELL_DIMENSION)
            || level.dimension().equals(DimensionInit.DUNGEON_WORLD);
    }

    static boolean falling(ServerPlayer player) {
        Trip trip = of(player);

        return trip != null && trip.fall > 0 && !isTripLevel(player.level());
    }

    static void tick(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player.isAlive() && !player.isChangingDimension()) {
                get(server).update(player);
            }
        }
    }

    public static void fell(ServerPlayer player) {
        Trips data = get(player.level().getServer());

        data.update(player);

        Trip trip = data.trips.get(player.getUUID());

        if (trip != null) {
            trip.fall = FALL_TICKS;
            data.setDirty();
        }
    }

    static void died(ServerPlayer player) {
        Trip trip = of(player);

        if (trip != null) {
            trip.brought = null;
            trip.fall = 0;
            get(player.level().getServer()).setDirty();
        }
    }

    static void restore(
        ServerPlayer player,
        Map<Identifier, Integer> brought
    ) {
        Trip trip = of(player);

        if (trip == null || trip.brought == null) {
            return;
        }

        brought.forEach((item, count) -> trip.brought.merge(
            item,
            count,
            Integer::sum
        ));

        get(player.level().getServer()).setDirty();
    }

    private void update(ServerPlayer player) {
        Trip trip = trips.get(player.getUUID());

        if (isTripLevel(player.level())) {
            travel(
                player,
                trip
            );
        } else if (trip != null) {
            leave(
                player,
                trip
            );
        }
    }

    private void travel(
        ServerPlayer player,
        @Nullable Trip known
    ) {
        Trip trip = known;

        if (trip == null) {
            trip = new Trip(player.getUUID());
            trip.portal = linkedPortal(player);
            trips.put(
                player.getUUID(),
                trip
            );
            setDirty();
        }

        if (trip.brought == null) {
            trip.brought = Carried.count(player);
            setDirty();
        }

        trip.fall = 0;

        boolean aerial = player.level().dimension().equals(AerialHellDimensions.AERIAL_HELL_DIMENSION);
        BlockPos ground = null;

        if (aerial) {
            BlockPos from = Expeditions.aerialReturn(player);

            if (from != null && !from.equals(trip.aerial)) {
                trip.aerial = from;
                setDirty();
            }

            ground = grounded(player) || trip.ground == null ? player.blockPosition() : trip.ground;
        }

        if (ground == null ? trip.ground != null : !ground.equals(trip.ground)) {
            trip.ground = ground;
            setDirty();
        }
    }

    private void leave(
        ServerPlayer player,
        Trip trip
    ) {
        if (trip.fall > 0) {
            boolean landed = trip.fall <= FALL_TICKS - FALL_GRACE_TICKS && (grounded(player) || player.isInWater());

            setDirty();

            if (!landed && --trip.fall > 0) {
                return;
            }
        }

        trips.remove(player.getUUID());
        setDirty();
    }

    private static boolean grounded(ServerPlayer player) {
        Entity vehicle = player.getVehicle();

        return vehicle == null ? player.onGround() : vehicle.onGround();
    }

    private static @Nullable BlockPos linkedPortal(ServerPlayer player) {
        if (!DungeonDimension.isDungeon(player.level())) {
            return null;
        }

        PortalLinks links = PortalLinks.get(player.level().getServer());
        BlockPos nearest = links.exits().stream()
            .filter(exit -> exit.closerToCenterThan(
                player.position(),
                EXIT_REACH
            ))
            .min((a, b) -> Double.compare(
                a.distSqr(player.blockPosition()),
                b.distSqr(player.blockPosition())
            ))
            .orElse(null);
        GlobalPos surface = nearest == null ? null : links.surfaceFor(nearest);

        return surface == null ? null : surface.pos();
    }
}
