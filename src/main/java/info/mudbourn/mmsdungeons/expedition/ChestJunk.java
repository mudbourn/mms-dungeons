package info.mudbourn.mmsdungeons.expedition;

import info.mudbourn.mmsdungeons.MmsDungeons;
import info.mudbourn.mmsdungeons.config.FeaturesConfig;
import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;

final class ChestJunk {

    private static final TagKey<Item> JUNK = TagKey.create(
        Registries.ITEM,
        MmsDungeons.id("expedition_junk")
    );

    private ChestJunk() {
    }

    static void register() {
        LootTableEvents.MODIFY_DROPS.register((table, context, drops) -> {
            if (table.unwrapKey().filter(key -> isChest(key.identifier())).isEmpty()) {
                return;
            }

            double kept = FeaturesConfig.get().chestJunkShare;

            drops.removeIf(stack -> stack.is(JUNK) && context.getRandom().nextDouble() >= kept);
        });
    }

    private static boolean isChest(Identifier table) {
        return table.getNamespace().equals("dungeonz") && table.getPath().startsWith("chests/");
    }
}
