package info.mudbourn.mmsdungeons.guild;

import info.mudbourn.mmsdungeons.MmsDungeons;
import java.util.Locale;
import net.minecraft.resources.Identifier;
import net.minecraft.util.StringRepresentable;

public enum GuildEmblem implements StringRepresentable {
    SHIELD,
    ROUND,
    SQUARE,
    DIAMOND,
    BANNER,
    RING,
    CROSS,
    SALTIRE,
    CHEVRON,
    GEAR,
    TOWER,
    STAR,
    SUN,
    MOON,
    FLAME,
    DROP,
    SNOW,
    BOLT,
    MOUNTAIN,
    WAVE,
    LEAF,
    TREE,
    ROSE,
    SWORD,
    AXE,
    BOW,
    HAMMER,
    PICK,
    CROWN,
    SKULL,
    EYE,
    HEART,
    WING,
    PAW,
    KEY,
    ANCHOR,
    CHALICE,
    COIN;

    public static final EnumCodec<GuildEmblem> CODEC = StringRepresentable.fromEnum(GuildEmblem::values);

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }

    public Identifier sprite() {
        return MmsDungeons.id("guild/emblem/" + getSerializedName());
    }

    public Identifier smallSprite() {
        return MmsDungeons.id("guild/emblem/small/" + getSerializedName());
    }
}
