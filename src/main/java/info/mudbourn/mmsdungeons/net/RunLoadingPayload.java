package info.mudbourn.mmsdungeons.net;

import info.mudbourn.mmsdungeons.MmsDungeons;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record RunLoadingPayload(
    Stage stage,
    float progress,
    String dungeon,
    String difficulty
) implements CustomPacketPayload {

    private static final int MAX_NAME_LENGTH = 128;

    public static final Type<RunLoadingPayload> TYPE = new Type<>(MmsDungeons.id("run_loading"));

    public static final StreamCodec<RegistryFriendlyByteBuf, RunLoadingPayload> CODEC = StreamCodec.of(
        (buffer, payload) -> payload.write(buffer),
        RunLoadingPayload::read
    );

    public enum Stage {
        CLEARING,
        BUILDING,
        FILLING,
        DONE,
        CLOSED
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    private void write(FriendlyByteBuf buffer) {
        buffer.writeEnum(stage);

        buffer.writeFloat(progress);

        buffer.writeUtf(dungeon);

        buffer.writeUtf(difficulty);
    }

    private static RunLoadingPayload read(FriendlyByteBuf buffer) {
        return new RunLoadingPayload(
            buffer.readEnum(Stage.class),
            buffer.readFloat(),
            buffer.readUtf(MAX_NAME_LENGTH),
            buffer.readUtf(MAX_NAME_LENGTH)
        );
    }
}
