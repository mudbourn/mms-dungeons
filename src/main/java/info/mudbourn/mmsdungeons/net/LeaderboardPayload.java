package info.mudbourn.mmsdungeons.net;

import info.mudbourn.mmsdungeons.MmsDungeons;
import info.mudbourn.mmsdungeons.expedition.RunResult;
import info.mudbourn.mmsdungeons.guild.GuildIdentity;
import io.netty.buffer.ByteBuf;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record LeaderboardPayload(List<Board> boards) implements CustomPacketPayload {

    public static final Type<LeaderboardPayload> TYPE = new Type<>(MmsDungeons.id("leaderboard"));

    public static final StreamCodec<RegistryFriendlyByteBuf, LeaderboardPayload> CODEC = Board.CODEC
        .apply(ByteBufCodecs.list())
        .map(
            LeaderboardPayload::new,
            LeaderboardPayload::boards
        )
        .cast();

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public record Board(
        String dungeon,
        String difficulty,
        List<Row> rows
    ) {

        private static final StreamCodec<ByteBuf, Board> CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8,
            Board::dungeon,
            ByteBufCodecs.STRING_UTF8,
            Board::difficulty,
            Row.CODEC.apply(ByteBufCodecs.list()),
            Board::rows,
            Board::new
        );
    }

    public record Row(
        String guild,
        GuildIdentity identity,
        boolean own,
        RunResult result
    ) {

        private static final StreamCodec<ByteBuf, Row> CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8,
            Row::guild,
            ByteBufCodecs.fromCodec(GuildIdentity.CODEC),
            Row::identity,
            ByteBufCodecs.BOOL,
            Row::own,
            ByteBufCodecs.fromCodec(RunResult.CODEC),
            Row::result,
            Row::new
        );
    }
}
