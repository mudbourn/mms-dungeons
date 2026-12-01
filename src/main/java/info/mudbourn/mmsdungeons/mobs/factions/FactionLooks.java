package info.mudbourn.mmsdungeons.mobs.factions;

import java.util.List;
import java.util.UUID;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

// The MMS Origins fur, tail and wings a faction member shows, the tail and wings picked from its id so they never change.
public final class FactionLooks {

    private static final List<String> FAIRY_WINGS = List.of("monarch_butterfly", "blue_butterfly", "cirno_wings", "pixie_wings", "slime_wings");
    private static final List<String> BEASTFOLK_TAILS = List.of("beastfolk_tail_fox", "beastfolk_tail_wolf");
    private static final List<String> FAIRY_WING_FURS = List.of("cirno_wings", "pixie_wings", "slime_wings");
    private static final List<String> AVIAN_WINGS = List.of(
        "feathered_wings",
        "vanilla_elytra",
        "golden_wings",
        "colored_wings",
        "paper_wings",
        "magic_wings",
        "flandre_wings",
        "ikaros_wings",
        "nymph_wings",
        "astraea_wings",
        "chaos_wings",
        "hiyori_wings",
        "melan_wings"
    );

    private FactionLooks() {
    }

    // The origin's fur, or a fairy's wing-matched fur.
    public static @Nullable Identifier fur(FactionOrigin origin, UUID id) {
        if (origin == FactionOrigin.NONE) {
            return null;
        }
        Identifier wing = wing(origin, id);
        if (origin == FactionOrigin.FAIRY && wing != null && FAIRY_WING_FURS.contains(wing.getPath())) {
            return Identifier.fromNamespaceAndPath("mms_origins", "fairy_" + wing.getPath().replace("_wings", ""));
        }
        return Identifier.fromNamespaceAndPath("mms_origins", origin.id());
    }

    // A beastfolk's tail.
    public static @Nullable Identifier tail(FactionOrigin origin, UUID id) {
        return origin == FactionOrigin.BEASTFOLK ? pick(BEASTFOLK_TAILS, id) : null;
    }

    // A fairy's or avian's wings, one of the options its players choose from.
    public static @Nullable Identifier wing(FactionOrigin origin, UUID id) {
        return switch (origin) {
            case FAIRY -> pick(FAIRY_WINGS, id);
            case AVIAN -> pick(AVIAN_WINGS, id);
            default -> null;
        };
    }

    private static Identifier pick(List<String> options, UUID id) {
        return Identifier.fromNamespaceAndPath("mms_origins", options.get(Math.floorMod(id.hashCode(), options.size())));
    }
}
