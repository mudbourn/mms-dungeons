package info.mudbourn.mmsdungeons.ghost;

import java.util.Set;
import net.minecraft.resources.Identifier;

public final class GhostPayloads {

    private static final Set<String> MODS = Set.of(
        "absolutrevive",
        "apoli",
        "mms_arsenal",
        "mms_combat",
        "mms_economy",
        "mms_origins"
    );
    private static final Set<Identifier> ACTIONS = Set.of(
        Identifier.fromNamespaceAndPath("mms_compat", "worn_possession"),
        Identifier.fromNamespaceAndPath("mms_gameplay", "mount_call"),
        Identifier.fromNamespaceAndPath("mms_tweaks", "self_revive")
    );

    private GhostPayloads() {
    }

    public static boolean refused(Identifier id) {
        return MODS.contains(id.getNamespace()) || ACTIONS.contains(id);
    }
}
