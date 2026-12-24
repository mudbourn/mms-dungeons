package info.mudbourn.mmsdungeons.net;

import info.mudbourn.mmsdungeons.MmsDungeons;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record GuildMenuActionPayload(String command) implements CustomPacketPayload {

    public static final Type<GuildMenuActionPayload> TYPE = new Type<>(MmsDungeons.id("guild_menu_action"));

    public static final StreamCodec<RegistryFriendlyByteBuf, GuildMenuActionPayload> CODEC = StreamCodec.composite(
        ByteBufCodecs.STRING_UTF8,
        GuildMenuActionPayload::command,
        GuildMenuActionPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
