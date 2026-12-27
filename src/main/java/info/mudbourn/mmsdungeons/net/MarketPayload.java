package info.mudbourn.mmsdungeons.net;

import info.mudbourn.mmsdungeons.MmsDungeons;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record MarketPayload(
    UUID guild,
    boolean trader,
    boolean officer,
    Terms terms,
    List<Row> rows,
    List<String> deal,
    int dealId,
    String notice,
    boolean failed
) implements CustomPacketPayload {

    public record Terms(
        boolean council,
        int share,
        int penaltyPercent,
        long reserve,
        long treasury,
        long quota,
        long handed,
        long shortfall,
        long penalty,
        long daysLeft
    ) {

        static final StreamCodec<RegistryFriendlyByteBuf, Terms> CODEC = StreamCodec.of(
            (buffer, terms) -> {
                buffer.writeBoolean(terms.council);
                buffer.writeVarInt(terms.share);
                buffer.writeVarInt(terms.penaltyPercent);
                buffer.writeVarLong(terms.reserve);
                buffer.writeVarLong(terms.treasury);
                buffer.writeVarLong(terms.quota);
                buffer.writeVarLong(terms.handed);
                buffer.writeVarLong(terms.shortfall);
                buffer.writeVarLong(terms.penalty);
                buffer.writeVarLong(terms.daysLeft);
            },
            buffer -> new Terms(
                buffer.readBoolean(),
                buffer.readVarInt(),
                buffer.readVarInt(),
                buffer.readVarLong(),
                buffer.readVarLong(),
                buffer.readVarLong(),
                buffer.readVarLong(),
                buffer.readVarLong(),
                buffer.readVarLong(),
                buffer.readVarLong()
            )
        );
    }

    public record Row(
        String item,
        long worth,
        long share,
        int carried,
        int inDepot,
        long stock,
        boolean kept,
        int limit,
        long wantedPrice,
        int wanted,
        long buyPrice,
        boolean always
    ) {

        static final StreamCodec<RegistryFriendlyByteBuf, Row> CODEC = StreamCodec.of(
            (buffer, row) -> {
                buffer.writeUtf(row.item);
                buffer.writeVarLong(row.worth);
                buffer.writeVarLong(row.share);
                buffer.writeVarInt(row.carried);
                buffer.writeVarInt(row.inDepot);
                buffer.writeVarLong(row.stock);
                buffer.writeBoolean(row.kept);
                buffer.writeVarInt(row.limit);
                buffer.writeVarLong(row.wantedPrice);
                buffer.writeVarInt(row.wanted);
                buffer.writeVarLong(row.buyPrice);
                buffer.writeBoolean(row.always);
            },
            buffer -> new Row(
                buffer.readUtf(),
                buffer.readVarLong(),
                buffer.readVarLong(),
                buffer.readVarInt(),
                buffer.readVarInt(),
                buffer.readVarLong(),
                buffer.readBoolean(),
                buffer.readVarInt(),
                buffer.readVarLong(),
                buffer.readVarInt(),
                buffer.readVarLong(),
                buffer.readBoolean()
            )
        );
    }

    public static final CustomPacketPayload.Type<MarketPayload> TYPE =
        new CustomPacketPayload.Type<>(MmsDungeons.id("market"));

    public static final StreamCodec<RegistryFriendlyByteBuf, MarketPayload> CODEC = StreamCodec.of(
        (buffer, payload) -> {
            UUIDUtil.STREAM_CODEC.encode(
                buffer,
                payload.guild
            );
            buffer.writeBoolean(payload.trader);
            buffer.writeBoolean(payload.officer);
            Terms.CODEC.encode(
                buffer,
                payload.terms
            );
            Row.CODEC.apply(ByteBufCodecs.list()).encode(
                buffer,
                payload.rows
            );
            ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()).encode(
                buffer,
                payload.deal
            );
            buffer.writeVarInt(payload.dealId);
            buffer.writeUtf(payload.notice);
            buffer.writeBoolean(payload.failed);
        },
        buffer -> new MarketPayload(
            UUIDUtil.STREAM_CODEC.decode(buffer),
            buffer.readBoolean(),
            buffer.readBoolean(),
            Terms.CODEC.decode(buffer),
            Row.CODEC.apply(ByteBufCodecs.list()).decode(buffer),
            ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()).decode(buffer),
            buffer.readVarInt(),
            buffer.readUtf(),
            buffer.readBoolean()
        )
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
