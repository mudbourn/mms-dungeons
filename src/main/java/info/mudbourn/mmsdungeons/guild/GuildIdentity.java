package info.mudbourn.mmsdungeons.guild;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import info.mudbourn.mmsdungeons.MmsDungeons;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.data.AtlasIds;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.objects.AtlasSprite;
import net.minecraft.resources.Identifier;

public record GuildIdentity(
    String tag,
    GuildColor color,
    GuildEmblem emblem,
    Optional<GuildEmblem> symbol,
    GuildColor symbolColor,
    int symbolX,
    int symbolY
) {

    public static final int MIN_TAG_LENGTH = 2;
    public static final int MAX_TAG_LENGTH = 5;
    public static final int MAX_SYMBOL_OFFSET = 3;

    private static final int DEFAULT_TAG_LENGTH = 4;
    private static final String NAMELESS_TAG = "GUILD";
    private static final int EMBLEM_ADVANCE = 8;
    private static final int SYMBOL_ADVANCE = 9;
    private static final String STEP_FORWARD = "\u200b";
    private static final String STEP_BACK = "\u200c";

    private static final Codec<Integer> SYMBOL_OFFSET = Codec.intRange(
        -MAX_SYMBOL_OFFSET,
        MAX_SYMBOL_OFFSET
    );

    public static final Codec<GuildIdentity> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Codec.STRING
            .fieldOf("tag")
            .forGetter(GuildIdentity::tag),
        GuildColor.CODEC
            .fieldOf("color")
            .forGetter(GuildIdentity::color),
        GuildEmblem.CODEC
            .fieldOf("emblem")
            .forGetter(GuildIdentity::emblem),
        GuildEmblem.CODEC
            .optionalFieldOf("symbol")
            .forGetter(GuildIdentity::symbol),
        GuildColor.CODEC
            .fieldOf("symbol_color")
            .forGetter(GuildIdentity::symbolColor),
        SYMBOL_OFFSET
            .optionalFieldOf(
                "symbol_x",
                0
            )
            .forGetter(GuildIdentity::symbolX),
        SYMBOL_OFFSET
            .optionalFieldOf(
                "symbol_y",
                0
            )
            .forGetter(GuildIdentity::symbolY)
    ).apply(
        instance,
        GuildIdentity::new
    ));

    static GuildIdentity of(String guildName) {
        String letters = guildName.replaceAll(
            "[^A-Za-z0-9]",
            ""
        );
        String tag = letters.length() < MIN_TAG_LENGTH ? NAMELESS_TAG : letters.substring(
            0,
            Math.min(
                DEFAULT_TAG_LENGTH,
                letters.length()
            )
        );

        return new GuildIdentity(
            tag.toUpperCase(Locale.ROOT),
            GuildColor.WHITE,
            GuildEmblem.SHIELD,
            Optional.empty(),
            GuildColor.BLUE,
            0,
            0
        );
    }

    public static boolean validTag(String tag) {
        return tag.length() >= MIN_TAG_LENGTH && tag.length() <= MAX_TAG_LENGTH && tag.matches("[A-Za-z0-9]+");
    }

    GuildIdentity withTag(String next) {
        return new GuildIdentity(
            next,
            color,
            emblem,
            symbol,
            symbolColor,
            symbolX,
            symbolY
        );
    }

    GuildIdentity withColor(GuildColor next) {
        return new GuildIdentity(
            tag,
            next,
            emblem,
            symbol,
            symbolColor,
            symbolX,
            symbolY
        );
    }

    GuildIdentity withEmblem(GuildEmblem next) {
        return new GuildIdentity(
            tag,
            color,
            next,
            symbol,
            symbolColor,
            symbolX,
            symbolY
        );
    }

    GuildIdentity withSymbol(Optional<GuildEmblem> next) {
        return new GuildIdentity(
            tag,
            color,
            emblem,
            next,
            symbolColor,
            symbolX,
            symbolY
        );
    }

    GuildIdentity withSymbolColor(GuildColor next) {
        return new GuildIdentity(
            tag,
            color,
            emblem,
            symbol,
            next,
            symbolX,
            symbolY
        );
    }

    GuildIdentity withSymbolAt(
        int x,
        int y
    ) {
        return new GuildIdentity(
            tag,
            color,
            emblem,
            symbol,
            symbolColor,
            x,
            y
        );
    }

    boolean symbolHidden() {
        return symbol.isPresent() && symbolColor == color;
    }

    public static MutableComponent glyph(Identifier sprite) {
        return Component.object(
            new AtlasSprite(
                AtlasIds.GUI,
                sprite
            ),
            CommonComponents.EMPTY
        );
    }

    public MutableComponent icon() {
        MutableComponent icon = Component.empty()
            .append(glyph(emblem.sprite()))
            .withColor(color.rgb);

        symbol.ifPresent(over -> icon.append(symbolLayer(over)));

        return icon;
    }

    private Component symbolLayer(GuildEmblem over) {
        FontDescription font = new FontDescription.Resource(MmsDungeons.id("symbol/" + symbolY));
        String text = step(symbolX - EMBLEM_ADVANCE)
            + over.symbolGlyph()
            + step(EMBLEM_ADVANCE - SYMBOL_ADVANCE - symbolX);

        return Component.literal(text)
            .withStyle(style -> style.withFont(font))
            .withColor(symbolColor.rgb)
            .withoutShadow();
    }

    private static String step(int pixels) {
        return (pixels < 0 ? STEP_BACK : STEP_FORWARD).repeat(Math.abs(pixels));
    }

    public MutableComponent badge() {
        return Component.literal("[")
            .append(icon())
            .append(" " + tag + "]")
            .withColor(color.rgb);
    }

    MutableComponent label(
        String guildName,
        Component name
    ) {
        HoverEvent hover = new HoverEvent.ShowText(Component.literal(guildName));

        return Component.empty()
            .append(badge().withStyle(style -> style.withHoverEvent(hover)))
            .append(CommonComponents.SPACE)
            .append(name);
    }
}
