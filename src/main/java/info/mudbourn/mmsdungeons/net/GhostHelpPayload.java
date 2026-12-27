package info.mudbourn.mmsdungeons.net;

import info.mudbourn.mmsdungeons.MmsDungeons;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record GhostHelpPayload(int help) implements CustomPacketPayload {

    public static final int POINT_OUT = 0;
    public static final int CHILL = 1;
    public static final int SOUL_LIGHT = 2;

    public static final Type<GhostHelpPayload> TYPE = new Type<>(MmsDungeons.id("ghost_help"));

    public static final StreamCodec<RegistryFriendlyByteBuf, GhostHelpPayload> CODEC = StreamCodec.composite(
        ByteBufCodecs.VAR_INT,
        GhostHelpPayload::help,
        GhostHelpPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
