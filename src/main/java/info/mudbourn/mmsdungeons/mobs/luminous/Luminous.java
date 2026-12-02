package info.mudbourn.mmsdungeons.mobs.luminous;

import net.minecraft.resources.Identifier;

// Registers the Luminous Monsters content: sounds, effects, mobs, items and the hit effects.
public final class Luminous {

    public static final String NAMESPACE = "luminous_monsters";

    private Luminous() {
    }

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(NAMESPACE, path);
    }

    public static void register() {
        LuminousSounds.register();
        LuminousEffects.register();
        LuminousMobs.register();
        LuminousItems.register();
        LuminousEvents.register();
    }
}
