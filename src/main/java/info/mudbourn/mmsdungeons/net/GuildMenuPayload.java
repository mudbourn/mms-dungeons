package info.mudbourn.mmsdungeons.net;

import info.mudbourn.mmsdungeons.MmsDungeons;
import info.mudbourn.mmsdungeons.guild.GuildClear;
import info.mudbourn.mmsdungeons.guild.GuildColor;
import info.mudbourn.mmsdungeons.guild.GuildEmblem;
import info.mudbourn.mmsdungeons.guild.GuildIdentity;
import info.mudbourn.mmsdungeons.guild.GuildRank;
import java.util.List;
import java.util.Optional;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record GuildMenuPayload(
    List<Row> guilds,
    int mine,
    Optional<GuildRank> rank,
    String treasury,
    Ledger ledger,
    List<Member> members,
    List<String> banished,
    Status status,
    Progress progress,
    List<GuildClear> clears
) implements CustomPacketPayload {

    public static final Type<GuildMenuPayload> TYPE = new Type<>(MmsDungeons.id("guild_menu"));

    private static final StreamCodec<FriendlyByteBuf, GuildRank> RANK_CODEC = StreamCodec.of(
        FriendlyByteBuf::writeEnum,
        buf -> buf.readEnum(GuildRank.class)
    );

    public record Row(
        String name,
        String commandName,
        GuildIdentity identity,
        boolean isPublic,
        String master,
        int members,
        String fee,
        int commission,
        String charter,
        long dues,
        int paydayDays,
        int grade
    ) {

        static final StreamCodec<FriendlyByteBuf, Row> CODEC = StreamCodec.of(
            (buf, row) -> {
                buf.writeUtf(row.name);
                buf.writeUtf(row.commandName);
                buf.writeUtf(row.identity.tag());
                buf.writeEnum(row.identity.color());
                buf.writeEnum(row.identity.emblem());
                buf.writeOptional(
                    row.identity.symbol(),
                    FriendlyByteBuf::writeEnum
                );
                buf.writeEnum(row.identity.symbolColor());
                buf.writeByte(row.identity.symbolX());
                buf.writeByte(row.identity.symbolY());
                buf.writeBoolean(row.isPublic);
                buf.writeUtf(row.master);
                buf.writeVarInt(row.members);
                buf.writeUtf(row.fee);
                buf.writeVarInt(row.commission);
                buf.writeUtf(row.charter);
                buf.writeVarLong(row.dues);
                buf.writeVarInt(row.paydayDays);
                buf.writeVarInt(row.grade);
            },
            buf -> new Row(
                buf.readUtf(),
                buf.readUtf(),
                new GuildIdentity(
                    buf.readUtf(),
                    buf.readEnum(GuildColor.class),
                    buf.readEnum(GuildEmblem.class),
                    buf.readOptional(symbol -> symbol.readEnum(GuildEmblem.class)),
                    buf.readEnum(GuildColor.class),
                    buf.readByte(),
                    buf.readByte()
                ),
                buf.readBoolean(),
                buf.readUtf(),
                buf.readVarInt(),
                buf.readUtf(),
                buf.readVarInt(),
                buf.readUtf(),
                buf.readVarLong(),
                buf.readVarInt(),
                buf.readVarInt()
            )
        );
    }

    public record Member(
        String name,
        GuildRank rank,
        int tier,
        boolean online,
        long quota,
        long handed,
        long shortfall
    ) {

        static final StreamCodec<FriendlyByteBuf, Member> CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8,
            Member::name,
            RANK_CODEC,
            Member::rank,
            ByteBufCodecs.VAR_INT,
            Member::tier,
            ByteBufCodecs.BOOL,
            Member::online,
            ByteBufCodecs.VAR_LONG,
            Member::quota,
            ByteBufCodecs.VAR_LONG,
            Member::handed,
            ByteBufCodecs.VAR_LONG,
            Member::shortfall,
            Member::new
        );
    }

    public record Entry(
        long day,
        String text,
        long change
    ) {

        static final StreamCodec<FriendlyByteBuf, Entry> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_LONG,
            Entry::day,
            ByteBufCodecs.STRING_UTF8,
            Entry::text,
            ByteBufCodecs.VAR_LONG,
            Entry::change,
            Entry::new
        );
    }

    public record Ledger(
        long memberPay,
        long builderPay,
        long officerPay,
        long daysLeft,
        List<Entry> history
    ) {

        public static final Ledger EMPTY = new Ledger(
            0L,
            0L,
            0L,
            0L,
            List.of()
        );

        static final StreamCodec<FriendlyByteBuf, Ledger> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_LONG,
            Ledger::memberPay,
            ByteBufCodecs.VAR_LONG,
            Ledger::builderPay,
            ByteBufCodecs.VAR_LONG,
            Ledger::officerPay,
            ByteBufCodecs.VAR_LONG,
            Ledger::daysLeft,
            Entry.CODEC.apply(ByteBufCodecs.list()),
            Ledger::history,
            Ledger::new
        );
    }

    public record Status(
        int claimsUsed,
        int claimLimit,
        boolean hasDepot,
        boolean hasPortal,
        boolean canSucceed,
        int charterLimit
    ) {

        static final StreamCodec<FriendlyByteBuf, Status> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT,
            Status::claimsUsed,
            ByteBufCodecs.VAR_INT,
            Status::claimLimit,
            ByteBufCodecs.BOOL,
            Status::hasDepot,
            ByteBufCodecs.BOOL,
            Status::hasPortal,
            ByteBufCodecs.BOOL,
            Status::canSucceed,
            ByteBufCodecs.VAR_INT,
            Status::charterLimit,
            Status::new
        );
    }

    public record Progress(
        String nextGrade,
        long quota,
        long handed,
        long shortfall,
        long penalty,
        long daysLeft
    ) {

        public static final Progress EMPTY = new Progress(
            "",
            0L,
            0L,
            0L,
            0L,
            0L
        );

        static final StreamCodec<FriendlyByteBuf, Progress> CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8,
            Progress::nextGrade,
            ByteBufCodecs.VAR_LONG,
            Progress::quota,
            ByteBufCodecs.VAR_LONG,
            Progress::handed,
            ByteBufCodecs.VAR_LONG,
            Progress::shortfall,
            ByteBufCodecs.VAR_LONG,
            Progress::penalty,
            ByteBufCodecs.VAR_LONG,
            Progress::daysLeft,
            Progress::new
        );
    }

    private static final StreamCodec<FriendlyByteBuf, GuildClear> CLEAR_CODEC = StreamCodec.composite(
        ByteBufCodecs.STRING_UTF8,
        GuildClear::dungeon,
        ByteBufCodecs.STRING_UTF8,
        GuildClear::difficulty,
        ByteBufCodecs.VAR_INT,
        GuildClear::count,
        GuildClear::new
    );

    public static final StreamCodec<RegistryFriendlyByteBuf, GuildMenuPayload> CODEC = StreamCodec.composite(
        Row.CODEC.apply(ByteBufCodecs.list()),
        GuildMenuPayload::guilds,
        ByteBufCodecs.VAR_INT,
        GuildMenuPayload::mine,
        ByteBufCodecs.optional(RANK_CODEC),
        GuildMenuPayload::rank,
        ByteBufCodecs.STRING_UTF8,
        GuildMenuPayload::treasury,
        Ledger.CODEC,
        GuildMenuPayload::ledger,
        Member.CODEC.apply(ByteBufCodecs.list()),
        GuildMenuPayload::members,
        ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()),
        GuildMenuPayload::banished,
        Status.CODEC,
        GuildMenuPayload::status,
        Progress.CODEC,
        GuildMenuPayload::progress,
        CLEAR_CODEC.apply(ByteBufCodecs.list()),
        GuildMenuPayload::clears,
        GuildMenuPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
