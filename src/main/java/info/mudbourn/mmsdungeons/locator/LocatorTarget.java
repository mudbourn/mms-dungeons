package info.mudbourn.mmsdungeons.locator;

import info.mudbourn.mmsdungeons.MmsDungeons;
import info.mudbourn.mmsdungeons.party.Parties;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.structure.Structure;
import org.jspecify.annotations.Nullable;

public record LocatorTarget(
    Kind kind,
    Identifier id,
    TagKey<Structure> structures,
    ResourceKey<Structure> structure,
    ResourceKey<Biome> biome,
    String name
) {

    private static final String BODY_PREFIX = "body/";

    public enum Kind {
        PRESET,
        STRUCTURE,
        BIOME,
        BOSS,
        EXIT,
        BODY;

        public static Kind byName(String name) {
            for (Kind kind : values()) {
                if (kind.name().equalsIgnoreCase(name)) {
                    return kind;
                }
            }

            return null;
        }
    }

    public static LocatorTarget presetStructure(String name) {
        return new LocatorTarget(
            Kind.PRESET,
            MmsDungeons.id(name),
            TagKey.create(
                Registries.STRUCTURE,
                MmsDungeons.id("locator/" + name)
            ),
            null,
            null,
            ""
        );
    }

    public static LocatorTarget presetBiome(String name) {
        return new LocatorTarget(
            Kind.PRESET,
            MmsDungeons.id(name),
            null,
            null,
            ResourceKey.create(
                Registries.BIOME,
                Identifier.fromNamespaceAndPath(
                    "alexscaves",
                    name
                )
            ),
            ""
        );
    }

    public static LocatorTarget boss() {
        return live(
            Kind.BOSS,
            MmsDungeons.id("boss"),
            ""
        );
    }

    public static LocatorTarget wayOut() {
        return live(
            Kind.EXIT,
            MmsDungeons.id("way_out"),
            ""
        );
    }

    public static LocatorTarget body(
        UUID owner,
        String name
    ) {
        return body(
            MmsDungeons.id(BODY_PREFIX + owner),
            name
        );
    }

    public static LocatorTarget body(
        Identifier id,
        String name
    ) {
        return live(
            Kind.BODY,
            id,
            name
        );
    }

    public static @Nullable LocatorTarget single(
        Kind kind,
        Identifier id
    ) {
        return switch (kind) {
            case STRUCTURE -> new LocatorTarget(
                kind,
                id,
                null,
                ResourceKey.create(
                    Registries.STRUCTURE,
                    id
                ),
                null,
                ""
            );
            case BIOME -> new LocatorTarget(
                kind,
                id,
                null,
                null,
                ResourceKey.create(
                    Registries.BIOME,
                    id
                ),
                ""
            );
            case PRESET -> Locators.preset(id);
            case BOSS -> boss();
            case EXIT -> wayOut();
            case BODY -> {
                UUID owner = ownerOf(id);

                yield owner == null
                    ? null
                    : body(
                        id,
                        Parties.data().nameOf(owner)
                    );
            }
        };
    }

    public static @Nullable UUID ownerOf(Identifier id) {
        if (!id.getPath().startsWith(BODY_PREFIX)) {
            return null;
        }

        try {
            return UUID.fromString(id.getPath().substring(BODY_PREFIX.length()));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public @Nullable UUID owner() {
        return ownerOf(id);
    }

    public Component label() {
        return switch (kind) {
            case PRESET, BOSS, EXIT -> Component.translatable("locator.mms_dungeons.target." + id.getPath());
            case BODY -> Component.translatable(
                "locator.mms_dungeons.target.body",
                name
            );
            case STRUCTURE -> displayName(
                true,
                id
            );
            case BIOME -> displayName(
                false,
                id
            );
        };
    }

    public static Component displayName(
        boolean structure,
        Identifier id
    ) {
        String key = (structure ? "structure." : "biome.") + id.getNamespace() + "." + id.getPath().replace('/', '.');

        return Component.translatableWithFallback(
            key,
            pretty(id.getPath())
        );
    }

    private static LocatorTarget live(
        Kind kind,
        Identifier id,
        String name
    ) {
        return new LocatorTarget(
            kind,
            id,
            null,
            null,
            null,
            name
        );
    }

    private static String pretty(String path) {
        String name = path.substring(path.lastIndexOf('/') + 1);

        StringBuilder out = new StringBuilder();

        for (String word : name.split("_")) {
            if (word.isEmpty()) {
                continue;
            }

            if (out.length() > 0) {
                out.append(' ');
            }

            out.append(word.substring(0, 1).toUpperCase(Locale.ROOT)).append(word.substring(1));
        }

        return out.toString();
    }
}
