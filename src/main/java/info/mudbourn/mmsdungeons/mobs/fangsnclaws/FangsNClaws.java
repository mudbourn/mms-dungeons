package info.mudbourn.mmsdungeons.mobs.fangsnclaws;

import net.minecraft.resources.Identifier;

// Registers the Fangs 'n Claws content.
public final class FangsNClaws {

    public static final String NAMESPACE = "fangs_n_claws";

    private FangsNClaws() {
    }

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(NAMESPACE, path);
    }

    public static void register() {
        FangsNClawsSounds.register();
        FangsNClawsEffects.register();
        FangsNClawsMobs.register();
        FangsNClawsBlocks.register();
        FangsNClawsItems.register();
        FangsNClawsArmor.register();
        FangsNClawsSpawns.register();
        NightmareFear.register();
        MimicChests.register();
        TotemOfFrost.register();
    }
}
