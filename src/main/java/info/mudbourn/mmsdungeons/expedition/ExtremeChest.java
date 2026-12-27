package info.mudbourn.mmsdungeons.expedition;

import info.mudbourn.mmsdungeons.MmsDungeons;
import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.entries.TagEntry;

final class ExtremeChest {

    private static final Identifier BOSS_TABLE =
        Identifier.fromNamespaceAndPath("dungeonz", "chests/temple_dungeon_extreme_boss_loot");

    private static final TagKey<Item> PIECES = TagKey.create(
        Registries.ITEM,
        MmsDungeons.id("extreme_boss_pieces")
    );

    private ExtremeChest() {
    }

    static void register() {
        LootTableEvents.MODIFY.register((key, table, source, registries) -> {
            if (key.identifier().equals(BOSS_TABLE)) {
                table.withPool(LootPool.lootPool().add(TagEntry.expandTag(
                    registries.lookupOrThrow(Registries.ITEM).getOrThrow(PIECES)
                )));
            }
        });
    }
}
