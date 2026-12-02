package info.mudbourn.mmsdungeons.mobs.orpiment;

import net.minecraft.resources.Identifier;

// Registers the Orpiment content: sounds, effects, fluids, blocks, mobs, items and the worldgen features that tie them together.
public final class Orpiment {

    public static final String NAMESPACE = "orpiment";

    private Orpiment() {
    }

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(NAMESPACE, path);
    }

    public static void register() {
        OrpimentSounds.register();
        OrpimentEffects.register();
        OrpimentParticles.register();
        OrpimentFluids.register();
        OrpimentBlocks.register();
        OrpimentMobs.register();
        OrpimentItems.register();
        OrpimentFeatures.register();
    }
}
