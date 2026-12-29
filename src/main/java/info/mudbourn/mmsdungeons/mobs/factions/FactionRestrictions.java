package info.mudbourn.mmsdungeons.mobs.factions;

import info.mudbourn.mmsrestrict.Layer;
import info.mudbourn.mmsrestrict.RestrictApi;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class FactionRestrictions {

    private static final boolean RESTRICT = FabricLoader.getInstance().isModLoaded("mms_restrict");

    private FactionRestrictions() {
    }

    public static boolean allowed(Item item) {
        return allowed(new ItemStack(item));
    }

    public static boolean allowed(ItemStack stack) {
        return !RESTRICT || !RestrictApi.isRestricted(Layer.OBTAIN, stack);
    }
}
