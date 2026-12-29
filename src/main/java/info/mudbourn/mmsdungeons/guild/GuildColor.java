package info.mudbourn.mmsdungeons.guild;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import net.minecraft.util.StringRepresentable;

public enum GuildColor implements StringRepresentable {
    WHITE(0xFFFFFF),
    CREAM(0xF3E3BE),
    SILVER(0xAEB6BF),
    GRAPHITE(0x6B7480),
    BLACK(0x1E2026),
    BROWN(0xA9713F),
    TAN(0xD2A679),
    CRIMSON(0xC22F4A),
    RED(0xF0524F),
    CORAL(0xFF8A75),
    ORANGE(0xF7943C),
    GOLD(0xF2C230),
    YELLOW(0xFFF06A),
    OLIVE(0xA3A83C),
    LIME(0x9BE04A),
    GREEN(0x45B65A),
    EMERALD(0x1FA67A),
    MINT(0x9CF0C6),
    TEAL(0x3CC4B0),
    CYAN(0x4FE3F2),
    SKY(0x63B9F5),
    BLUE(0x5C85F2),
    INDIGO(0x6A5CF0),
    PURPLE(0xA672F0),
    LAVENDER(0xCDB4FF),
    MAGENTA(0xE05BE0),
    PINK(0xF283C1),
    ROSE(0xFF6FA0);

    public static final EnumCodec<GuildColor> CODEC = StringRepresentable.fromEnum(GuildColor::values);
    public static final List<GuildColor> READABLE = Arrays.stream(values())
        .filter(color -> color != BLACK)
        .toList();

    public final int rgb;

    GuildColor(int rgb) {
        this.rgb = rgb;
    }

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }
}
