package info.mudbourn.mmsdungeons.mobs.kobolds;

import net.minecraft.resources.Identifier;

// Registers the Kobolds content: mobs, items, skulls, sounds, potions and the events that tie them together.
public final class Kobolds {

    public static final String NAMESPACE = "kobolds";

    private Kobolds() {
    }

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(NAMESPACE, path);
    }

    public static void register() {
        KoboldSounds.register();
        KoboldPotions.register();
        KoboldBlocks.register();
        KoboldMobs.register();
        KoboldItems.register();
        KoboldEvents.register();
        KoboldWork.register();
    }
}
