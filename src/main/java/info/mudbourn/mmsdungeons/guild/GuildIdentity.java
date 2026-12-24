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
    GuildColor symbolColor
) {

    public static final int MIN_TAG_LENGTH = 2;
    public static final int MAX_TAG_LENGTH = 5;

    private static final int DEFAULT_TAG_LENGTH = 4;
    private static final String NAMELESS_TAG = "GUILD";
    private static final String STEP_BACK = "\u200c";
    private static final FontDescription OVERLAP = new FontDescription.Resource(MmsDungeons.id("overlap"));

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
            .forGetter(GuildIdentity::symbolColor)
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
            GuildColor.BLUE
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
            symbolColor
        );
    }

    GuildIdentity withColor(GuildColor next) {
        return new GuildIdentity(
            tag,
            next,
            emblem,
            symbol,
            symbolColor
        );
    }

    GuildIdentity withEmblem(GuildEmblem next) {
        return new GuildIdentity(
            tag,
            color,
            next,
            symbol,
            symbolColor
        );
    }

    GuildIdentity withSymbol(Optional<GuildEmblem> next) {
        return new GuildIdentity(
            tag,
            color,
            emblem,
            next,
            symbolColor
        );
    }

    GuildIdentity withSymbolColor(GuildColor next) {
        return new GuildIdentity(
            tag,
            color,
            emblem,
            symbol,
            next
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

    public MutableComponent badge() {
        MutableComponent badge = Component.literal("[").append(glyph(emblem.sprite()));

        symbol.ifPresent(icon -> badge
            .append(Component.literal(STEP_BACK).withStyle(style -> style.withFont(OVERLAP)))
            .append(glyph(icon.smallSprite())
                .withColor(symbolColor.rgb)
                .withoutShadow()));

        return badge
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
