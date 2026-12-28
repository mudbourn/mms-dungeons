package info.mudbourn.mmsdungeons.net;

import info.mudbourn.mmsdungeons.MmsDungeons;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record LeaderboardRequestPayload() implements CustomPacketPayload {

    public static final Type<LeaderboardRequestPayload> TYPE = new Type<>(MmsDungeons.id("leaderboard_request"));

    public static final StreamCodec<RegistryFriendlyByteBuf, LeaderboardRequestPayload> CODEC =
        StreamCodec.unit(new LeaderboardRequestPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
