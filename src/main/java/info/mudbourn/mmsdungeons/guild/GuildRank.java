package info.mudbourn.mmsdungeons.guild;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

public enum GuildRank implements StringRepresentable {
    MEMBER(
        "member",
        "Member"
    ),
    BUILDER(
        "builder",
        "Builder"
    ),
    OFFICER(
        "officer",
        "Officer"
    ),
    GUILDMASTER(
        "guildmaster",
        "Guildmaster"
    );

    public static final Codec<GuildRank> CODEC = StringRepresentable.fromEnum(GuildRank::values);

    private final String id;
    private final String label;

    GuildRank(
        String id,
        String label
    ) {
        this.id = id;
        this.label = label;
    }

    @Override
    public String getSerializedName() {
        return id;
    }

    public String label() {
        return label;
    }

    public boolean atLeast(GuildRank needed) {
        return compareTo(needed) >= 0;
    }
}
