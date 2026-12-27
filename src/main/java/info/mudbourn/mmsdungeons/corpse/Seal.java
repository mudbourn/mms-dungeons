package info.mudbourn.mmsdungeons.corpse;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

public record Seal(
    UUID corpse,
    UUID token,
    String owner,
    long drifts
) {

    static final Codec<Seal> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        UUIDUtil.CODEC.fieldOf("corpse").forGetter(Seal::corpse),
        UUIDUtil.CODEC.fieldOf("token").forGetter(Seal::token),
        Codec.STRING.fieldOf("owner").forGetter(Seal::owner),
        Codec.LONG.fieldOf("drifts").forGetter(Seal::drifts)
    ).apply(
        instance,
        Seal::new
    ));

    static final StreamCodec<ByteBuf, Seal> STREAM_CODEC = StreamCodec.composite(
        UUIDUtil.STREAM_CODEC,
        Seal::corpse,
        UUIDUtil.STREAM_CODEC,
        Seal::token,
        ByteBufCodecs.STRING_UTF8,
        Seal::owner,
        ByteBufCodecs.VAR_LONG,
        Seal::drifts,
        Seal::new
    );

    Seal with(
        UUID next,
        long deadline
    ) {
        return new Seal(
            corpse,
            next,
            owner,
            deadline
        );
    }
}
