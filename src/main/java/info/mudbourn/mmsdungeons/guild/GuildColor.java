package info.mudbourn.mmsdungeons.guild;

import java.util.Locale;
import net.minecraft.util.StringRepresentable;

public enum GuildColor implements StringRepresentable {
    WHITE(0xFFFFFF),
    SILVER(0xAEB6BF),
    RED(0xF0524F),
    ORANGE(0xF7943C),
    GOLD(0xF2C230),
    LIME(0x9BE04A),
    GREEN(0x45B65A),
    TEAL(0x3CC4B0),
    SKY(0x63B9F5),
    BLUE(0x5C85F2),
    PURPLE(0xA672F0),
    PINK(0xF283C1);

    public static final EnumCodec<GuildColor> CODEC = StringRepresentable.fromEnum(GuildColor::values);

    public final int rgb;

    GuildColor(int rgb) {
        this.rgb = rgb;
    }

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }
}
