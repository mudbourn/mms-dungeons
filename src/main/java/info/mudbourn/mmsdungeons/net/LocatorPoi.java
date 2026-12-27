package info.mudbourn.mmsdungeons.net;

import info.mudbourn.mmsdungeons.locator.LocatorTarget;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;

public record LocatorPoi(
    LocatorTarget.Kind kind,
    Identifier id,
    int regions,
    String name
) {

    public static final StreamCodec<ByteBuf, LocatorPoi> CODEC = StreamCodec.composite(
        LocatorPick.KIND_CODEC,
        LocatorPoi::kind,
        Identifier.STREAM_CODEC,
        LocatorPoi::id,
        ByteBufCodecs.VAR_INT,
        LocatorPoi::regions,
        ByteBufCodecs.STRING_UTF8,
        LocatorPoi::name,
        LocatorPoi::new
    );
}
