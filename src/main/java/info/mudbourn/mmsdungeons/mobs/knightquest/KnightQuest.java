package info.mudbourn.mmsdungeons.mobs.knightquest;

import net.minecraft.resources.Identifier;

// Registers the Knight Quest content: sounds, blocks, mobs and items.
public final class KnightQuest {

    public static final String NAMESPACE = "knightquest";

    private KnightQuest() {
    }

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(NAMESPACE, path);
    }

    public static void register() {
        KnightQuestSounds.register();
        KnightQuestBlocks.register();
        KnightQuestMobs.register();
        KnightQuestItems.register();
    }
}
