package info.mudbourn.mmsdungeons.net;

import info.mudbourn.mmsdungeons.locator.LocatorTarget;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ByIdMap;

public record LocatorPick(
    LocatorTarget.Kind kind,
    Identifier id
) {

    public static final int MAX = 512;

    static final StreamCodec<ByteBuf, LocatorTarget.Kind> KIND_CODEC = ByteBufCodecs.idMapper(
        ByIdMap.continuous(
            LocatorTarget.Kind::ordinal,
            LocatorTarget.Kind.values(),
            ByIdMap.OutOfBoundsStrategy.CLAMP
        ),
        LocatorTarget.Kind::ordinal
    );

    public static final StreamCodec<ByteBuf, LocatorPick> CODEC = StreamCodec.composite(
        KIND_CODEC,
        LocatorPick::kind,
        Identifier.STREAM_CODEC,
        LocatorPick::id,
        LocatorPick::new
    );
}
