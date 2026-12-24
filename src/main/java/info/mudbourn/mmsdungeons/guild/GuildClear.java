package info.mudbourn.mmsdungeons.guild;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

public record GuildClear(
    String dungeon,
    String difficulty,
    int count
) {

    static final Codec<GuildClear> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Codec.STRING
            .fieldOf("dungeon")
            .forGetter(GuildClear::dungeon),
        Codec.STRING
            .fieldOf("difficulty")
            .forGetter(GuildClear::difficulty),
        Codec.INT
            .fieldOf("count")
            .forGetter(GuildClear::count)
    ).apply(
        instance,
        GuildClear::new
    ));
}
