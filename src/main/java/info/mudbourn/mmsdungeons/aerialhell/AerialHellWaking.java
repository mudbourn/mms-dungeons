package info.mudbourn.mmsdungeons.aerialhell;

import fr.factionbedrock.aerialhell.Registry.Worldgen.AerialHellDimensions;
import info.mudbourn.mmsdungeons.dungeon.DungeonPortals;
import info.mudbourn.mmsdungeons.expedition.AerialHellEntry;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

public final class AerialHellWaking {

    private static final Map<UUID, Boolean> WOKEN = new HashMap<>();

    private AerialHellWaking() {
    }

    static void clear() {
        WOKEN.clear();
    }

    public static void rewrite(
        UUID player,
        CompoundTag tag
    ) {
        RegrowthData data = AerialHellRegrowth.data();

        if (data == null || data.generation() == 0 || data.seen(player)) {
            return;
        }

        String aerial = AerialHellDimensions.AERIAL_HELL_DIMENSION.identifier().toString();

        forgetIfThere(
            tag,
            "respawn",
            aerial
        );
        forgetIfThere(
            tag,
            "LastDeathLocation",
            aerial
        );
        tag.getListOrEmpty("ender_pearls").removeIf(pearl -> pearl.asCompound()
            .map(entry -> aerial.equals(entry.getStringOr(
                "ender_pearl_dimension",
                ""
            )))
            .orElse(false));

        if (!aerial.equals(tag.getStringOr(
            "Dimension",
            ""
        ))) {
            return;
        }

        tag.remove("RootVehicle");
        tag.remove("sleeping_pos");
        tag.remove("Motion");
        tag.remove("fall_distance");

        AerialHellEntry.Home home = AerialHellEntry.home(player);

        if (home == null) {
            tag.remove("Dimension");
            tag.remove("Pos");
        } else {
            place(
                tag,
                home
            );
        }

        WOKEN.put(
            player,
            home != null
        );
    }

    private static void forgetIfThere(
        CompoundTag tag,
        String key,
        String dimension
    ) {
        if (dimension.equals(tag.getCompoundOrEmpty(key).getStringOr(
            "dimension",
            ""
        ))) {
            tag.remove(key);
        }
    }

    private static void place(
        CompoundTag tag,
        AerialHellEntry.Home home
    ) {
        BlockPos pos = home.position().pos();
        ListTag position = new ListTag();
        ListTag rotation = new ListTag();

        position.add(DoubleTag.valueOf(pos.getX() + 0.5));
        position.add(DoubleTag.valueOf(pos.getY()));
        position.add(DoubleTag.valueOf(pos.getZ() + 0.5));
        rotation.add(FloatTag.valueOf(home.yaw()));
        rotation.add(FloatTag.valueOf(0));

        tag.putString(
            "Dimension",
            home.position().dimension().identifier().toString()
        );
        tag.put(
            "Pos",
            position
        );
        tag.put(
            "Rotation",
            rotation
        );
    }

    static void joined(ServerPlayer player) {
        AerialHellRegrowth.data().see(player.getUUID());

        Boolean atPortal = WOKEN.remove(player.getUUID());

        if (atPortal == null) {
            return;
        }

        if (!atPortal) {
            player.sendSystemMessage(AerialHellRegrowth.text("woke.spawn"));
            AerialHellEntry.sendToRespawn(player);

            return;
        }

        player.sendSystemMessage(AerialHellRegrowth.text("woke.portal"));

        ServerLevel level = player.level();

        if (standing(
            level,
            player.blockPosition()
        ) && level.noCollision(player)) {
            return;
        }

        BlockPos spot = DungeonPortals.standingSpotNear(
            level,
            player.blockPosition()
        );

        if (!standing(
            level,
            spot
        )) {
            AerialHellEntry.sendToRespawn(player);

            return;
        }

        player.teleportTo(
            spot.getX() + 0.5,
            spot.getY(),
            spot.getZ() + 0.5
        );
    }

    private static boolean standing(
        ServerLevel level,
        BlockPos pos
    ) {
        BlockPos floor = pos.below();

        return level.getBlockState(floor).isFaceSturdy(
            level,
            floor,
            Direction.UP
        );
    }
}
