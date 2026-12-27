package info.mudbourn.mmsdungeons.net;

import info.mudbourn.mmsdungeons.MmsDungeons;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record GhostSyncPayload(
    List<UUID> ghosts,
    List<Integer> glowing,
    int charge,
    int recharge
) implements CustomPacketPayload {

    public static final Type<GhostSyncPayload> TYPE = new Type<>(MmsDungeons.id("ghost_sync"));

    public static final StreamCodec<RegistryFriendlyByteBuf, GhostSyncPayload> CODEC = StreamCodec.composite(
        UUIDUtil.STREAM_CODEC.apply(ByteBufCodecs.list()),
        GhostSyncPayload::ghosts,
        ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()),
        GhostSyncPayload::glowing,
        ByteBufCodecs.VAR_INT,
        GhostSyncPayload::charge,
        ByteBufCodecs.VAR_INT,
        GhostSyncPayload::recharge,
        GhostSyncPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
