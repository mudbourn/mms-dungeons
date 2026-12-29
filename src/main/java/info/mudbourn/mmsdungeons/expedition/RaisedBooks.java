package info.mudbourn.mmsdungeons.expedition;

import info.mudbourn.mmsdungeons.MmsDungeons;
import info.mudbourn.mmsdungeons.config.FeaturesConfig;
import java.util.List;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootTable;

public final class RaisedBooks {

    private static final TagKey<Enchantment> BY_ONE = TagKey.create(
        Registries.ENCHANTMENT,
        MmsDungeons.id("raised_by_one")
    );
    private static final TagKey<Enchantment> BY_TWO = TagKey.create(
        Registries.ENCHANTMENT,
        MmsDungeons.id("raised_by_two")
    );

    private static final TagKey<Enchantment> ESSENTIAL = TagKey.create(
        Registries.ENCHANTMENT,
        MmsDungeons.id("raised_essential")
    );

    private RaisedBooks() {
    }

    static void register() {
        LootTableEvents.MODIFY_DROPS.register((table, context, drops) -> table.unwrapKey().ifPresent(key -> offer(
            key.identifier(),
            context,
            drops
        )));
    }

    private static void offer(
        Identifier table,
        LootContext context,
        List<ItemStack> drops
    ) {
        FeaturesConfig config = FeaturesConfig.get();

        if (table.getNamespace().equals(MmsDungeons.MOD_ID) && table.getPath().endsWith("_middle_boss_loot")) {
            roll(
                config.raisedBookChanceB,
                config.raisedBookTopShareB,
                context,
                drops
            );
        }

        if (!table.getNamespace().equals("dungeonz") || insideMiddle(
            table,
            context
        )) {
            return;
        }

        if (table.getPath().endsWith("_hard_boss_loot")) {
            roll(
                config.raisedBookChanceA,
                config.raisedBookTopShareA,
                context,
                drops
            );
        } else if (table.getPath().endsWith("_extreme_boss_loot")) {
            roll(
                config.raisedBookChanceS,
                config.raisedBookTopShareS,
                context,
                drops
            );
        }
    }

    private static boolean insideMiddle(
        Identifier table,
        LootContext context
    ) {
        ResourceKey<LootTable> middle = ResourceKey.create(
            Registries.LOOT_TABLE,
            MmsDungeons.id(table.getPath().replace(
                "_hard_boss_loot",
                "_middle_boss_loot"
            ))
        );

        return context.getResolver()
            .get(middle)
            .map(holder -> context.hasVisitedElement(LootContext.createVisitedEntry(holder.value())))
            .orElse(false);
    }

    private static void roll(
        double chance,
        double topShare,
        LootContext context,
        List<ItemStack> drops
    ) {
        RandomSource random = context.getRandom();

        if (random.nextDouble() >= chance) {
            return;
        }

        var enchantments = context.getLevel()
            .registryAccess()
            .lookupOrThrow(Registries.ENCHANTMENT);
        Stream<TagKey<Enchantment>> tags = random.nextDouble() < FeaturesConfig.get().raisedBookEssentialShare
            ? Stream.of(ESSENTIAL)
            : Stream.of(
                BY_ONE,
                BY_TWO
            );
        List<Holder<Enchantment>> raised = tags
            .flatMap(tag -> enchantments.get(tag).stream())
            .flatMap(tag -> tag.stream())
            .distinct()
            .toList();

        if (raised.isEmpty()) {
            return;
        }

        Holder<Enchantment> enchantment = raised.get(random.nextInt(raised.size()));
        int level = random.nextDouble() < topShare ? highest(enchantment) : enchantment.value().getMaxLevel() + 1;

        drops.add(EnchantmentHelper.createBook(new EnchantmentInstance(
            enchantment,
            level
        )));
    }

    public static int highest(Holder<Enchantment> enchantment) {
        int raise = enchantment.is(BY_TWO) ? 2 : enchantment.is(BY_ONE) ? 1 : 0;

        return enchantment.value().getMaxLevel() + raise;
    }
}
