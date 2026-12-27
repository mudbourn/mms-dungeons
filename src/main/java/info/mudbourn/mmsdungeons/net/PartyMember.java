package info.mudbourn.mmsdungeons.net;

import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;

public record PartyMember(
    UUID id,
    String name,
    float health,
    float maxHealth,
    int food,
    int armor,
    double x,
    double y,
    double z,
    Identifier dimension,
    boolean ghost,
    float charge
) {

    public static final StreamCodec<RegistryFriendlyByteBuf, PartyMember> CODEC = StreamCodec.of(
        (buffer, member) -> member.write(buffer),
        PartyMember::read
    );

    private void write(RegistryFriendlyByteBuf buffer) {
        UUIDUtil.STREAM_CODEC.encode(
            buffer,
            id
        );
        ByteBufCodecs.STRING_UTF8.encode(
            buffer,
            name
        );
        buffer.writeFloat(health);
        buffer.writeFloat(maxHealth);
        buffer.writeVarInt(food);
        buffer.writeVarInt(armor);
        buffer.writeDouble(x);
        buffer.writeDouble(y);
        buffer.writeDouble(z);
        Identifier.STREAM_CODEC.encode(
            buffer,
            dimension
        );
        buffer.writeBoolean(ghost);
        buffer.writeFloat(charge);
    }

    private static PartyMember read(RegistryFriendlyByteBuf buffer) {
        return new PartyMember(
            UUIDUtil.STREAM_CODEC.decode(buffer),
            ByteBufCodecs.STRING_UTF8.decode(buffer),
            buffer.readFloat(),
            buffer.readFloat(),
            buffer.readVarInt(),
            buffer.readVarInt(),
            buffer.readDouble(),
            buffer.readDouble(),
            buffer.readDouble(),
            Identifier.STREAM_CODEC.decode(buffer),
            buffer.readBoolean(),
            buffer.readFloat()
        );
    }
}
