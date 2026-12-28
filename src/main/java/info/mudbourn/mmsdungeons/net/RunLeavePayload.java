package info.mudbourn.mmsdungeons.net;

import info.mudbourn.mmsdungeons.MmsDungeons;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record RunLeavePayload() implements CustomPacketPayload {

    public static final Type<RunLeavePayload> TYPE = new Type<>(MmsDungeons.id("run_leave"));

    public static final StreamCodec<RegistryFriendlyByteBuf, RunLeavePayload> CODEC = StreamCodec.unit(new RunLeavePayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
