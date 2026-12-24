package info.mudbourn.mmsdungeons.net;

import info.mudbourn.mmsdungeons.MmsDungeons;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record OpenBoardPayload(
    UUID guildId,
    String guildName,
    boolean postsQuests,
    List<Choice> dungeons
) implements CustomPacketPayload {

    public static final Type<OpenBoardPayload> TYPE = new Type<>(MmsDungeons.id("open_board"));

    public record Choice(
        String dungeon,
        List<String> difficulties
    ) {

        static final StreamCodec<FriendlyByteBuf, Choice> CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8,
            Choice::dungeon,
            ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()),
            Choice::difficulties,
            Choice::new
        );
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, OpenBoardPayload> CODEC = StreamCodec.composite(
        UUIDUtil.STREAM_CODEC,
        OpenBoardPayload::guildId,
        ByteBufCodecs.STRING_UTF8,
        OpenBoardPayload::guildName,
        ByteBufCodecs.BOOL,
        OpenBoardPayload::postsQuests,
        Choice.CODEC.apply(ByteBufCodecs.list()),
        OpenBoardPayload::dungeons,
        OpenBoardPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
