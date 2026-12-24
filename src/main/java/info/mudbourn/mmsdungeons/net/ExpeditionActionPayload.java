package info.mudbourn.mmsdungeons.net;

import info.mudbourn.mmsdungeons.MmsDungeons;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record ExpeditionActionPayload(
    Action action,
    String dungeon,
    String difficulty
) implements CustomPacketPayload {

    private static final int MAX_DUNGEON_LENGTH = 128;
    private static final int MAX_DIFFICULTY_LENGTH = 64;

    public static final Type<ExpeditionActionPayload> TYPE = new Type<>(MmsDungeons.id("expedition_action"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ExpeditionActionPayload> CODEC = StreamCodec.of(
        (buffer, payload) -> payload.write(buffer),
        ExpeditionActionPayload::read
    );

    public enum Action {
        START,
        JOIN,
        CAVERNS
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    private void write(FriendlyByteBuf buffer) {
        buffer.writeEnum(action);

        buffer.writeUtf(dungeon);

        buffer.writeUtf(difficulty);
    }

    private static ExpeditionActionPayload read(FriendlyByteBuf buffer) {
        return new ExpeditionActionPayload(
            buffer.readEnum(Action.class),
            buffer.readUtf(MAX_DUNGEON_LENGTH),
            buffer.readUtf(MAX_DIFFICULTY_LENGTH)
        );
    }
}
